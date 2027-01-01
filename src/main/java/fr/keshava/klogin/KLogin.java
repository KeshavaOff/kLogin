package fr.keshava.klogin;

import net.md_5.bungee.api.ChatColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class KLogin extends JavaPlugin {

    private final Set<UUID> logged = ConcurrentHashMap.newKeySet();
    private final Set<UUID> busy = new HashSet<>();
    private final Map<String, Integer> failures = new HashMap<>();      // par IP
    private final Map<String, Long> blocked = new ConcurrentHashMap<>(); // IP -> fin du blocage
    private final Map<UUID, Long> nextTry = new HashMap<>();
    private final Map<UUID, Long> nextChange = new HashMap<>();
    private YamlConfiguration lang;
    private Update update;
    private final Map<UUID, BukkitTask> timeouts = new HashMap<>();
    private Accounts accounts;
    private Menus menus;

    private static final Pattern TAG = Pattern.compile("<(/?)(#[0-9A-Fa-f]{6}|[a-z_]+)(?::(#[0-9A-Fa-f]{6}):(#[0-9A-Fa-f]{6}))?>");

    /** Convertit les balises (<red>, <#RRGGBB>, <bold>, <gradient:#a:#b>) en codes couleur Spigot. */
    static String color(String text) {
        StringBuilder out = new StringBuilder();
        Matcher m = TAG.matcher(text);
        String color = "", format = "", from = null, to = null;
        int last = 0;
        while (m.find()) {
            append(out, text.substring(last, m.start()), color, format, from, to);
            last = m.end();
            String name = m.group(2);
            if (!m.group(1).isEmpty()) {              // balise fermante
                if (name.equals("bold")) format = "";
                else { color = ""; from = null; }
            } else if (name.equals("bold")) {
                format = ChatColor.BOLD.toString();
            } else if (name.equals("gradient") && m.group(3) != null) {
                from = m.group(3);
                to = m.group(4);
            } else {
                try {
                    color = ChatColor.of(name.startsWith("#") ? name : name.toUpperCase(Locale.ROOT)).toString();
                    from = null;
                } catch (IllegalArgumentException e) {
                    append(out, m.group(), color, format, from, to); // pas une balise : on garde le texte
                }
            }
        }
        append(out, text.substring(last), color, format, from, to);
        return out.toString();
    }

    private static void append(StringBuilder out, String part, String color, String format, String from, String to) {
        if (part.isEmpty()) return;
        if (from == null) { out.append(color).append(format).append(part); return; }
        int a = Integer.parseInt(from.substring(1), 16), b = Integer.parseInt(to.substring(1), 16);
        for (int i = 0; i < part.length(); i++) {
            double r = part.length() == 1 ? 0 : (double) i / (part.length() - 1);
            int rgb = 0;
            for (int shift = 16; shift >= 0; shift -= 8) {
                int x = (a >> shift) & 255, y = (b >> shift) & 255;
                rgb |= (int) Math.round(x + (y - x) * r) << shift;
            }
            out.append(ChatColor.of(String.format("#%06X", rgb))).append(format).append(part.charAt(i));
        }
    }

    void msg(CommandSender to, String text) { to.sendMessage(color(t("prefixe") + "<#FFD54A>" + text)); }

    /** Phrase du fichier de langue ; les paires "cle", valeur remplacent {cle}. */
    String t(String key, Object... vars) {
        String text = lang.getString(key); // sans 2e argument : garde le secours en francais
        if (text == null) text = key;
        for (int i = 0; i + 1 < vars.length; i += 2) text = text.replace("{" + vars[i] + "}", String.valueOf(vars[i + 1]));
        return text.replace("{min}", getConfig().getString("longueur-min", "6"))
                   .replace("{max}", getConfig().getString("longueur-max", "32"));
    }

    private void loadFiles() {
        saveDefaultConfig();
        reloadConfig();
        for (String code : List.of("fr", "en")) {
            if (!new File(getDataFolder(), "lang/" + code + ".yml").exists()) saveResource("lang/" + code + ".yml", false);
        }
        String code = getConfig().getString("langue", "fr");
        File file = new File(getDataFolder(), "lang/" + code + ".yml");
        if (!file.exists()) {
            getLogger().warning("Langue introuvable : " + code + ", utilisation de fr.");
            file = new File(getDataFolder(), "lang/fr.yml");
        }
        lang = YamlConfiguration.loadConfiguration(file);
        lang.setDefaults(YamlConfiguration.loadConfiguration(
                new InputStreamReader(getResource("lang/fr.yml"), StandardCharsets.UTF_8)));
    }

    private static String ip(Player p) {
        return p.getAddress() == null ? p.getName() : p.getAddress().getAddress().getHostAddress();
    }

    /** Secondes restantes avant la fin d'un delai, 0 si termine. */
    private static long remaining(Long until) {
        return until == null ? 0 : Math.max(0, (until - System.currentTimeMillis() + 999) / 1000);
    }

    private static long after(long seconds) { return System.currentTimeMillis() + seconds * 1000; }

    void checkBlocked(AsyncPlayerPreLoginEvent e) {
        long left = remaining(blocked.get(e.getAddress().getHostAddress()));
        if (left > 0) e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, color(t("kick.bloque", "secondes", left)));
    }

    private void blind(Player p) {
        if (!getConfig().getBoolean("ecran-noir")) return;
        for (var type : List.of(PotionEffectType.BLINDNESS, PotionEffectType.DARKNESS)) {
            p.addPotionEffect(new PotionEffect(type, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        }
    }

    void unblind(Player p) {
        p.removePotionEffect(PotionEffectType.BLINDNESS);
        p.removePotionEffect(PotionEffectType.DARKNESS);
    }

    boolean isLogged(Player p) { return logged.contains(p.getUniqueId()); }

    @Override
    public void onEnable() {
        loadFiles();
        accounts = new Accounts(getDataFolder());
        menus = new Menus(this);
        update = new Update(this);
        update.restart();
        getServer().getPluginManager().registerEvents(new Protection(this), this);
        Bukkit.getOnlinePlayers().forEach(this::start);
    }

    void start(Player p) {
        forget(p);
        String known = accounts.exactName(p.getName());
        if (known != null && !known.equals(p.getName())) {
            p.kickPlayer(color(t("kick.pseudo", "pseudo", known)));
            return;
        }
        long delay = getConfig().getLong("delai-secondes") * 20;
        timeouts.put(p.getUniqueId(), Bukkit.getScheduler().runTaskLater(this,
                () -> p.kickPlayer(color(t("kick.temps"))), delay));
        blind(p);
        msg(p, t(known != null ? "chat.connecte-toi" : "chat.inscris-toi"));
        if (getConfig().getBoolean("menus")) {
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (p.isOnline() && !isLogged(p)) prompt(p, t("menu.bienvenue", "pseudo", p.getName()));
            }, getConfig().getLong("delai-menu-ticks"));
        }
    }

    private void prompt(Player p, String info) {
        if (accounts.exists(p.getName())) menus.login(p, info);
        else menus.register(p, info);
    }

    void forget(Player p) {
        UUID id = p.getUniqueId();
        logged.remove(id);
        busy.remove(id);
        BukkitTask task = timeouts.remove(id);
        if (task != null) task.cancel();
    }

    private void authenticate(Player p, String key) {
        forget(p);
        failures.remove(ip(p));
        unblind(p);
        logged.add(p.getUniqueId());
        p.clearDialog();
        msg(p, "<green>" + t(key));
        update.notifyAdmin(p);
    }

    private void error(Player p, String text) {
        msg(p, "<red>" + text);
        if (!isLogged(p) && getConfig().getBoolean("menus")) prompt(p, "<red>" + text);
    }

    private boolean invalid(Player p, String password) {
        int min = getConfig().getInt("longueur-min");
        int max = getConfig().getInt("longueur-max");
        return password.length() < min || password.length() > max || password.contains(" ");
    }

    private String rule() {
        return t("erreur.regle");
    }

    /** Le hachage est lent expres : on le fait hors du thread principal. */
    private <T> void async(Player p, java.util.function.Supplier<T> work, java.util.function.Consumer<T> then) {
        if (!busy.add(p.getUniqueId())) return;
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            T result = work.get();
            Bukkit.getScheduler().runTask(this, () -> {
                busy.remove(p.getUniqueId());
                if (p.isOnline() && Bukkit.getPlayer(p.getUniqueId()) == p) then.accept(result);
            });
        });
    }

    void register(Player p, String password, String confirm) {
        if (isLogged(p) || accounts.exists(p.getName())) { error(p, t("erreur.deja-compte")); return; }
        if (!password.equals(confirm)) { error(p, t("erreur.differents")); return; }
        if (invalid(p, password)) { error(p, rule()); return; }
        async(p, () -> Accounts.hash(password), hash -> {
            accounts.set(p.getName(), hash);
            authenticate(p, "succes.inscription");
        });
    }

    void login(Player p, String password) {
        if (isLogged(p)) { msg(p, t("erreur.deja-connecte")); return; }
        String stored = accounts.hashOf(p.getName());
        if (stored == null) { error(p, t("erreur.aucun-compte")); return; }
        long wait = remaining(nextTry.get(p.getUniqueId()));
        if (wait > 0) { error(p, t("erreur.cooldown", "secondes", wait)); return; }
        nextTry.put(p.getUniqueId(), after(getConfig().getLong("cooldown-essai")));
        async(p, () -> Accounts.verify(password, stored), ok -> {
            if (ok) authenticate(p, "succes.connexion");
            else fail(p, t("erreur.mauvais-mdp"));
        });
    }

    void change(Player p, String old, String next) {
        String stored = accounts.hashOf(p.getName());
        if (!isLogged(p) || stored == null) { msg(p, "<red>" + t("erreur.connecte-dabord")); return; }
        if (invalid(p, next)) { msg(p, "<red>" + rule()); return; }
        long wait = remaining(nextChange.get(p.getUniqueId()));
        if (wait > 0) { msg(p, "<red>" + t("erreur.cooldown", "secondes", wait)); return; }
        nextChange.put(p.getUniqueId(), after(getConfig().getLong("cooldown-changement")));
        async(p, () -> Accounts.verify(old, stored) ? Accounts.hash(next) : "", hash -> {
            if (hash.isEmpty()) { fail(p, t("erreur.mauvais-ancien")); return; }
            // le compte a pu etre supprime par un admin entre-temps
            if (!stored.equals(accounts.hashOf(p.getName()))) return;
            accounts.set(p.getName(), hash);
            msg(p, "<green>" + t("succes.changement"));
        });
    }

    private void fail(Player p, String text) {
        int count = failures.merge(ip(p), 1, Integer::sum);
        if (count >= getConfig().getInt("essais-max")) {
            failures.remove(ip(p));
            blocked.put(ip(p), after(getConfig().getLong("blocage-apres-echecs")));
            p.kickPlayer(color(t("kick.essais")));
        }
        else error(p, text);
    }

    private void reset(CommandSender sender, String name) {
        if (!accounts.exists(name)) { msg(sender, "<red>" + t("admin.inconnu")); return; }
        accounts.delete(name);
        Player target = Bukkit.getPlayerExact(name);
        if (target != null) start(target);
        msg(sender, "<green>" + t("admin.supprime", "pseudo", name.replaceAll("[^A-Za-z0-9_.]", "")));
        getLogger().info(sender.getName() + " a supprime le compte de " + name);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equals("klogin")) {
            if (args.length != 1 || !args[0].equalsIgnoreCase("reload")) return false;
            loadFiles();
            update.restart();
            msg(sender, "<green>" + t("admin.recharge"));
            return true;
        }
        if (command.getName().equals("resetlogin")) {
            if (args.length != 1) return false;
            reset(sender, args[0]);
            return true;
        }
        if (!(sender instanceof Player p)) { msg(sender, t("erreur.joueurs")); return true; }
        switch (command.getName()) {
            case "register" -> {
                if (args.length == 2) register(p, args[0], args[1]);
                else if (args.length == 0 && !isLogged(p)) menus.register(p, rule());
                else return false;
            }
            case "login" -> {
                if (args.length == 1) login(p, args[0]);
                else if (args.length == 0 && !isLogged(p)) menus.login(p, t("menu.entre-mdp"));
                else return false;
            }
            case "changepassword" -> {
                if (args.length == 2) change(p, args[0], args[1]);
                else if (args.length == 0 && isLogged(p)) menus.change(p, rule());
                else return false;
            }
        }
        return true;
    }
}
