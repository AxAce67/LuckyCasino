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
    static final int HALF_W = 56, DEPTH = 80, CEILING = 12, FRONT = -12, TOP = 18;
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
            return Math.min(x(-HALF_W, FRONT), x(HALF_W, DEPTH - 1));
        }

        int maxX() {
            return Math.max(x(-HALF_W, FRONT), x(HALF_W, DEPTH - 1));
        }

        int minZ() {
            return Math.min(z(-HALF_W, FRONT), z(HALF_W, DEPTH - 1));
        }

        int maxZ() {
            return Math.max(z(-HALF_W, FRONT), z(HALF_W, DEPTH - 1));
        }

        boolean contains(Location l) {
            return l.getWorld().equals(w) && l.getBlockX() >= minX() && l.getBlockX() <= maxX() && l.getBlockZ() >= minZ() && l.getBlockZ() <= maxZ()
                    && l.getBlockY() >= oy - 2 && l.getBlockY() <= oy + TOP + 2;
        }
    }

    /** A table to put down once the blocks are in. */
    private record Spot(String game, int lx, int lz, int dlx, int dlz) {}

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
        int ox = l.getBlockX() + fx * -FRONT, oz = l.getBlockZ() + fz * -FRONT;
        return new Frame(p.getWorld(), ox, l.getBlockY(), oz, fx, fz);
    }

    // --- Commands ---

    void ask(Player p) {
        Frame f = frameFor(p);
        pending.put(p.getUniqueId(), f);
        pendingAt.put(p.getUniqueId(), System.currentTimeMillis());
        plugin.lang().send(p, "build.confirm", Lang.tag("width", 2 * HALF_W + 1), Lang.tag("depth", DEPTH - FRONT),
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
        for (int ly = -1; ly <= TOP; ly++) {
            for (int lz = FRONT; lz < DEPTH; lz++) {
                for (int lx = -HALF_W; lx <= HALF_W; lx++) order.add(new int[] {lx, ly, lz, cells[i++]});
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
        int size = (2 * HALF_W + 1) * (DEPTH - FRONT) * (TOP + 2);
        int[] cells = new int[size];
        int i = 0;
        for (int ly = -1; ly <= TOP; ly++) {
            for (int lz = FRONT; lz < DEPTH; lz++) {
                for (int lx = -HALF_W; lx <= HALF_W; lx++) {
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

        Plan plan = new Plan(f);
        plan.draw();
        List<int[]> order = new ArrayList<>();
        for (int ly = -1; ly <= TOP; ly++) {
            for (int lz = FRONT; lz < DEPTH; lz++) {
                for (int lx = -HALF_W; lx <= HALF_W; lx++) {
                    if (plan.get(lx, ly, lz) != null) order.add(new int[] {lx, ly, lz});
                }
            }
        }
        busy = true;
        plugin.lang().send(p, "build.started", Lang.tag("blocks", order.size()));
        run(order.size(), k -> {
            int[] c = order.get(k);
            Block b = f.at(c[0], c[1], c[2]);
            BlockData d = plan.get(c[0], c[1], c[2]);
            if (!b.getBlockData().equals(d)) b.setBlockData(d, false);
        }, () -> {
            signs(f, id);
            int placed = 0;
            for (Spot s : spots()) {
                if (plugin.tables().place(s.game(), f.w(), f.x(s.lx(), s.lz()), f.oy(), f.z(s.lx(), s.lz()), f.facing(s.dlx(), s.dlz())) != null) placed++;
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

    // --- The tables ---

    /** Every table in the hall, with the way its players face it from. */
    static List<Spot> spots() {
        List<Spot> s = new ArrayList<>();
        int[] cols = {-20, -12, -4, 4, 12, 20};
        String[] row1 = {"blackjack", "blackjack", "blackjack", "blackjack", "blackjack", "blackjack"};
        String[] row2 = {"roulette", "baccarat", "roulette", "baccarat", "roulette", "baccarat"};
        String[] row3 = {"craps", "sicbo", "bigsix", "craps", "sicbo", "bigsix"};
        String[] row4 = {"holdem", "holdem", "baccarat", "roulette", "holdem", "holdem"};
        for (int i = 0; i < cols.length; i++) {
            // Two pits: in each, the dealers of two rows stand back to back, the players outside.
            s.add(new Spot(row1[i], cols[i], 22, 0, -1));
            s.add(new Spot(row2[i], cols[i], 30, 0, 1));
            s.add(new Spot(row3[i], cols[i], 42, 0, -1));
            s.add(new Spot(row4[i], cols[i], 50, 0, 1));
        }
        // High limit room.
        String[] vip = {"blackjack", "baccarat", "roulette", "baccarat", "blackjack"};
        for (int i = 0; i < vip.length; i++) s.add(new Spot(vip[i], -16 + 8 * i, 72, 0, -1));
        // Slot banks: pairs back to back along the left wing, a cross aisle in the middle.
        int[] banks = {-52, -45, -38, -31};
        for (int b : banks) {
            for (int lz = 16; lz <= 60; lz += 2) {
                if (lz >= 36 && lz <= 40) continue;
                s.add(new Spot("slot", b, lz, -1, 0));
                s.add(new Spot("slot", b + 1, lz, 1, 0));
            }
        }
        // Keno lounges and the race book on the right wing.
        for (int lx : new int[] {32, 41, 50}) s.add(new Spot("keno", lx, 20, 0, -1));
        for (int lx : new int[] {32, 41, 50}) {
            s.add(new Spot("race", lx, 34, 0, -1));
            s.add(new Spot("race", lx, 46, 0, -1));
        }
        // The rankings in the lobby, facing the door.
        s.add(new Spot("top", -12, 8, 0, -1));
        s.add(new Spot("top", 12, 8, 0, -1));
        return s;
    }

    // --- Signs ---

    private void signs(Frame f, String id) {
        sign(f, id, 0, 13.2f, -0.6f, 0, -1, 7f, "<gold><b>LUCKY CASINO", 0xC0100000);
        sign(f, id, 0, 11.4f, -0.6f, 0, -1, 2.2f, "<white>SLOTS  ·  TABLE GAMES  ·  KENO  ·  RACE BOOK  ·  HIGH LIMIT", 0x00000000);
        sign(f, id, -41.5f, 8.5f, 13.5f, 0, -1, 4f, "<light_purple><b>SLOTS", 0x80000000);
        sign(f, id, 0.5f, 9f, 13.5f, 0, -1, 4f, "<gold><b>TABLE GAMES", 0x80000000);
        sign(f, id, 41.5f, 8.5f, 13.5f, 0, -1, 3.5f, "<green><b>KENO  ·  RACE BOOK", 0x80000000);
        sign(f, id, 0.5f, 6.6f, 64.6f, 0, -1, 3f, "<gold><b>HIGH LIMIT", 0xA0200010);
        sign(f, id, -42f, 4.2f, 9.4f, 0, -1, 2.5f, "<yellow><b>CASHIER", 0x80000000);
        sign(f, id, 42f, 4.2f, 9.4f, 0, -1, 2.5f, "<aqua><b>BAR", 0x80000000);
        sign(f, id, -42f, 4.2f, 66.6f, 0, -1, 2.5f, "<aqua><b>LOUNGE", 0x80000000);
        sign(f, id, 42f, 4.2f, 66.6f, 0, -1, 2.5f, "<aqua><b>LOUNGE", 0x80000000);
    }

    /** A sign read from the {@code (dlx, dlz)} side, at a point of the frame. */
    private void sign(Frame f, String id, float lx, float ly, float lz, int dlx, int dlz, float scale, String text, int argb) {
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

    // --- The blocks ---

    /** What goes where; null leaves the block as it is. */
    private static final class Plan {
        private final Frame f;
        private final BlockData[] cells = new BlockData[(2 * HALF_W + 1) * (DEPTH - FRONT) * (TOP + 2)];
        private final Map<String, BlockData> made = new HashMap<>();

        Plan(Frame f) {
            this.f = f;
        }

        private int index(int lx, int ly, int lz) {
            if (lx < -HALF_W || lx > HALF_W || lz < FRONT || lz >= DEPTH || ly < -1 || ly > TOP) return -1;
            return ((ly + 1) * (DEPTH - FRONT) + (lz - FRONT)) * (2 * HALF_W + 1) + (lx + HALF_W);
        }

        BlockData get(int lx, int ly, int lz) {
            int i = index(lx, ly, lz);
            return i < 0 ? null : cells[i];
        }

        void set(int lx, int ly, int lz, String data) {
            int i = index(lx, ly, lz);
            if (i < 0) return;
            cells[i] = made.computeIfAbsent(data, Bukkit::createBlockData);
        }

        void fill(int x0, int y0, int z0, int x1, int y1, int z1, String data) {
            for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
                for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                    for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) set(x, y, z, data);
                }
            }
        }

        void draw() {
            shell();
            floor();
            ceiling();
            entrance();
            pillars();
            for (int lx : new int[] {-16, 0, 16}) {
                chandelier(lx, 26);
                chandelier(lx, 46);
            }
            chandelier(-8, 72);
            chandelier(8, 72);
            fountain();
            cashier();
            bar(30, 2, 44);
            highLimit();
            lounge(-54, -30);
            lounge(30, 54);
            lights();
        }

        private void shell() {
            // Inside cleared, from the floor to the ceiling.
            fill(-HALF_W + 1, 0, 1, HALF_W - 1, CEILING - 1, DEPTH - 2, "minecraft:air");
            for (int ly = 0; ly <= CEILING; ly++) {
                for (int lx = -HALF_W; lx <= HALF_W; lx++) {
                    set(lx, ly, 0, wall(lx, ly, true));
                    set(lx, ly, DEPTH - 1, wall(lx, ly, false));
                }
                for (int lz = 0; lz < DEPTH; lz++) {
                    set(-HALF_W, ly, lz, wall(lz, ly, false));
                    set(HALF_W, ly, lz, wall(lz, ly, false));
                }
            }
            // Roof, and a parapet with gold every few blocks.
            fill(-HALF_W, CEILING + 1, 0, HALF_W, CEILING + 1, DEPTH - 1, "minecraft:smooth_quartz");
            for (int lx = -HALF_W; lx <= HALF_W; lx++) {
                set(lx, CEILING + 2, 0, lx % 4 == 0 ? "minecraft:gold_block" : "minecraft:quartz_bricks");
                set(lx, CEILING + 2, DEPTH - 1, lx % 4 == 0 ? "minecraft:gold_block" : "minecraft:quartz_bricks");
            }
            for (int lz = 0; lz < DEPTH; lz++) {
                set(-HALF_W, CEILING + 2, lz, lz % 4 == 0 ? "minecraft:gold_block" : "minecraft:quartz_bricks");
                set(HALF_W, CEILING + 2, lz, lz % 4 == 0 ? "minecraft:gold_block" : "minecraft:quartz_bricks");
            }
            // The front rises above the roof for the name.
            for (int lx = -18; lx <= 18; lx++) {
                for (int ly = CEILING + 1; ly <= TOP; ly++) {
                    boolean edge = Math.abs(lx) == 18 || ly == TOP;
                    set(lx, ly, 0, edge ? "minecraft:gold_block" : ly == CEILING + 1 ? "minecraft:quartz_bricks" : "minecraft:black_concrete");
                }
            }
        }

        /** A wall block: dark base, quartz with a gold band, tall windows between pillars; pillars every 8. */
        private String wall(int along, int ly, boolean front) {
            if (Math.floorMod(along, 8) == 0) return ly == 0 || ly == CEILING ? "minecraft:gold_block" : "minecraft:quartz_pillar";
            if (ly == 0) return "minecraft:polished_blackstone_bricks";
            if (ly == 8) return "minecraft:gold_block";
            int m = Math.floorMod(along, 8);
            if (!front && ly >= 2 && ly <= 6 && m >= 3 && m <= 5) return "minecraft:black_stained_glass";
            if (ly == 1 || ly == 7) return "minecraft:chiseled_quartz_block";
            return "minecraft:smooth_quartz";
        }

        private void floor() {
            for (int lz = 0; lz < DEPTH; lz++) {
                for (int lx = -HALF_W; lx <= HALF_W; lx++) set(lx, -1, lz, floorAt(lx, lz));
            }
        }

        private String floorAt(int lx, int lz) {
            if (lz <= 12) {
                // The lobby: marble checks with a gold edge towards the floor.
                if (lz == 12) return "minecraft:gold_block";
                return ((lx >> 1) + (lz >> 1)) % 2 == 0 ? "minecraft:smooth_quartz" : "minecraft:polished_blackstone";
            }
            if (lz >= 65 && Math.abs(lx) <= 24) {
                // High limit: black with a gold lattice.
                return Math.floorMod(lx + lz, 6) == 0 || Math.floorMod(lx - lz, 6) == 0 ? "minecraft:yellow_wool" : "minecraft:black_wool";
            }
            // Casino carpet: red with a black lattice, gold where the lines cross.
            boolean a = Math.floorMod(lx + lz, 8) == 0, b = Math.floorMod(lx - lz, 8) == 0;
            if (a && b) return "minecraft:yellow_wool";
            if (a || b) return "minecraft:black_wool";
            if (Math.floorMod(lx + lz, 8) == 4 && Math.floorMod(lx - lz, 8) == 4) return "minecraft:orange_wool";
            return "minecraft:red_wool";
        }

        private void ceiling() {
            for (int lz = 1; lz < DEPTH - 1; lz++) {
                for (int lx = -HALF_W + 1; lx < HALF_W; lx++) {
                    String c;
                    if (Math.floorMod(lx, 6) == 0 && Math.floorMod(lz, 6) == 3) c = "minecraft:sea_lantern";
                    else if (Math.floorMod(lx, 12) == 6 || Math.floorMod(lz, 12) == 9) c = "minecraft:smooth_quartz";
                    else c = "minecraft:dark_oak_planks";
                    set(lx, CEILING, lz, c);
                }
            }
        }

        private void entrance() {
            // The doorway, framed in gold.
            fill(-4, 0, 0, 4, 6, 0, "minecraft:air");
            for (int ly = 0; ly <= 7; ly++) {
                set(-5, ly, 0, "minecraft:gold_block");
                set(5, ly, 0, "minecraft:gold_block");
            }
            fill(-5, 7, 0, 5, 7, 0, "minecraft:gold_block");
            // A canopy over the runway on four pillars.
            fill(-7, 0, FRONT, 7, 8, -1, "minecraft:air");
            fill(-7, 8, -7, 7, 8, -1, "minecraft:smooth_quartz_slab[type=bottom]");
            for (int lx = -7; lx <= 7; lx++) set(lx, 8, -7, "minecraft:gold_block");
            for (int lz = -7; lz <= -1; lz++) {
                set(-7, 8, lz, "minecraft:gold_block");
                set(7, 8, lz, "minecraft:gold_block");
            }
            for (int lx : new int[] {-7, 7}) {
                for (int ly = 0; ly <= 7; ly++) set(lx, ly, -7, "minecraft:quartz_pillar");
            }
            for (int lx = -6; lx <= 6; lx += 4) set(lx, 7, -4, "minecraft:lantern[hanging=true]");
            // The red carpet, edged in gold, with lamp posts.
            for (int lz = FRONT; lz <= -1; lz++) {
                for (int lx = -4; lx <= 4; lx++) set(lx, -1, lz, Math.abs(lx) == 4 ? "minecraft:gold_block" : "minecraft:red_wool");
            }
            for (int lz = -10; lz <= -2; lz += 4) {
                for (int lx : new int[] {-6, 6}) {
                    set(lx, -1, lz, "minecraft:polished_blackstone");
                    set(lx, 0, lz, "minecraft:polished_blackstone_wall");
                    set(lx, 1, lz, "minecraft:polished_blackstone_wall");
                    set(lx, 2, lz, "minecraft:lantern");
                }
            }
        }

        /** Columns between the wings and the pits. */
        private void pillars() {
            for (int lx : new int[] {-26, 26}) {
                for (int lz = 16; lz <= 64; lz += 16) {
                    for (int ly = 0; ly < CEILING; ly++) set(lx, ly, lz, ly == 0 || ly == CEILING - 1 ? "minecraft:gold_block" : "minecraft:quartz_pillar");
                }
            }
        }

        private void chandelier(int lx, int lz) {
            for (int ly = CEILING - 1; ly >= 9; ly--) set(lx, ly, lz, "minecraft:chain");
            set(lx, 8, lz, "minecraft:gold_block");
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                set(lx + d[0], 8, lz + d[1], "minecraft:gold_block");
                set(lx + 2 * d[0], 8, lz + 2 * d[1], "minecraft:end_rod[facing=up]");
                set(lx + d[0], 7, lz + d[1], "minecraft:lantern[hanging=true]");
            }
            for (int[] d : new int[][] {{1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) set(lx + d[0], 8, lz + d[1], "minecraft:end_rod[facing=up]");
            set(lx, 7, lz, "minecraft:sea_lantern");
        }

        private void fountain() {
            int cz = 6;
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    boolean rim = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                    if (Math.abs(dx) == 3 && Math.abs(dz) == 3) continue;
                    set(dx, 0, cz + dz, rim ? "minecraft:quartz_bricks" : "minecraft:water");
                    set(dx, -1, cz + dz, rim ? "minecraft:smooth_quartz" : "minecraft:sea_lantern");
                }
            }
            for (int ly = 0; ly <= 2; ly++) set(0, ly, cz, ly == 2 ? "minecraft:gold_block" : "minecraft:quartz_pillar");
            set(0, 3, cz, "minecraft:water");
        }

        private void cashier() {
            // A cage: counter with bars above, a back office.
            for (int lx = -50; lx <= -34; lx++) {
                set(lx, 0, 9, "minecraft:polished_blackstone_bricks");
                set(lx, 1, 9, "minecraft:smooth_quartz_slab[type=bottom]");
                for (int ly = 2; ly <= 3; ly++) set(lx, ly, 9, Math.floorMod(lx, 4) == 2 ? "minecraft:gold_block" : "minecraft:iron_bars");
                set(lx, 4, 9, "minecraft:gold_block");
            }
            for (int lz = 1; lz <= 9; lz++) {
                for (int ly = 0; ly <= 4; ly++) {
                    set(-51, ly, lz, "minecraft:smooth_quartz");
                    set(-33, ly, lz, "minecraft:smooth_quartz");
                }
            }
            for (int lx = -49; lx <= -35; lx += 3) set(lx, 0, 3, "minecraft:dark_oak_stairs[facing=" + f.dir(0, -1) + "]");
        }

        private void bar(int x0, int z0, int x1) {
            int lz = 9;
            for (int lx = x0; lx <= x1; lx++) {
                set(lx, 0, lz, "minecraft:stripped_dark_oak_wood");
                set(lx, 1, lz, "minecraft:smooth_quartz_slab[type=bottom]");
                set(lx, 0, z0 + 1, "minecraft:barrel[facing=up]");
                set(lx, 1, z0 + 1, Math.floorMod(lx, 3) == 0 ? "minecraft:sea_lantern" : "minecraft:barrel[facing=up]");
                if (Math.floorMod(lx, 3) == 1) {
                    set(lx, 0, lz + 2, "minecraft:dark_oak_fence");
                    set(lx, 1, lz + 2, "minecraft:red_carpet");
                }
            }
        }

        private void highLimit() {
            // Glass walls with gold posts, a wide way in.
            for (int lx = -24; lx <= 24; lx++) {
                if (Math.abs(lx) <= 3) continue;
                for (int ly = 0; ly <= 5; ly++) set(lx, ly, 65, Math.floorMod(lx, 4) == 0 || ly == 5 ? "minecraft:gold_block" : "minecraft:glass");
            }
            for (int lz = 65; lz < DEPTH - 1; lz++) {
                for (int ly = 0; ly <= 5; ly++) {
                    String g = Math.floorMod(lz, 4) == 1 || ly == 5 ? "minecraft:gold_block" : "minecraft:glass";
                    set(-24, ly, lz, g);
                    set(24, ly, lz, g);
                }
            }
            fill(-3, 5, 65, 3, 5, 65, "minecraft:gold_block");
            for (int lx : new int[] {-3, 3}) for (int ly = 0; ly <= 4; ly++) set(lx, ly, 65, "minecraft:gold_block");
        }

        private void lounge(int x0, int x1) {
            // Sofas along the back wall, low tables, plants.
            for (int lx = x0; lx <= x1; lx++) {
                if (Math.floorMod(lx, 6) == 0) {
                    set(lx, 0, 77, "minecraft:potted_azalea_bush");
                    continue;
                }
                set(lx, 0, 77, "minecraft:red_wool");
                set(lx, 0, 76, "minecraft:dark_oak_stairs[facing=" + f.dir(0, 1) + "]");
                if (Math.floorMod(lx, 6) == 3) set(lx, 0, 73, "minecraft:dark_oak_slab[type=bottom]");
            }
        }

        /** Hidden light so the floor is bright under the high ceiling. */
        private void lights() {
            for (int lz = 4; lz < DEPTH - 1; lz += 6) {
                for (int lx = -HALF_W + 4; lx < HALF_W; lx += 6) {
                    if (get(lx, 9, lz) == null || get(lx, 9, lz).getMaterial() == Material.AIR) set(lx, 9, lz, "minecraft:light[level=15]");
                }
            }
        }
    }
}
