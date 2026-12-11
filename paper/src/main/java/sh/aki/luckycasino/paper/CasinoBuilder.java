package sh.aki.luckycasino.paper;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Builds a whole casino hall in front of a player and fills it with tables: a marble lobby with a fountain, the
 * cashier's cage and a bar; two table-game pits under chandeliers; banks of slot machines; keno lounges and a race
 * book; a glass-walled high-limit room; lounges at the back. What was there before is saved first, so the build can
 * be undone.
 *
 * <p>Layout is in the build's own frame: x to the right of the player who built it, z away from them (into the
 * hall), y up from the floor. The entrance is the middle of the front wall at z 0.
 */
final class CasinoBuilder {
    private static final int X0 = HallPlan.MIN_X, X1 = HallPlan.MAX_X, Z0 = HallPlan.MIN_Z, Z1 = HallPlan.MAX_Z, Y0 = HallPlan.MIN_Y, Y1 = HallPlan.MAX_Y;
    private static final int PER_TICK = 12000;

    /** A build's frame in the world: origin at the middle of the entrance, floor at {@code oy - 1}. */
    record Frame(World w, int ox, int oy, int oz, int fx, int fz) {
        int x(int lx, int lz) {
            return ox - fz * lx + fx * lz;
        }

        int z(int lx, int lz) {
            return oz + fx * lx + fz * lz;
        }

        Block at(int lx, int ly, int lz) {
            return w.getBlockAt(x(lx, lz), oy + ly, z(lx, lz));
        }

        /** The facing (0 south, 90 west, 180 north, 270 east) that points along a direction of the frame. */
        int facing(int dlx, int dlz) {
            int wx = -fz * dlx + fx * dlz, wz = fx * dlx + fz * dlz;
            if (wz > 0) return 0;
            if (wx < 0) return 90;
            if (wz < 0) return 180;
            return 270;
        }

        /** The block-state name of a direction of the frame. */
        String dir(int dlx, int dlz) {
            return switch (facing(dlx, dlz)) {
                case 0 -> "south";
                case 90 -> "west";
                case 180 -> "north";
                default -> "east";
            };
        }

        int minX() {
            return Math.min(x(X0, Z0), x(X1, Z1));
        }

        int maxX() {
            return Math.max(x(X0, Z0), x(X1, Z1));
        }

        int minZ() {
            return Math.min(z(X0, Z0), z(X1, Z1));
        }

        int maxZ() {
            return Math.max(z(X0, Z0), z(X1, Z1));
        }

        /** A block state from the plan, its directions turned to the world. */
        String resolve(String b) {
            if (b.indexOf('{') < 0) return "minecraft:" + b;
            boolean turned = fx != 0;
            return "minecraft:" + b.replace("{+x}", dir(1, 0)).replace("{-x}", dir(-1, 0)).replace("{+z}", dir(0, 1)).replace("{-z}", dir(0, -1))
                    .replace("{ax}", turned ? "z" : "x").replace("{az}", turned ? "x" : "z");
        }

        boolean contains(Location l) {
            return l.getWorld().equals(w) && l.getBlockX() >= minX() && l.getBlockX() <= maxX() && l.getBlockZ() >= minZ() && l.getBlockZ() <= maxZ()
                    && l.getBlockY() >= oy + Y0 - 1 && l.getBlockY() <= oy + Y1 + 1;
        }
    }

    private final LuckyCasinoPlugin plugin;
    private final File dir;
    private final Map<UUID, Frame> pending = new HashMap<>();
    private final Map<UUID, Long> pendingAt = new HashMap<>();
    private boolean busy;

    CasinoBuilder(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
        this.dir = new File(plugin.getDataFolder(), "builds");
    }

    /** The frame for a build in front of a player: the runway starts at their feet. */
    static Frame frameFor(Player p) {
        float yaw = p.getLocation().getYaw();
        int step = Math.floorMod(Math.round(yaw / 90f), 4);
        int fx = switch (step) {
            case 1 -> -1;
            case 3 -> 1;
            default -> 0;
        };
        int fz = switch (step) {
            case 0 -> 1;
            case 2 -> -1;
            default -> 0;
        };
        Location l = p.getLocation();
        int ox = l.getBlockX() + fx * -Z0, oz = l.getBlockZ() + fz * -Z0;
        return new Frame(p.getWorld(), ox, l.getBlockY(), oz, fx, fz);
    }

    // --- Commands ---

    void ask(Player p) {
        Frame f = frameFor(p);
        pending.put(p.getUniqueId(), f);
        pendingAt.put(p.getUniqueId(), System.currentTimeMillis());
        plugin.lang().send(p, "build.confirm", Lang.tag("width", X1 - X0 + 1), Lang.tag("depth", Z1 - Z0 + 1),
                Lang.tag("from", f.minX() + ", " + f.minZ()), Lang.tag("to", f.maxX() + ", " + f.maxZ()));
    }

    void confirm(Player p) {
        Frame f = pending.remove(p.getUniqueId());
        Long at = pendingAt.remove(p.getUniqueId());
        if (f == null || at == null || System.currentTimeMillis() - at > 60_000) {
            plugin.lang().send(p, "build.nothing-pending");
            return;
        }
        if (busy) {
            plugin.lang().send(p, "build.busy");
            return;
        }
        for (Table t : plugin.tables().all()) {
            Location l = new Location(Bukkit.getWorld(t.world), t.x, t.y, t.z);
            if (l.getWorld() != null && f.contains(l)) {
                plugin.lang().send(p, "build.tables-in-way", Lang.tag("x", t.x), Lang.tag("z", t.z));
                return;
            }
        }
        build(p, f);
    }

    void undo(Player p) {
        if (busy) {
            plugin.lang().send(p, "build.busy");
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new File(dir, "builds.yml"));
        String found = null;
        Frame frame = null;
        for (String id : yaml.getKeys(false)) {
            World w = Bukkit.getWorld(yaml.getString(id + ".world", ""));
            if (w == null) continue;
            Frame f = new Frame(w, yaml.getInt(id + ".x"), yaml.getInt(id + ".y"), yaml.getInt(id + ".z"), yaml.getInt(id + ".fx"), yaml.getInt(id + ".fz"));
            if (f.contains(p.getLocation())) {
                found = id;
                frame = f;
            }
        }
        if (found == null) {
            plugin.lang().send(p, "build.undo-none");
            return;
        }
        File snap = new File(dir, found + ".gz");
        List<BlockData> palette = new ArrayList<>();
        int[] cells;
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(new FileInputStream(snap)))) {
            int n = in.readInt();
            for (int i = 0; i < n; i++) palette.add(Bukkit.createBlockData(in.readUTF()));
            cells = new int[in.readInt()];
            for (int i = 0; i < cells.length; i++) cells[i] = in.readInt();
        } catch (IOException | IllegalArgumentException e) {
            plugin.getLogger().log(Level.WARNING, "Could not read " + snap, e);
            plugin.lang().send(p, "build.undo-failed");
            return;
        }
        // Tables and signs first, then the blocks as they were.
        Frame f = frame;
        for (Table t : new ArrayList<>(plugin.tables().all())) {
            World w = Bukkit.getWorld(t.world);
            if (w != null && f.contains(new Location(w, t.x, t.y, t.z))) plugin.tables().remove(t);
        }
        removeSigns(f, found);
        List<int[]> order = new ArrayList<>();
        int i = 0;
        if (cells.length != (X1 - X0 + 1) * (Z1 - Z0 + 1) * (Y1 - Y0 + 1)) {
            plugin.lang().send(p, "build.undo-failed");
            return;
        }
        for (int ly = Y0; ly <= Y1; ly++) {
            for (int lz = Z0; lz <= Z1; lz++) {
                for (int lx = X0; lx <= X1; lx++) order.add(new int[] {lx, ly, lz, cells[i++]});
            }
        }
        busy = true;
        String id = found;
        plugin.lang().send(p, "build.undoing");
        run(order.size(), k -> {
            int[] c = order.get(k);
            Block b = f.at(c[0], c[1], c[2]);
            BlockData d = palette.get(c[3]);
            if (!b.getBlockData().equals(d)) b.setBlockData(d, false);
        }, () -> {
            busy = false;
            yaml.set(id, null);
            try {
                yaml.save(new File(dir, "builds.yml"));
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Could not save builds.yml", e);
            }
            if (!snap.delete()) plugin.getLogger().warning("Could not delete " + snap);
            if (p.isOnline()) plugin.lang().send(p, "build.undone");
        });
    }

    // --- Building ---

    private void build(Player p, Frame f) {
        String id = Long.toString(System.currentTimeMillis(), 36);
        // What is there now, kept for undo.
        Map<String, Integer> index = new HashMap<>();
        List<String> palette = new ArrayList<>();
        int size = (X1 - X0 + 1) * (Z1 - Z0 + 1) * (Y1 - Y0 + 1);
        int[] cells = new int[size];
        int i = 0;
        for (int ly = Y0; ly <= Y1; ly++) {
            for (int lz = Z0; lz <= Z1; lz++) {
                for (int lx = X0; lx <= X1; lx++) {
                    String s = f.at(lx, ly, lz).getBlockData().getAsString();
                    Integer k = index.get(s);
                    if (k == null) {
                        k = palette.size();
                        index.put(s, k);
                        palette.add(s);
                    }
                    cells[i++] = k;
                }
            }
        }
        if (!dir.isDirectory() && !dir.mkdirs()) {
            plugin.lang().send(p, "build.save-failed");
            return;
        }
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(new FileOutputStream(new File(dir, id + ".gz"))))) {
            out.writeInt(palette.size());
            for (String s : palette) out.writeUTF(s);
            out.writeInt(cells.length);
            for (int c : cells) out.writeInt(c);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not save the area before building", e);
            plugin.lang().send(p, "build.save-failed");
            return;
        }
        File meta = new File(dir, "builds.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(meta);
        yaml.set(id + ".world", f.w().getName());
        yaml.set(id + ".x", f.ox());
        yaml.set(id + ".y", f.oy());
        yaml.set(id + ".z", f.oz());
        yaml.set(id + ".fx", f.fx());
        yaml.set(id + ".fz", f.fz());
        yaml.set(id + ".by", p.getName());
        try {
            yaml.save(meta);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Could not save builds.yml", e);
        }

        HallPlan plan = HallPlan.make();
        Map<String, BlockData> made = new HashMap<>();
        List<int[]> order = new ArrayList<>();
        List<BlockData> data = new ArrayList<>();
        for (int ly = Y0; ly <= Y1; ly++) {
            for (int lz = Z0; lz <= Z1; lz++) {
                for (int lx = X0; lx <= X1; lx++) {
                    String b = plan.get(lx, ly, lz);
                    if (b == null) continue;
                    order.add(new int[] {lx, ly, lz});
                    data.add(made.computeIfAbsent(f.resolve(b), Bukkit::createBlockData));
                }
            }
        }
        busy = true;
        plugin.lang().send(p, "build.started", Lang.tag("blocks", order.size()));
        run(order.size(), k -> {
            int[] c = order.get(k);
            Block b = f.at(c[0], c[1], c[2]);
            BlockData d = data.get(k);
            if (!b.getBlockData().equals(d)) b.setBlockData(d, false);
        }, () -> {
            for (HallPlan.Sign s : plan.signs) sign(f, id, s);
            int placed = 0;
            for (HallPlan.Spot s : plan.spots) {
                if (plugin.tables().place(s.game(), f.w(), f.x(s.x(), s.z()), f.oy(), f.z(s.x(), s.z()), f.facing(s.dx(), s.dz())) != null) placed++;
                else plugin.getLogger().warning("Casino build: no room for " + s);
            }
            busy = false;
            if (p.isOnline()) plugin.lang().send(p, "build.done", Lang.tag("tables", placed));
        });
    }

    private interface Step {
        void at(int k);
    }

    /** Does {@code n} steps over several ticks, then {@code done}. */
    private void run(int n, Step step, Runnable done) {
        int[] next = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            int end = Math.min(n, next[0] + PER_TICK);
            for (int k = next[0]; k < end; k++) step.at(k);
            next[0] = end;
            if (end >= n) {
                task.cancel();
                done.run();
            }
        }, 1, 1);
    }

    // --- Signs ---

    /** A sign read from its {@code (dx, dz)} side, at a point of the frame. */
    private void sign(Frame f, String id, HallPlan.Sign s) {
        float lx = s.x(), ly = s.y(), lz = s.z(), scale = s.scale();
        int dlx = s.dx(), dlz = s.dz(), argb = s.argb();
        String text = s.text();
        double wx = f.ox() + 0.5 + (-f.fz() * lx + f.fx() * lz), wz = f.oz() + 0.5 + (f.fx() * lx + f.fz() * lz);
        Location at = new Location(f.w(), wx, f.oy() + ly, wz, f.facing(dlx, dlz), 0);
        f.w().spawn(at, TextDisplay.class, t -> {
            t.setBillboard(Display.Billboard.FIXED);
            t.setBrightness(new Display.Brightness(15, 15));
            t.setBackgroundColor(Color.fromARGB(argb));
            t.setShadowed(true);
            t.setLineWidth(1000);
            t.text(MiniText.of(text));
            t.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(scale), new Quaternionf()));
            t.getPersistentDataContainer().set(plugin.buildKey(), PersistentDataType.STRING, id);
        });
    }

    private void removeSigns(Frame f, String id) {
        for (int cx = f.minX() >> 4; cx <= f.maxX() >> 4; cx++) {
            for (int cz = f.minZ() >> 4; cz <= f.maxZ() >> 4; cz++) {
                for (Entity e : f.w().getChunkAt(cx, cz).getEntities()) {
                    if (id.equals(e.getPersistentDataContainer().get(plugin.buildKey(), PersistentDataType.STRING))) e.remove();
                }
            }
        }
    }
}
