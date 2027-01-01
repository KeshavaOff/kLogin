package fr.keshava.klogin;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.dialog.ConfirmationDialog;
import net.md_5.bungee.api.dialog.DialogBase;
import net.md_5.bungee.api.dialog.action.ActionButton;
import net.md_5.bungee.api.dialog.action.CustomClickAction;
import net.md_5.bungee.api.dialog.body.PlainMessageBody;
import net.md_5.bungee.api.dialog.input.DialogInput;
import net.md_5.bungee.api.dialog.input.TextInput;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCustomClickEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Menus natifs (Dialog API de Spigot). */
final class Menus implements Listener {
    private final KLogin plugin;
    /** Menu ouvert par joueur : le bouton ne sert qu'une fois. */
    private final Map<UUID, Pending> pending = new HashMap<>();
    private int counter;

    private record Pending(String id, Consumer<JsonObject> action) {}

    Menus(KLogin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    void login(Player p, String info) {
        show(p, t("menu.titre-connexion"), info, List.of(input("mdp", t("menu.mot-de-passe"))), t("menu.bouton-connexion"),
                v -> plugin.login(p, text(v, "mdp")), t("menu.bouton-chat"));
    }

    void register(Player p, String info) {
        show(p, t("menu.titre-inscription"), info,
                List.of(input("mdp", t("menu.mot-de-passe")), input("confirm", t("menu.confirmation"))), t("menu.bouton-inscription"),
                v -> plugin.register(p, text(v, "mdp"), text(v, "confirm")), t("menu.bouton-chat"));
    }

    void change(Player p, String info) {
        show(p, t("menu.titre-changement"), info,
                List.of(input("ancien", t("menu.ancien")), input("nouveau", t("menu.nouveau"))), t("menu.bouton-valider"),
                v -> plugin.change(p, text(v, "ancien"), text(v, "nouveau")), t("menu.bouton-annuler"));
    }

    private String t(String key) { return plugin.t(key); }

    private static String text(JsonObject data, String key) {
        JsonElement value = data.get(key);
        return value == null ? "" : value.getAsString();
    }

    private static BaseComponent component(String text) {
        return TextComponent.fromLegacy(KLogin.color(text));
    }

    private DialogInput input(String key, String label) {
        return new TextInput(key, component("<#FFD54A>" + label))
                .maxLength(plugin.getConfig().getInt("longueur-max"));
    }

    private void show(Player p, String title, String info, List<DialogInput> inputs,
                      String okLabel, Consumer<JsonObject> action, String cancelLabel) {
        String id = "ok/" + (++counter);
        pending.put(p.getUniqueId(), new Pending(id, action));

        DialogBase base = new DialogBase(component("<bold><gradient:#FF8C00:#FFD54A>✦ " + title + " ✦"))
                .canCloseWithEscape(false)
                .body(List.of(new PlainMessageBody(component("<#FFD54A>" + info))))
                .inputs(inputs);
        ActionButton ok = new ActionButton(component("<#FF8C00><bold>" + okLabel), new CustomClickAction("klogin:" + id));
        ActionButton cancel = new ActionButton(component("<#FFD54A>" + cancelLabel), new CustomClickAction("klogin:cancel"));
        p.showDialog(new ConfirmationDialog(base, ok, cancel));
    }

    @EventHandler
    public void onClick(PlayerCustomClickEvent e) {
        if (!e.getId().getNamespace().equals("klogin")) return;
        Player p = e.getPlayer();
        Pending menu = pending.get(p.getUniqueId());
        if (menu == null || !menu.id().equals(e.getId().getKey())) return;
        JsonElement data = e.getData();
        if (data == null || !data.isJsonObject()) return;
        pending.remove(p.getUniqueId());
        Bukkit.getScheduler().runTask(plugin, () -> menu.action().accept(data.getAsJsonObject()));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        pending.remove(e.getPlayer().getUniqueId());
    }
}
