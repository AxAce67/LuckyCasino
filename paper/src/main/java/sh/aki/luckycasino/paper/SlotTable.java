package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckycasino.core.SlotRules;

/**
 * A slot machine in the world, built from display entities. The entities are not saved with the
 * chunk: they are made when the chunk loads and dropped when it unloads, so nothing is left behind.
 *
 * <p>Layout is in the machine's own frame: x to its right, y up, z out of its front, origin at the
 * middle of the block it stands in. {@link #facing} turns that frame to the world.
 */
final class SlotTable {
    private static final float[] REEL_X = {-0.22f, 0f, 0.22f};
    private static final float[] ROW_Y = {1.01f, 0.82f, 0.63f};
    private static final float CELL = 0.18f;

    final UUID id;
    final String world;
    final int x, y, z;
    /** Degrees, a multiple of 90: 0 faces south (+z), 90 west, 180 north, 270 east. */
    final int facing;

    private final List<Entity> parts = new ArrayList<>();
    private ItemDisplay[][] cells;
    private BlockDisplay[] lever;
    private TextDisplay label;
    private Interaction hit;

    private Slots.Play play;
    private Reels reels;
    private BukkitTask task;
    private int ticks;

    SlotTable(UUID id, String world, int x, int y, int z, int facing) {
        this.id = id;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.facing = Math.floorMod(facing, 360);
    }

    boolean spawned() {
        return hit != null && hit.isValid();
    }

    boolean inChunk(World w, int chunkX, int chunkZ) {
        return w.getName().equals(world) && x >> 4 == chunkX && z >> 4 == chunkZ;
    }

    Location base(World w) {
        return new Location(w, x + 0.5, y, z + 0.5);
    }

    private Quaternionf turn() {
        // Facing 0 keeps the front on +z; each 90 degrees turns the front clockwise seen from above (south, west, north, east).
        return new Quaternionf().rotationY((float) Math.toRadians(-facing));
    }

    /** A box of a block, centred at {@code c} with size {@code s}, optionally tipped about {@code pivot} around x. */
    private Transformation box(Vector3f c, Vector3f s, Vector3f pivot, float tip) {
        Quaternionf turn = turn();
        Quaternionf tipRot = new Quaternionf().rotationX(tip);
        // Block models span 0..1 from their corner, so move the corner to c - s/2 (then tip about the pivot).
        Vector3f corner = new Vector3f(c).sub(new Vector3f(s).mul(0.5f));
        Vector3f local = pivot == null ? corner : new Vector3f(corner).sub(pivot).rotate(tipRot).add(pivot);
        Vector3f t = local.rotate(new Quaternionf(turn));
        Quaternionf left = new Quaternionf(turn).mul(tipRot);
        return new Transformation(t, left, new Vector3f(s), new Quaternionf());
    }

    private Transformation item(Vector3f c, float scale) {
        Quaternionf turn = turn();
        return new Transformation(new Vector3f(c).rotate(new Quaternionf(turn)), turn, new Vector3f(scale), new Quaternionf());
    }

    void spawn(LuckyCasinoPlugin plugin) {
        World w = Bukkit.getWorld(world);
        if (w == null || spawned()) return;
        despawn();
        Location at = base(w);
        Material body = Material.RED_CONCRETE, trim = Material.GOLD_BLOCK;

        block(plugin, at, body, new Vector3f(0, 0.6f, 0), new Vector3f(0.9f, 1.2f, 0.7f));
        block(plugin, at, trim, new Vector3f(0, 1.275f, 0), new Vector3f(0.94f, 0.15f, 0.74f));
        block(plugin, at, trim, new Vector3f(0, 0.04f, 0), new Vector3f(0.94f, 0.08f, 0.74f));
        block(plugin, at, Material.BLACK_CONCRETE, new Vector3f(0, 0.82f, 0.354f), new Vector3f(0.78f, 0.66f, 0.008f));
        block(plugin, at, Material.WHITE_CONCRETE, new Vector3f(0, 0.82f, 0.36f), new Vector3f(0.7f, 0.58f, 0.008f));
        for (float side : new float[] {-0.37f, 0.37f}) {
            block(plugin, at, Material.RED_CONCRETE, new Vector3f(side, ROW_Y[1], 0.366f), new Vector3f(0.04f, 0.04f, 0.01f));
        }
        lever = new BlockDisplay[] {
                block(plugin, at, Material.BLACK_CONCRETE, new Vector3f(0.49f, 0.97f, 0), new Vector3f(0.05f, 0.34f, 0.05f)),
                block(plugin, at, Material.RED_CONCRETE, new Vector3f(0.49f, 1.17f, 0), new Vector3f(0.12f, 0.12f, 0.12f)),
        };
        block(plugin, at, Material.GOLD_BLOCK, new Vector3f(0.47f, 0.8f, 0), new Vector3f(0.06f, 0.1f, 0.1f));

        SlotRules rules = plugin.slots().settings().rules();
        int reelsShown = Math.min(REEL_X.length, rules.reels().size());
        cells = new ItemDisplay[reelsShown][3];
        java.util.Random r = new java.util.Random(id.getLeastSignificantBits());
        for (int reel = 0; reel < reelsShown; reel++) {
            int stop = r.nextInt(rules.reels().get(reel).size());
            for (int row = 0; row < 3; row++) {
                String symbol = rules.symbolAt(reel, stop, row - 1);
                Transformation t = item(new Vector3f(REEL_X[reel], ROW_Y[row], 0.37f), CELL);
                cells[reel][row] = w.spawn(at, ItemDisplay.class, d -> {
                    prepare(plugin, d);
                    d.setItemStack(plugin.slots().symbol(symbol));
                    d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                    d.setTransformation(t);
                });
                parts.add(cells[reel][row]);
            }
        }

        label = w.spawn(at.clone().add(0, 1.62, 0), TextDisplay.class, d -> {
            prepare(plugin, d);
            d.setBillboard(Display.Billboard.CENTER);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.6f), new Quaternionf()));
            d.text(Component.text("SLOTS"));
        });
        parts.add(label);
        idleLabel(plugin);

        hit = w.spawn(at, Interaction.class, i -> {
            plugin.tag(i, id);
            i.setPersistent(false);
            i.setInteractionWidth(1.0f);
            i.setInteractionHeight(1.45f);
            i.setResponsive(true);
        });
        parts.add(hit);
    }

    private void prepare(LuckyCasinoPlugin plugin, Display d) {
        plugin.tag(d, id);
        d.setPersistent(false);
        d.setViewRange(0.6f);
        // Lit evenly, so the machine reads the same in a dark hall.
        d.setBrightness(new Display.Brightness(15, 15));
    }

    private BlockDisplay block(LuckyCasinoPlugin plugin, Location at, Material m, Vector3f c, Vector3f s) {
        BlockData data = m.createBlockData();
        Transformation t = box(c, s, null, 0);
        BlockDisplay d = at.getWorld().spawn(at, BlockDisplay.class, b -> {
            prepare(plugin, b);
            b.setBlock(data);
            b.setTransformation(t);
        });
        parts.add(d);
        return d;
    }

    private void pullLever(boolean down) {
        if (lever == null) return;
        Vector3f pivot = new Vector3f(0.49f, 0.8f, 0);
        float tip = down ? (float) Math.toRadians(70) : 0f;
        Vector3f[][] shapes = {
                {new Vector3f(0.49f, 0.97f, 0), new Vector3f(0.05f, 0.34f, 0.05f)},
                {new Vector3f(0.49f, 1.17f, 0), new Vector3f(0.12f, 0.12f, 0.12f)},
        };
        for (int i = 0; i < lever.length; i++) {
            if (!lever[i].isValid()) continue;
            lever[i].setInterpolationDelay(0);
            lever[i].setInterpolationDuration(4);
            lever[i].setTransformation(box(shapes[i][0], shapes[i][1], pivot, tip));
        }
    }

    private void idleLabel(LuckyCasinoPlugin plugin) {
        if (label == null) return;
        // Text displays are seen by everyone, so the hint is in English; players get their own language in chat.
        label.text(Component.text().append(MiniText.of("<gold><b>SLOTS</b>")).appendNewline()
                .append(MiniText.of("<gray>Right-click: spin  Left-click: bet")).build());
    }

    void despawn() {
        for (Entity e : parts) if (e.isValid()) e.remove();
        parts.clear();
        cells = null;
        lever = null;
        label = null;
        hit = null;
    }

    boolean owns(Entity e) {
        return e == hit;
    }

    boolean busy() {
        return play != null;
    }

    /** Left-click, or sneak + right-click: the next bet. */
    void changeBet(LuckyCasinoPlugin plugin, Player p) {
        if (play != null && play.player == p) return;
        Slots slots = plugin.slots();
        slots.changeBet(p, 1);
        slots.showStatus(p);
        p.playSound(hit.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
    }

    void use(LuckyCasinoPlugin plugin, Player p) {
        Slots slots = plugin.slots();
        if (p.isSneaking()) {
            changeBet(plugin, p);
            return;
        }
        if (play != null) {
            if (play.player != p) plugin.lang().send(p, "busy");
            return;
        }
        play = slots.start(p);
        if (play == null) return;
        slots.showStatus(p);
        reels = new Reels(play.rules, play.spin.stops());
        World w = hit.getWorld();
        Location at = base(w).add(0, 0.8, 0);
        w.playSound(at, Sound.BLOCK_LEVER_CLICK, 1f, 0.8f);
        pullLever(true);
        if (label != null) {
            label.text(Component.text().append(MiniText.of("<gold><b>SLOTS</b>")).appendNewline()
                    .append(MiniText.of("<white>" + MiniText.escape(p.getName()) + "  <yellow>" + MiniText.escape(slots.money(play.bet))))
                    .build());
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(plugin), 1, 1);
    }

    private void tick(LuckyCasinoPlugin plugin) {
        if (!spawned()) {
            finish(plugin);
            return;
        }
        // The lever springs back once the reels get going.
        if (++ticks == 5) pullLever(false);
        int stopped = reels.tick();
        drawCells(plugin);
        World w = hit.getWorld();
        Location at = base(w).add(0, 0.8, 0);
        for (int i = 0; i < reels.count(); i++) {
            if ((stopped & 1 << i) != 0) w.playSound(at, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.8f, 1.0f + i * 0.15f);
        }
        if (stopped == 0) w.playSound(at, Sound.BLOCK_NOTE_BLOCK_HAT, 0.25f, 1.6f);
        if (reels.done()) finish(plugin);
    }

    private void drawCells(LuckyCasinoPlugin plugin) {
        if (cells == null) return;
        for (int reel = 0; reel < cells.length && reel < reels.count(); reel++) {
            for (int row = 0; row < 3; row++) {
                ItemDisplay d = cells[reel][row];
                if (d.isValid()) d.setItemStack(plugin.slots().symbol(reels.symbol(reel, row - 1)));
            }
        }
    }

    /** Ends the spin now (also when the chunk unloads or the plugin stops) and pays. */
    void finish(LuckyCasinoPlugin plugin) {
        if (play == null) return;
        if (task != null) task.cancel();
        task = null;
        ticks = 0;
        reels.finish();
        Slots.Play done = play;
        play = null;
        if (spawned()) {
            drawCells(plugin);
            pullLever(false);
        }
        reels = null;
        done.settle();
        plugin.slots().showStatus(done.player);
        if (!spawned()) return;
        World w = hit.getWorld();
        Location at = base(w).add(0, 1.2, 0.3);
        long paid = done.spin.won() ? done.payout() : 0;
        if (label != null) {
            if (paid > 0) {
                label.text(Component.text().append(MiniText.of("<gold><b>SLOTS</b>")).appendNewline()
                        .append(MiniText.of("<gold><b>+" + MiniText.escape(plugin.slots().money(paid)) + "</b>")).build());
            } else {
                idleLabel(plugin);
            }
        }
        if (paid > 0) {
            boolean jackpot = done.spin.pay().jackpot();
            w.spawnParticle(jackpot ? Particle.TOTEM_OF_UNDYING : Particle.HAPPY_VILLAGER, at, jackpot ? 80 : 15, 0.3, 0.3, 0.3, jackpot ? 0.4 : 0);
            if (jackpot) w.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1f, 1f);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (play == null) idleLabel(plugin);
            }, 100);
        }
    }

    static boolean isPart(LuckyCasinoPlugin plugin, Entity e) {
        return e.getPersistentDataContainer().has(plugin.tableKey(), PersistentDataType.STRING);
    }
}
