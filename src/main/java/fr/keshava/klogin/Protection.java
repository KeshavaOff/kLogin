package fr.keshava.klogin;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.audience.Audience;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.*;

import java.util.Locale;
import java.util.Set;

/** Bloque tout tant que le joueur n'est pas connecte. */
final class Protection implements Listener {
    private static final Set<String> ALLOWED = Set.of("/login", "/l", "/register");
    private final KLogin plugin;

    Protection(KLogin plugin) { this.plugin = plugin; }

    private void block(Entity who, Cancellable e) {
        if (who instanceof Player p && !plugin.isLogged(p)) e.setCancelled(true);
    }

    @EventHandler public void join(PlayerJoinEvent e) { plugin.start(e.getPlayer()); }
    @EventHandler public void quit(PlayerQuitEvent e) {
        // sinon l'effet noir resterait sauvegarde sur le joueur
        if (!plugin.isLogged(e.getPlayer())) plugin.unblind(e.getPlayer());
        plugin.forget(e.getPlayer());
    }

    @EventHandler public void preLogin(AsyncPlayerPreLoginEvent e) { plugin.checkBlocked(e); }

    @EventHandler
    public void move(PlayerMoveEvent e) {
        // On autorise a tourner la tete et a tomber, pas a marcher
        if (plugin.isLogged(e.getPlayer())) return;
        var from = e.getFrom();
        var to = e.getTo();
        if (from.getX() != to.getX() || from.getZ() != to.getZ() || to.getY() > from.getY()) {
            var back = from.clone();
            back.setYaw(to.getYaw());
            back.setPitch(to.getPitch());
            e.setTo(back);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void command(PlayerCommandPreprocessEvent e) {
        String cmd = e.getMessage().split(" ")[0].toLowerCase(Locale.ROOT);
        if (!plugin.isLogged(e.getPlayer()) && !ALLOWED.contains(cmd)) {
            e.setCancelled(true);
            plugin.msg(e.getPlayer(), "<red>" + plugin.t("erreur.connecte-dabord"));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void chat(AsyncChatEvent e) {
        block(e.getPlayer(), e);
        e.viewers().removeIf((Audience a) -> a instanceof Player p && !plugin.isLogged(p));
    }

    @EventHandler public void breakBlock(BlockBreakEvent e) { block(e.getPlayer(), e); }
    @EventHandler public void place(BlockPlaceEvent e) { block(e.getPlayer(), e); }
    @EventHandler public void interact(PlayerInteractEvent e) { block(e.getPlayer(), e); }
    @EventHandler public void interactEntity(PlayerInteractEntityEvent e) { block(e.getPlayer(), e); }
    @EventHandler public void drop(PlayerDropItemEvent e) { block(e.getPlayer(), e); }
    @EventHandler public void swap(PlayerSwapHandItemsEvent e) { block(e.getPlayer(), e); }
    @EventHandler public void pickup(EntityPickupItemEvent e) { block(e.getEntity(), e); }
    @EventHandler public void click(InventoryClickEvent e) { block(e.getWhoClicked(), e); }
    @EventHandler public void open(InventoryOpenEvent e) { block(e.getPlayer(), e); }
    @EventHandler public void damage(EntityDamageEvent e) { block(e.getEntity(), e); }
    @EventHandler public void attack(EntityDamageByEntityEvent e) { block(e.getDamager(), e); }
    @EventHandler public void target(EntityTargetLivingEntityEvent e) { block(e.getTarget(), e); }
}
