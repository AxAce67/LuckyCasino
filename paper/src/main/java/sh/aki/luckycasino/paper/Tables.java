package sh.aki.luckycasino.paper;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;

/** The machines and tables placed in the world, kept in tables.yml. */
final class Tables implements Listener {
    private final LuckyCasinoPlugin plugin;
    private final File file;
    private final Map<UUID, Table> tables = new LinkedHashMap<>();

    Tables(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "tables.yml");
    }

    void load() {
        YamlConfiguration yaml = SavedFile.read(file, plugin.getLogger());
        for (Map<?, ?> m : yaml.getMapList("tables")) {
            try {
                Table t = create(String.valueOf(m.get("game")), UUID.fromString(String.valueOf(m.get("id"))),
                        String.valueOf(m.get("world")), ((Number) m.get("x")).intValue(), ((Number) m.get("y")).intValue(),
                        ((Number) m.get("z")).intValue(), ((Number) m.get("facing")).intValue());
                if (t == null) throw new IllegalArgumentException("unknown game");
                if (m.get("barriers") instanceof List<?> bs) {
                    t.barriers = new ArrayList<>();
                    for (Object o : bs) {
                        List<?> xyz = (List<?>) o;
                        t.barriers.add(new int[] {((Number) xyz.get(0)).intValue(), ((Number) xyz.get(1)).intValue(), ((Number) xyz.get(2)).intValue()});
                    }
                }
                tables.put(t.id, t);
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Skipping a bad entry in tables.yml: " + m);
            }
        }
        // Leftovers from a crash: parts are not saved with chunks, but be sure.
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) if (Table.isPart(plugin, e)) e.remove();
        }
        spawnLoaded();
        // What the tables do by themselves, only where someone is near enough to see it.
        int[] beat = {0};
        Tasks.timer(plugin, () -> {
            beat[0]++;
            for (Table t : tables.values()) {
                if (!t.spawned()) continue;
                World w = Bukkit.getWorld(t.world);
                if (w == null || w.getNearbyPlayers(t.base(w), 12).isEmpty()) continue;
                try {
                    t.ambient(plugin, beat[0]);
                } catch (RuntimeException e) {
                    plugin.getLogger().warning("Table " + t.id + " ambient: " + e);
                }
            }
        }, 40, 40);
    }

    static final java.util.List<String> GAMES = java.util.List.of("slot", "blackjack", "roulette", "baccarat", "sicbo", "bigsix", "holdem", "craps", "race", "keno", "top", "vip");

    private static Table create(String game, UUID id, String world, int x, int y, int z, int facing) {
        return switch (game) {
            case "slot" -> new SlotTable(id, world, x, y, z, facing);
            case "blackjack" -> new BlackjackTable(id, world, x, y, z, facing);
            case "roulette" -> new RouletteTable(id, world, x, y, z, facing);
            case "baccarat" -> new BaccaratTable(id, world, x, y, z, facing);
            case "sicbo" -> new SicBoTable(id, world, x, y, z, facing);
            case "bigsix" -> new BigSixTable(id, world, x, y, z, facing);
            case "holdem" -> new HoldemTable(id, world, x, y, z, facing);
            case "craps" -> new CrapsTable(id, world, x, y, z, facing);
            case "race" -> new RaceTable(id, world, x, y, z, facing);
            case "keno" -> new KenoMachine(id, world, x, y, z, facing);
            case "top" -> new TopBoard(id, world, x, y, z, facing);
            case "vip" -> new TopBoard(id, world, x, y, z, facing, true);
            default -> null;
        };
    }

    void spawnLoaded() {
        for (Table t : tables.values()) {
            World w = Bukkit.getWorld(t.world);
            if (w != null && w.isChunkLoaded(t.x >> 4, t.z >> 4)) t.spawn(plugin);
        }
    }

    private boolean saveQueued;

    /** Saves at the end of the tick: many tables can change at once (their barriers, after a restart). */
    void save() {
        if (saveQueued) return;
        saveQueued = true;
        Tasks.next(plugin, this::flush);
    }

    /** Saves now if a save is waiting. */
    void flush() {
        if (!saveQueued) return;
        saveQueued = false;
        saveNow();
    }

    private void saveNow() {
        try {
            persist();
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Could not save tables.yml", e);
        }
    }

    private void persist() throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Table t : tables.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.id.toString());
            m.put("game", t.game());
            m.put("world", t.world);
            m.put("x", t.x);
            m.put("y", t.y);
            m.put("z", t.z);
            m.put("facing", t.facing);
            if (t.barriers != null) {
                List<List<Integer>> bs = new ArrayList<>();
                for (int[] o : t.barriers) bs.add(List.of(o[0], o[1], o[2]));
                m.put("barriers", bs);
            }
            list.add(m);
        }
        yaml.set("tables", list);
        SavedFile.write(file, yaml.saveToString());
    }

    /** Puts a table down, or returns null when it would overlap one already there. */
    Table place(String game, World w, int x, int y, int z, int facing) {
        Table t = create(game, UUID.randomUUID(), w.getName(), x, y, z, facing);
        if (t == null) throw new IllegalArgumentException("unknown game " + game);
        if (overlaps(t, w)) return null;
        tables.put(t.id, t);
        try {
            persist();
        } catch (IOException | RuntimeException e) {
            tables.remove(t.id);
            throw new java.io.UncheckedIOException(new IOException("Placement was not saved", e));
        }
        t.spawn(plugin);
        return t;
    }

    /** Whether a new table would stand in another's space: their barriers would get mixed up. */
    private boolean overlaps(Table t, World w) {
        List<org.bukkit.block.Block> mine = t.footprint(w);
        for (Table o : tables.values()) {
            if (!o.world.equals(t.world) || Math.abs(o.x - t.x) > 9 || Math.abs(o.z - t.z) > 9 || Math.abs(o.y - t.y) > 3) continue;
            if (o.x == t.x && o.y == t.y && o.z == t.z) return true;
            for (org.bukkit.block.Block b : mine) if (o.covers(b)) return true;
            for (org.bukkit.block.Block b : o.footprint(w)) if (t.covers(b)) return true;
        }
        return false;
    }

    boolean remove(Table t) {
        if (tables.remove(t.id) == null) return false;
        try {
            persist();
        } catch (IOException | RuntimeException e) {
            tables.put(t.id, t);
            throw new java.io.UncheckedIOException(new IOException("Removal was not saved", e));
        }
        t.close(plugin);
        t.despawn();
        World w = Bukkit.getWorld(t.world);
        if (w != null) t.clearBarriers(w);
        return true;
    }

    Table byPart(Entity e) {
        String id = plugin.tableId(e);
        if (id == null) return null;
        try {
            return tables.get(UUID.fromString(id));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** Rebuilds every machine, for a reload that may have changed the symbols. */
    void respawn() {
        for (Table t : tables.values()) {
            t.finish(plugin);
            t.despawn();
        }
        spawnLoaded();
    }

    void forEachPart(java.util.function.Consumer<Entity> action) {
        for (Table t : tables.values()) {
            for (Entity e : t.parts) if (e.isValid()) action.accept(e);
        }
    }

    void shutdown() {
        for (Table t : tables.values()) {
            attempt(t, () -> t.close(plugin));
            attempt(t, t::despawn);
        }
    }

    /** Ends and pays every round now; the tables stay. */
    void finishAll() {
        for (Table t : tables.values()) {
            if (!(t instanceof TopBoard)) attempt(t, () -> t.finish(plugin));
        }
    }

    /** One table that fails must not keep the others from being paid. */
    private void attempt(Table t, Runnable step) {
        try {
            step.run();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not close the " + t.game() + " at " + t.x + " " + t.y + " " + t.z, e);
        }
    }

    @EventHandler
    public void onUse(PlayerInteractEntityEvent e) {
        Table t = byPart(e.getRightClicked());
        if (t == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        if (!p.hasPermission("luckycasino.play")) {
            plugin.lang().send(p, "no-permission");
            return;
        }
        if (plugin.money() == null) {
            plugin.lang().send(p, "no-economy");
            return;
        }
        if (p.isSneaking()) sneak(t, p, e.getRightClicked());
        else t.use(plugin, p, e.getRightClicked());
    }

    /**
     * Sneak + right-click anywhere at a table (its blocks, its edge, the air over it), not only on its click
     * spots: the chip menu. Right-clicks on the click spots themselves come through {@link #onUse}.
     */
    @EventHandler
    public void onSneakClick(org.bukkit.event.player.PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !e.getPlayer().isSneaking()) return;
        if (e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK && e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_AIR) return;
        Player p = e.getPlayer();
        Table t = aimedAt(p);
        if (t == null || t instanceof TopBoard) return;
        e.setCancelled(true);
        if (!p.hasPermission("luckycasino.play")) {
            plugin.lang().send(p, "no-permission");
            return;
        }
        if (plugin.money() == null) {
            plugin.lang().send(p, "no-economy");
            return;
        }
        sneak(t, p, null);
    }

    /** When each player last sneak-clicked, in ticks: one click can come as both events. */
    private final Map<UUID, Integer> lastSneak = new java.util.HashMap<>();

    private void sneak(Table t, Player p, Entity part) {
        int now = Bukkit.getCurrentTick();
        Integer last = lastSneak.put(p.getUniqueId(), now);
        if (last != null && now - last < 4) return;
        t.sneak(plugin, p, part);
    }

    /** The table the player looks at: a block of it within reach, else the nearest one in front of them. */
    private Table aimedAt(Player p) {
        org.bukkit.block.Block b = p.getTargetBlockExact(5);
        if (b != null) {
            for (Table t : tables.values()) if (t.covers(b) || t.covers(b.getRelative(org.bukkit.block.BlockFace.DOWN))) return t;
        }
        org.bukkit.Location eye = p.getEyeLocation();
        org.bukkit.util.Vector look = eye.getDirection();
        Table best = null;
        double bestDist = 4.5 * 4.5;
        for (Table t : tables.values()) {
            if (!t.world.equals(p.getWorld().getName())) continue;
            org.bukkit.Location c = t.base(p.getWorld()).add(0, 1, 0);
            org.bukkit.util.Vector to = c.toVector().subtract(eye.toVector());
            double d = to.lengthSquared();
            if (d < bestDist && to.normalize().dot(look) > 0.5) {
                best = t;
                bestDist = d;
            }
        }
        return best;
    }

    @EventHandler
    public void onHit(PrePlayerAttackEntityEvent e) {
        Table t = byPart(e.getAttacked());
        if (t == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (p.hasPermission("luckycasino.play") && plugin.money() != null) t.hit(plugin, p, e.getAttacked());
    }

    /** Clicking at a table must not break the ground under it or its barriers, nor build into it. */
    @EventHandler(ignoreCancelled = true)
    public void onBreak(org.bukkit.event.block.BlockBreakEvent e) {
        if (covered(e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(org.bukkit.event.block.BlockPlaceEvent e) {
        if (covered(e.getBlock())) e.setCancelled(true);
    }

    private boolean covered(org.bukkit.block.Block b) {
        for (Table t : tables.values()) if (t.covers(b)) return true;
        return false;
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        Chunk c = e.getChunk();
        for (Table t : tables.values()) {
            if (t.inChunk(c.getWorld(), c.getX(), c.getZ())) t.spawn(plugin);
        }
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent e) {
        Chunk c = e.getChunk();
        for (Table t : tables.values()) {
            if (t.inChunk(c.getWorld(), c.getX(), c.getZ())) {
                t.finish(plugin);
                t.despawn();
            }
        }
    }
}
