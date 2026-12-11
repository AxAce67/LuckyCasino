package sh.aki.luckycasino.paper;

import org.bukkit.Color;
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

/** A slot machine in the world: cabinet, 3×3 window, lever and a sign on top. */
final class SlotTable extends Table {
    private static final float[] REEL_X = {-0.22f, 0f, 0.22f};
    // The reels are drums: rows sit on a circle round an axis behind the window, tilted to match (top row first).
    // Same numbers as tools/draw-slot.py.
    private static final float REEL_Y = 0.96f, REEL_R = 0.34f, AXIS_Z = -0.01f;
    private static final float[] ROW_ANGLE = {(float) Math.toRadians(30), 0f, (float) Math.toRadians(-30)};
    private static final float CELL = 0.17f;
    /** Button x and size, left to right: BET, MAX, SPIN. */
    private static final float[][] BUTTONS = {{-0.29f, 0.12f}, {-0.11f, 0.12f}, {0.21f, 0.14f}};

    private ItemDisplay[][] cells;
    private BlockDisplay[] lever;
    private TextDisplay label;
    private Interaction hit;
    /** BET, MAX and SPIN: the caps, their click boxes, and the lever's click box. */
    private final ItemDisplay[] buttons = new ItemDisplay[3];
    private final Interaction[] buttonHits = new Interaction[3];
    private Interaction leverHit, hitTop;

    private Slots.Play play;
    /** The last win's words and lit symbols; cleared on the next spin. */
    private final List<Entity> effects = new ArrayList<>();
    private Reels reels;
    private BukkitTask task;
    private int ticks;

    SlotTable(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return "slot";
    }

    @Override
    boolean spawned() {
        return hit != null && hit.isValid();
    }

    @Override
    protected void build(LuckyCasinoPlugin plugin, World w, Location at) {
        model(plugin, at, Settings.SLOT_MACHINE, new Vector3f(0, 0, 0), 1f, 0);
        // Buttons on the deck: BET, MAX, SPIN.
        String[] ids = {Settings.SLOT_BET, Settings.SLOT_MAX, Settings.SLOT_SPIN};
        for (int i = 0; i < 3; i++) {
            float sc = BUTTONS[i][1];
            this.buttons[i] = model(plugin, at, ids[i], new Vector3f(BUTTONS[i][0], 0.68f - 0.40f * sc, 0.435f), sc, 0);
            plainBlock(plugin, at, new Material[] {Material.YELLOW_CONCRETE, Material.ORANGE_CONCRETE, Material.LIME_CONCRETE}[i],
                    new Vector3f(BUTTONS[i][0], 0.69f, 0.435f), new Vector3f(sc, 0.02f, 0.09f));
            buttonHits[i] = clickable(plugin, at(w, BUTTONS[i][0], 0.665f, 0.435f), sc + 0.02f, 0.06f);
        }
        // Without the pack: the same shape in blocks, open in front of the drums.
        Material body = Material.GRAY_CONCRETE, trim = Material.GOLD_BLOCK;
        plainBlock(plugin, at, Material.IRON_BLOCK, new Vector3f(0, 0.05f, 0), new Vector3f(0.94f, 0.1f, 0.7f));
        plainBlock(plugin, at, body, new Vector3f(0, 0.36f, 0), new Vector3f(0.9f, 0.52f, 0.66f));
        plainBlock(plugin, at, Material.BLACK_CONCRETE, new Vector3f(0, 0.65f, 0.07f), new Vector3f(0.92f, 0.06f, 0.82f));
        plainBlock(plugin, at, body, new Vector3f(0, 1.02f, -0.28f), new Vector3f(0.9f, 0.68f, 0.12f));
        plainBlock(plugin, at, Material.BLACK_CONCRETE, new Vector3f(0, 0.96f, -0.21f), new Vector3f(0.67f, 0.54f, 0.02f));
        for (float side : new float[] {-1, 1}) {
            plainBlock(plugin, at, body, new Vector3f(side * 0.3875f, 1.02f, 0.07f), new Vector3f(0.125f, 0.68f, 0.58f));
        }
        plainBlock(plugin, at, trim, new Vector3f(0, 1.295f, 0.07f), new Vector3f(0.65f, 0.13f, 0.58f));
        plainBlock(plugin, at, Material.BLACK_CONCRETE, new Vector3f(0, 1.44f, 0.01f), new Vector3f(0.9f, 0.16f, 0.68f));
        plainBlock(plugin, at, body, new Vector3f(0, 1.65f, 0f), new Vector3f(0.92f, 0.26f, 0.66f));
        plainBlock(plugin, at, Material.IRON_BLOCK, new Vector3f(0, 1.79f, 0f), new Vector3f(0.94f, 0.02f, 0.68f));
        for (float side : new float[] {-1, 1}) {
            plainBlock(plugin, at, Material.RED_CONCRETE, new Vector3f(side * 0.31f, REEL_Y, 0.345f), new Vector3f(0.03f, 0.03f, 0.01f));
        }
        // Drum faces behind the symbols, for everyone.
        for (float x : REEL_X) {
            for (float a : ROW_ANGLE) {
                Vector3f c = rowPoint(x, a, -0.008f);
                block(plugin, at, Material.WHITE_CONCRETE, c, new Vector3f(0.205f, 0.19f, 0.004f)).setTransformation(
                        box(c, new Vector3f(0.205f, 0.19f, 0.004f), c, -a));
            }
        }
        lever = new BlockDisplay[] {
                block(plugin, at, Material.IRON_BLOCK, new Vector3f(0.49f, 0.97f, 0), new Vector3f(0.04f, 0.34f, 0.04f)),
                block(plugin, at, Material.RED_CONCRETE, new Vector3f(0.49f, 1.17f, 0), new Vector3f(0.12f, 0.12f, 0.12f)),
        };
        block(plugin, at, Material.IRON_BLOCK, new Vector3f(0.475f, 0.8f, 0), new Vector3f(0.05f, 0.12f, 0.12f));

        SlotRules rules = plugin.slots().settings().rules();
        int reelsShown = Math.min(REEL_X.length, rules.reels().size());
        cells = new ItemDisplay[reelsShown][3];
        java.util.Random r = new java.util.Random(id.getLeastSignificantBits());
        for (int reel = 0; reel < reelsShown; reel++) {
            int stop = r.nextInt(rules.reels().get(reel).size());
            for (int row = 0; row < 3; row++) {
                String symbol = rules.symbolAt(reel, stop, row - 1);
                cells[reel][row] = itemDisplay(plugin, at, plugin.slots().symbol(symbol),
                        cellTransform(reel, row));
            }
        }

        label = text(plugin, at.clone().add(0, 2.0, 0), 0.45f);
        idleLabel(plugin);
        plugin.jackpot().sign(text(plugin, at.clone().add(0, 2.42, 0), 0.4f));
        hit = clickable(plugin, at(w, 0, 0.72f, -0.12f), 0.76f, 1.1f);
        // Round the barrier in the upper block, so clicks reach the machine rather than the barrier.
        hitTop = clickable(plugin, at(w, 0, 1.0f, 0), 1.04f, 0.85f);
        leverHit = clickable(plugin, at(w, 0.49f, 0.74f, 0), 0.16f, 0.52f);
    }

    /** A point on a drum: {@code a} radians up from the front, {@code out} further out from the axis. */
    private static Vector3f rowPoint(float x, float a, float out) {
        float r = REEL_R + out;
        return new Vector3f(x, REEL_Y + (float) Math.sin(a) * r, AXIS_Z + (float) Math.cos(a) * r);
    }

    /** A symbol on its drum, tilted back above the middle row and forward below it. */
    private Transformation cellTransform(int reel, int row) {
        float a = ROW_ANGLE[row];
        Vector3f c = rowPoint(REEL_X[reel], a, 0).rotate(turn());
        Quaternionf rot = new Quaternionf(turn()).rotateX(-a);
        return new Transformation(c, rot, new Vector3f(CELL), new Quaternionf());
    }

    private boolean leverDown;

    /** A button goes down and comes back up. */
    private void press(LuckyCasinoPlugin plugin, int i) {
        ItemDisplay b = buttons[i];
        if (b == null || !b.isValid()) return;
        Transformation up = b.getTransformation();
        Vector3f down = new Vector3f(0, -0.012f, 0).add(up.getTranslation());
        b.setInterpolationDelay(0);
        b.setInterpolationDuration(2);
        b.setTransformation(new Transformation(down, up.getLeftRotation(), up.getScale(), up.getRightRotation()));
        b.getWorld().playSound(b.getLocation(), Sound.BLOCK_STONE_BUTTON_CLICK_ON, 0.6f, 1.6f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!b.isValid()) return;
            b.setInterpolationDelay(0);
            b.setInterpolationDuration(3);
            b.setTransformation(up);
        }, 4);
    }

    private void pullLever(boolean down) {
        if (lever == null || down == leverDown) return;
        leverDown = down;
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
        // Text displays are seen by everyone, so the hint is in the server's language; players get their own in chat.
        label.text(Component.text().append(MiniText.of("<gold><b>" + sign(plugin, "sign.title.slot") + "</b>")).appendNewline()
                .append(MiniText.of(sign(plugin, "sign.slot"))).appendNewline().append(MiniText.of(sign(plugin, "sign.chips"))).build());
    }

    /** Only the upper block: the lower one keeps the button deck clickable. A player can't fit under it anyway. */
    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-0.45f, -0.35f, 0.45f, 0.35f, 1, 2));
    }

    @Override
    void ambient(LuckyCasinoPlugin plugin, int beat) {
        if (!spawned() || play != null || label == null || !effects.isEmpty()) return;
        // Free: the sign glows in turn, calling players over.
        String title = beat % 2 == 0 ? "<gold><b>" + sign(plugin, "sign.title.slot") + "</b>" : "<yellow><b>" + sign(plugin, "sign.title.slot") + "</b>";
        label.text(Component.text().append(MiniText.of(title)).appendNewline()
                .append(MiniText.of(sign(plugin, "sign.slot"))).appendNewline().append(MiniText.of(sign(plugin, "sign.chips"))).build());
    }

    /** Takes down the last win: the words go and the symbols stop glowing. */
    private void clearWin() {
        for (Entity e : effects) e.remove();
        effects.clear();
        if (cells == null) return;
        for (ItemDisplay[] reel : cells) for (ItemDisplay d : reel) if (d != null && d.isValid()) d.setGlowing(false);
    }

    @Override
    protected void cleared() {
        effects.clear();
        cells = null;
        lever = null;
        leverDown = false;
        java.util.Arrays.fill(buttons, null);
        java.util.Arrays.fill(buttonHits, null);
        leverHit = null;
        hitTop = null;
        label = null;
        hit = null;
    }

    /** Left-click: the next chip up (sneak + right-click opens the chip menu instead). */
    void changeBet(LuckyCasinoPlugin plugin, Player p) {
        if (play != null && play.player == p) return;
        Slots slots = plugin.slots();
        slots.changeBet(p, 1);
        slots.showStatus(p);
        p.playSound(hit.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
    }

    @Override
    void hit(LuckyCasinoPlugin plugin, Player p, Entity part) {
        if (part == buttonHits[0] || part == buttonHits[1] || part == buttonHits[2]) {
            use(plugin, p, part);
            return;
        }
        changeBet(plugin, p);
    }

    @Override
    void use(LuckyCasinoPlugin plugin, Player p, Entity part) {
        Slots slots = plugin.slots();
        for (int i = 0; i < 2; i++) {
            if (part == buttonHits[i]) {
                press(plugin, i);
                if (play != null && play.player == p) return;
                if (i == 0) slots.changeBet(p, 1);
                else slots.maxBet(p);
                slots.showStatus(p);
                return;
            }
        }
        if (part == buttonHits[2]) press(plugin, 2);
        if (play != null) {
            // Your own spin: a second press stops the reels at once, as on a real machine.
            if (play.player != p) plugin.lang().send(p, "busy");
            else if (ticks > 5) {
                hit.getWorld().playSound(base(hit.getWorld()).add(0, 0.8, 0), Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.8f, 1.2f);
                finish(plugin);
            }
            return;
        }
        play = slots.start(p);
        if (play == null) return;
        clearWin();
        slots.showStatus(p);
        reels = new Reels(play.rules, play.spin.stops());
        World w = hit.getWorld();
        Location at = base(w).add(0, 0.8, 0);
        w.playSound(at, Sound.BLOCK_LEVER_CLICK, 1f, 0.8f);
        pullLever(true);
        if (label != null) {
            label.text(Component.text().append(MiniText.of("<gold><b>" + sign(plugin, "sign.title.slot") + "</b>")).appendNewline()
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

    @Override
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
        // The result is in the action bar for a moment: leave it there.
        if (!plugin.showingResult(done.player)) plugin.slots().showStatus(done.player);
        if (!spawned()) return;
        World w = hit.getWorld();
        Location at = base(w).add(0, 1.2, 0.3);
        long paid = done.paid;
        if (label != null) {
            if (paid > 0) {
                label.text(Component.text().append(MiniText.of("<gold><b>" + sign(plugin, "sign.title.slot") + "</b>")).appendNewline()
                        .append(MiniText.of("<gold><b>+" + MiniText.escape(plugin.slots().money(paid - done.bet)) + "</b>")).build());
            } else {
                idleLabel(plugin);
            }
        }
        if (paid > 0) {
            boolean jackpot = done.spin.pay().jackpot();
            w.spawnParticle(jackpot ? Particle.TOTEM_OF_UNDYING : Particle.HAPPY_VILLAGER, at, jackpot ? 80 : 15, 0.3, 0.3, 0.3, jackpot ? 0.4 : 0);
            // The symbols that made the line glow gold.
            if (cells != null && done.spin.pay() != null) {
                List<String> pattern = done.spin.pay().pattern();
                for (int reel = 0; reel < cells.length && reel < pattern.size(); reel++) {
                    if (pattern.get(reel).equals("*")) continue;
                    ItemDisplay d = cells[reel][1];
                    if (d == null || !d.isValid()) continue;
                    d.setGlowing(true);
                    d.setGlowColorOverride(Color.fromRGB(0xffc83a));
                }
            }
            effects.add(winText(plugin, at(w, 0, 0.62f, 0.5f),
                    List.of("<white>" + MiniText.escape(done.player.getName()) + " <gold><b>+" + plugin.slots().money(paid - done.bet)), 0.4f));
            // Coins dropping in the tray: a chime per step of the win, up to a short run.
            int steps = (int) Math.min(8, Math.max(1, paid / Math.max(1, done.bet)));
            for (int k = 0; k < steps; k++) {
                float pitch = 1.2f + 0.1f * k;
                later(plugin, () -> {
                    if (spawned()) w.playSound(at, Sound.BLOCK_CHAIN_PLACE, 0.6f, pitch);
                }, 4L + 2L * k);
            }
            if (jackpot || paid >= 10 * done.bet) bigWin(base(w).add(0, 1.6, 0.3));
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (play == null) {
                    idleLabel(plugin);
                    clearWin();
                }
            }, RESULT_TICKS);
        }
    }
}
