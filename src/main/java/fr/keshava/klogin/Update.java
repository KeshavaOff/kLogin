package fr.keshava.klogin;

import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;

/** Compare la version installee avec la derniere "Release" GitHub. Ne telecharge rien. */
final class Update {
    private final KLogin plugin;
    private BukkitTask task;
    private volatile String latest; // null tant qu'aucune version plus recente n'est trouvee

    Update(KLogin plugin) { this.plugin = plugin; }

    void restart() {
        if (task != null) task.cancel();
        latest = null;
        String repo = plugin.getConfig().getString("maj.depot", "");
        if (!plugin.getConfig().getBoolean("maj.activer") || repo.isBlank()) return;
        long period = Math.max(1, plugin.getConfig().getLong("maj.intervalle-heures")) * 3600 * 20;
        task = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, () -> check(repo), 100, period);
    }

    private void check(String repo) {
        try (HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()) {
            var request = HttpRequest.newBuilder(URI.create("https://api.github.com/repos/" + repo + "/releases/latest"))
                    .header("User-Agent", "kLogin").timeout(Duration.ofSeconds(10)).build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                plugin.getLogger().warning("Verification de mise a jour impossible (code " + response.statusCode() + ")");
                return;
            }
            String tag = JsonParser.parseString(response.body()).getAsJsonObject().get("tag_name").getAsString();
            String version = tag.replaceFirst("^[vV]", "");
            if (!newer(version, plugin.getPluginMeta().getVersion())) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                latest = version;
                notify(Bukkit.getConsoleSender());
                Bukkit.getOnlinePlayers().forEach(this::notifyAdmin);
            });
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            plugin.getLogger().warning("Verification de mise a jour impossible : " + e.getMessage());
        }
    }

    void notifyAdmin(Player p) {
        if (plugin.isLogged(p) && p.hasPermission("klogin.admin")) notify(p);
    }

    private void notify(CommandSender to) {
        if (latest == null) return;
        String url = "https://github.com/" + plugin.getConfig().getString("maj.depot") + "/releases/latest";
        plugin.msg(to, plugin.t("maj.disponible", "nouvelle", latest.replaceAll("[^0-9A-Za-z._-]", ""),
                "actuelle", plugin.getPluginMeta().getVersion()));
        plugin.msg(to, "<click:open_url:'" + url + "'><underlined>" + url + "</underlined></click>");
    }

    private static boolean newer(String a, String b) {
        int[] x = numbers(a), y = numbers(b);
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int left = i < x.length ? x[i] : 0, right = i < y.length ? y[i] : 0;
            if (left != right) return left > right;
        }
        return false;
    }

    private static int[] numbers(String version) {
        return Arrays.stream(version.split("\\D+")).filter(s -> !s.isEmpty()).mapToInt(Integer::parseInt).toArray();
    }
}
