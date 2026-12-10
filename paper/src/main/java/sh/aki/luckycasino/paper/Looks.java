package sh.aki.luckycasino.paper;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.persistence.PersistentDataType;

/**
 * Two looks for each table: models from the resource pack for players who loaded it, and a version
 * built from plain blocks for everyone else. Parts that belong to only one look are shown or hidden per player.
 */
final class Looks implements Listener {
    private final LuckyCasinoPlugin plugin;
    private final NamespacedKey key;
    private final Set<UUID> withPack = new HashSet<>();

    Looks(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "look");
    }

    /** Seen only by players with the pack. */
    <T extends Entity> T packOnly(T e) {
        e.setVisibleByDefault(false);
        e.getPersistentDataContainer().set(key, PersistentDataType.STRING, "pack");
        apply(e);
        return e;
    }

    /** Seen only by players without the pack. */
    <T extends Entity> T plainOnly(T e) {
        e.getPersistentDataContainer().set(key, PersistentDataType.STRING, "plain");
        apply(e);
        return e;
    }

    boolean hasPack(Player p) {
        return withPack.contains(p.getUniqueId());
    }

    private void apply(Entity e) {
        for (Player p : Bukkit.getOnlinePlayers()) apply(p, e);
    }

    private void apply(Player p, Entity e) {
        String look = e.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (look == null) return;
        boolean show = look.equals("pack") == hasPack(p);
        if (show) p.showEntity(plugin, e);
        else p.hideEntity(plugin, e);
    }

    private void applyAll(Player p) {
        plugin.tables().forEachPart(e -> apply(p, e));
    }

    @EventHandler
    public void onPack(PlayerResourcePackStatusEvent e) {
        if (!e.getID().equals(Pack.ID)) return;
        Player p = e.getPlayer();
        switch (e.getStatus()) {
            case SUCCESSFULLY_LOADED -> withPack.add(p.getUniqueId());
            case DECLINED, FAILED_DOWNLOAD, FAILED_RELOAD, INVALID_URL, DISCARDED -> withPack.remove(p.getUniqueId());
            default -> {
                return;
            }
        }
        applyAll(p);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        withPack.remove(e.getPlayer().getUniqueId());
    }
}
