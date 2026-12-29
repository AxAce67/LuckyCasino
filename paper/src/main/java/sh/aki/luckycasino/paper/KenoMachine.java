package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckycasino.core.keno.Keno;

/**
 * A keno lounge, as in a casino: a big keno board of the 80 numbers standing behind a desk, and a ball blower
 * beside it. Players mark numbers by clicking them on the board (their marks show only to them, in green), set the
 * bet, use quick pick or clear on the desk, and press DRAW. The blower tumbles its balls, the 20 drawn come out one
 * by one onto the rack under the board, and their numbers light up; a player's hits turn gold. Sneak and press DRAW
 * for the same game in a menu.
 */
final class KenoMachine extends Table {
    // The board: 10 columns by 8 rows on its front face, players on +z.
    private static final float BOARD_Z = -0.6f, PITCH = 0.3f, CELL = 0.27f, TOP_ROW_Y = 3.75f, NUMBER_SCALE = 0.62f;
    private static final int COLUMNS = 10, ROWS = Keno.NUMBERS / COLUMNS;
    // The rack under the board, the desk and its buttons, the blower.
    private static final float RACK_Y = 1.25f, RACK_STEP = 0.14f;
    private static final float DESK_TOP = 1.0f, DESK_Z = 0.22f;
    private static final Vector3f BLOWER = new Vector3f(1.15f, 1.0f, 0.15f);
    private static final float DOME = 0.62f;
    private static final int BALLS = 16, STEP = 5, LEAD = 12;

    private enum Button { BET, QUICK, CLEAR, DRAW }

    private LuckyCasinoPlugin plugin;
    private TextDisplay header;
    private final BlockDisplay[] lamps = new BlockDisplay[Keno.NUMBERS + 1];
    private final TextDisplay[] numbers = new TextDisplay[Keno.NUMBERS + 1];
    private final Map<Interaction, Integer> cells = new HashMap<>();
    private final Map<Interaction, Button> buttons = new HashMap<>();
    private final List<TextDisplay> balls = new ArrayList<>();
    /** Each player's marks on the board, seen only by them. */
    private final Map<UUID, Map<Integer, BlockDisplay>> marks = new HashMap<>();
    /** The rack and flying balls of the draw on show. */
    private final List<Entity> drawShown = new ArrayList<>();
    private TextDisplay caption;
    private BukkitTask shaking;
    /** Blanks the board a while after a draw. */
    private BukkitTask blanking;
    /** How long a draw's result stays on the board. */
    private static final long SHOW_RESULT = RESULT_TICKS * 2;
    private final List<BukkitTask> steps = new ArrayList<>();
    /** The draw on show, the marks of whoever drew, how much of it is out. */
    private int[] drawn;
    private Set<Integer> drawMarks = Set.of();
    private int out;
    private String who;
    /** Who made the draw on show: their marks that came up turn gold. */
    private UUID drawer;
    /** A draw played here, settled when its last ball is out (or at once if the lounge goes away). */
    private KenoGame.Play playing;

    KenoMachine(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return "keno";
    }

    @Override
    boolean spawned() {
        return header != null && header.isValid();
    }

    private static float cellX(int n) {
        return ((n - 1) % COLUMNS - (COLUMNS - 1) / 2f) * PITCH;
    }

    private static float cellY(int n) {
        return TOP_ROW_Y - (float) ((n - 1) / COLUMNS) * PITCH;
    }

    private static float rackX(int i) {
        return (i - (Keno.DRAWN - 1) / 2f) * RACK_STEP;
    }

    /** Text standing on a face looking to the front. */
    private Transformation face(Vector3f c, float scale) {
        return new Transformation(new Vector3f(c).rotate(turn()), new Quaternionf(turn()), new Vector3f(scale), new Quaternionf());
    }

    /** Text lying on the desk, tilted up towards the player. */
    private Transformation onDesk(Vector3f c, float scale) {
        Quaternionf r = new Quaternionf(turn()).rotateX((float) Math.toRadians(-60));
        return new Transformation(new Vector3f(c).rotate(turn()), r, new Vector3f(scale), new Quaternionf());
    }

    private TextDisplay label(Location at, Transformation t, String text) {
        TextDisplay d = text(plugin, at, 1f);
        d.setBillboard(Display.Billboard.FIXED);
        d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        d.setTransformation(t);
        d.text(MiniText.of(text));
        return d;
    }

    @Override
    protected void build(LuckyCasinoPlugin plugin, World w, Location at) {
        this.plugin = plugin;
        float boardW = COLUMNS * PITCH + 0.2f, boardBottom = cellY(Keno.NUMBERS) - PITCH / 2 - 0.08f, boardTop = TOP_ROW_Y + PITCH / 2 + 0.55f;
        float boardH = boardTop - boardBottom, boardMid = (boardTop + boardBottom) / 2;
        // The board: dark panel in a gold frame on two posts; the rack along its foot.
        block(plugin, at, Material.BLACK_CONCRETE, new Vector3f(0, boardMid, BOARD_Z - 0.08f), new Vector3f(boardW, boardH, 0.12f));
        block(plugin, at, Material.GOLD_BLOCK, new Vector3f(0, boardTop + 0.03f, BOARD_Z - 0.06f), new Vector3f(boardW + 0.12f, 0.06f, 0.16f));
        block(plugin, at, Material.GOLD_BLOCK, new Vector3f(0, boardBottom - 0.03f, BOARD_Z - 0.06f), new Vector3f(boardW + 0.12f, 0.06f, 0.16f));
        for (int s = -1; s <= 1; s += 2) {
            block(plugin, at, Material.GOLD_BLOCK, new Vector3f(s * (boardW / 2 + 0.03f), boardMid, BOARD_Z - 0.06f), new Vector3f(0.06f, boardH + 0.12f, 0.16f));
            block(plugin, at, Material.DARK_OAK_LOG, new Vector3f(s * (boardW / 2 - 0.3f), boardBottom / 2, BOARD_Z - 0.1f), new Vector3f(0.22f, boardBottom, 0.22f));
        }
        block(plugin, at, Material.RED_CONCRETE, new Vector3f(0, TOP_ROW_Y + PITCH / 2 + 0.3f, BOARD_Z - 0.02f), new Vector3f(boardW - 0.1f, 0.42f, 0.02f));
        header = label(at, face(new Vector3f(0, TOP_ROW_Y + PITCH / 2 + 0.16f, BOARD_Z + 0.005f), 1.6f), "<gold><b>" + sign(plugin, "sign.title.keno"));
        label(at, face(new Vector3f(boardW / 2 - 0.55f, TOP_ROW_Y + PITCH / 2 + 0.2f, BOARD_Z + 0.005f), 0.42f), sign(plugin, "sign.keno.drawn"));
        label(at, face(new Vector3f(-boardW / 2 + 0.55f, TOP_ROW_Y + PITCH / 2 + 0.2f, BOARD_Z + 0.005f), 0.42f), sign(plugin, "sign.keno.mark"));
        block(plugin, at, Material.POLISHED_BLACKSTONE, new Vector3f(0, RACK_Y, BOARD_Z + 0.03f), new Vector3f(Keno.DRAWN * RACK_STEP + 0.1f, 0.16f, 0.04f));
        for (int n = 1; n <= Keno.NUMBERS; n++) {
            Vector3f c = new Vector3f(cellX(n), cellY(n), BOARD_Z);
            lamps[n] = block(plugin, at, Material.GRAY_CONCRETE, new Vector3f(c).add(0, 0, -0.01f), new Vector3f(CELL, CELL, 0.02f));
            numbers[n] = label(at, face(new Vector3f(c).add(0, -0.055f, 0.025f), NUMBER_SCALE), "");
            Interaction box = clickable(plugin, at(w, c.x, c.y - CELL / 2, c.z), CELL, CELL);
            cells.put(box, n);
        }
        // The desk, with its buttons and their names.
        block(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(-0.3f, DESK_TOP / 2, DESK_Z), new Vector3f(1.9f, DESK_TOP, 0.5f));
        block(plugin, at, Material.GOLD_BLOCK, new Vector3f(-0.3f, DESK_TOP + 0.015f, DESK_Z), new Vector3f(1.96f, 0.03f, 0.56f));
        String[][] names = {{sign(plugin, "sign.keno.bet"), "<yellow>"}, {sign(plugin, "sign.keno.quick"), "<light_purple>"},
                {sign(plugin, "sign.keno.clear"), "<gray>"}, {sign(plugin, "sign.keno.draw"), "<red>"}};
        Material[] tops = {Material.YELLOW_CONCRETE, Material.MAGENTA_CONCRETE, Material.LIGHT_GRAY_CONCRETE, Material.RED_CONCRETE};
        for (Button b : Button.values()) {
            int i = b.ordinal();
            float bx = -1.0f + 0.45f * i, size = b == Button.DRAW ? 0.26f : 0.2f;
            block(plugin, at, Material.POLISHED_BLACKSTONE, new Vector3f(bx, DESK_TOP + 0.04f, DESK_Z), new Vector3f(size + 0.04f, 0.04f, size + 0.04f));
            block(plugin, at, tops[i], new Vector3f(bx, DESK_TOP + 0.075f, DESK_Z), new Vector3f(size, 0.04f, size));
            label(at, onDesk(new Vector3f(bx, DESK_TOP + 0.04f, DESK_Z + 0.21f), 0.32f), names[i][1] + "<b>" + names[i][0]);
            buttons.put(clickable(plugin, at(w, bx, DESK_TOP, DESK_Z), size + 0.06f, 0.14f), b);
        }
        caption = label(at, face(new Vector3f(-0.3f, DESK_TOP - 0.3f, DESK_Z + 0.255f), 0.34f), "");
        // The blower: a pedestal, a glass dome with the balls, a brass cap.
        block(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(BLOWER.x, BLOWER.y / 2, BLOWER.z), new Vector3f(0.5f, BLOWER.y, 0.5f));
        block(plugin, at, Material.GOLD_BLOCK, new Vector3f(BLOWER.x, BLOWER.y + 0.03f, BLOWER.z), new Vector3f(0.66f, 0.06f, 0.66f));
        block(plugin, at, Material.GLASS, new Vector3f(BLOWER.x, BLOWER.y + 0.06f + DOME / 2, BLOWER.z), new Vector3f(DOME, DOME, DOME));
        block(plugin, at, Material.GOLD_BLOCK, new Vector3f(BLOWER.x, BLOWER.y + 0.08f + DOME, BLOWER.z), new Vector3f(0.18f, 0.06f, 0.18f));
        for (int i = 0; i < BALLS; i++) {
            balls.add(ball(w, restingBall(i), 1 + (i * 37) % Keno.NUMBERS, false, BALL));
        }
        drawn = null;
        render();
    }

    /** The board goes back to blank: the result has been on show long enough, or a player cleared their card. */
    private void blank() {
        if (blanking != null) blanking.cancel();
        blanking = null;
        if (playing != null || !spawned()) return;
        // A draw from a menu may still be running here, for show only: its balls must not go on without it.
        boolean running = shaking != null;
        stop();
        if (running) rest();
        drawn = null;
        out = 0;
        drawMarks = Set.of();
        drawer = null;
        who = null;
        for (Entity e : drawShown) e.remove();
        drawShown.clear();
        render();
    }

    /** Ball sizes: in the blower, and on the rack where the number has to be read. */
    private static final float BALL = 0.3f, RACK_BALL = 0.32f;

    /**
     * A keno ball: a numbered white (gold for a hit) ball, always facing the viewer. Text with a background is the
     * one display that shows a number on a ball without a resource pack. A display that faces the viewer turns its
     * offset with it, so a ball stands at its own place and moves by teleporting, with no offset of its own.
     */
    private TextDisplay ball(World w, Vector3f c, int n, boolean hit, float scale) {
        TextDisplay d = text(plugin, ballSpot(w, c, scale), scale);
        d.setBackgroundColor(hit ? Color.fromARGB(255, 255, 200, 40) : Color.fromARGB(255, 245, 245, 240));
        d.setShadowed(false);
        d.text(MiniText.of("<black><b>" + (n < 10 ? " " + n + " " : String.valueOf(n))));
        return d;
    }

    /** Text is drawn upwards from its place: lower it by half its height so the ball is centred on {@code c}. */
    private Location ballSpot(World w, Vector3f c, float scale) {
        return at(w, c.x, c.y - 0.125f * scale, c.z);
    }

    private void roll(TextDisplay ball, Vector3f c, float scale, int ticks) {
        if (!ball.isValid()) return;
        ball.setTeleportDuration(ticks);
        ball.teleport(ballSpot(ball.getWorld(), c, scale));
    }

    /** Where ball {@code i} lies when the blower is still: a heap on the floor of the dome. */
    private Vector3f restingBall(int i) {
        float a = i * 2.4f, r = 0.06f + 0.035f * (i % 5);
        return new Vector3f(BLOWER.x + r * (float) Math.cos(a), BLOWER.y + 0.14f + 0.06f * (i / 6), BLOWER.z + r * (float) Math.sin(a));
    }

    // --- Showing ---

    private void render() {
        if (!spawned()) return;
        Set<Integer> lit = new java.util.HashSet<>();
        for (int i = 0; i < out && drawn != null; i++) lit.add(drawn[i]);
        int hits = 0;
        for (int n = 1; n <= Keno.NUMBERS; n++) {
            boolean on = lit.contains(n);
            if (on && drawMarks.contains(n)) hits++;
            if (lamps[n] != null && lamps[n].isValid()) lamps[n].setBlock((on ? Material.WHITE_CONCRETE : Material.GRAY_CONCRETE).createBlockData());
            if (numbers[n] != null && numbers[n].isValid()) numbers[n].text(MiniText.of((on ? "<black><b>" : "<white>") + n));
        }
        for (Map.Entry<UUID, Map<Integer, BlockDisplay>> e : marks.entrySet()) {
            boolean theirs = e.getKey().equals(drawer);
            for (Map.Entry<Integer, BlockDisplay> m : e.getValue().entrySet()) {
                boolean hit = theirs && lit.contains(m.getKey()) && drawMarks.contains(m.getKey());
                if (m.getValue().isValid()) m.getValue().setBlock((hit ? Material.GOLD_BLOCK : Material.LIME_CONCRETE).createBlockData());
            }
        }
        String line;
        if (drawn == null) line = sign(plugin, "sign.keno.idle") + "  " + sign(plugin, "sign.chips");
        else if (drawMarks.isEmpty()) line = sign(plugin, "sign.keno.last") + (who == null ? "" : ": <white>" + MiniText.escape(who));
        else line = "<white>" + MiniText.escape(who) + "  " + sign(plugin, "sign.keno.hits", "hits", hits, "marks", drawMarks.size(), "out", out, "of", Keno.DRAWN);
        caption.text(MiniText.of(line));
    }

    /** A player's mark on the board: a green plate behind the number, shown only to them. */
    private void drawMarks(Player p) {
        Map<Integer, BlockDisplay> mine = marks.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>());
        TreeSet<Integer> picks = plugin.keno().picks(p);
        for (var it = mine.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (!picks.contains(e.getKey())) {
                e.getValue().remove();
                it.remove();
            }
        }
        Location at = base(header.getWorld());
        for (int n : picks) {
            if (mine.containsKey(n)) continue;
            BlockDisplay plate = block(plugin, at, Material.LIME_CONCRETE, new Vector3f(cellX(n), cellY(n), BOARD_Z + 0.008f), new Vector3f(CELL, CELL, 0.012f));
            plate.setVisibleByDefault(false);
            p.showEntity(plugin, plate);
            mine.put(n, plate);
        }
        render();
    }

    @Override
    protected java.util.List<ChipMenu.Extra> extras(LuckyCasinoPlugin plugin, Player p) {
        return java.util.List.of(ChipMenu.extra(org.bukkit.Material.BOOK, plugin.lang().get(p, "chips.keno-menu"), () -> new KenoMenu(plugin, p, this).open()));
    }

    @Override
    protected void chipChanged(LuckyCasinoPlugin plugin, Player p) {
        status(p);
    }

    private void status(Player p) {
        KenoGame keno = plugin.keno();
        p.sendActionBar(plugin.lang().get(p, "keno.status", Lang.tag("picks", keno.picks(p).size()),
                Lang.tag("bet", plugin.money().format(keno.bet(p))), Lang.tag("amount", plugin.money().format(plugin.money().balance(p)))));
    }

    // --- Clicks ---

    @Override
    void use(LuckyCasinoPlugin plugin, Player p, Entity part) {
        click(p, part, true);
    }

    @Override
    void hit(LuckyCasinoPlugin plugin, Player p, Entity part) {
        click(p, part, false);
    }

    private void click(Player p, Entity part, boolean right) {
        if (!p.hasPermission("luckycasino.play")) {
            plugin.lang().send(p, "no-permission");
            return;
        }
        if (plugin.money() == null) {
            plugin.lang().send(p, "no-economy");
            return;
        }
        KenoGame keno = plugin.keno();
        Integer n = cells.get(part);
        if (n != null) {
            if (playing != null && playing.player.equals(p)) return;
            // Marking the next card ends the last draw's show.
            if (playing == null && drawn != null) blank();
            if (!keno.toggle(p, n)) {
                plugin.lang().send(p, "keno.full", Lang.tag("max", Keno.MAX_PICKS));
                return;
            }
            p.playSound(p, Sound.UI_BUTTON_CLICK, 0.5f, keno.picks(p).contains(n) ? 1.5f : 1.0f);
            drawMarks(p);
            status(p);
            return;
        }
        Button b = buttons.get(part);
        if (b == null) return;
        p.playSound(p, Sound.BLOCK_STONE_BUTTON_CLICK_ON, 0.6f, 1.2f);
        switch (b) {
            case BET -> keno.changeBet(p, right ? 1 : -1);
            case QUICK -> {
                if (playing == null && drawn != null) blank();
                // Right-click: a new pick of the same count; left-click: one number more (10 goes back to 1).
                int count = right ? keno.quickCount(p) : keno.nextQuickCount(p);
                keno.quickPick(p, count);
                drawMarks(p);
                status(p);
            }
            case CLEAR -> {
                keno.picks(p).clear();
                blank();
                drawMarks(p);
            }
            case DRAW -> {
                if (playing != null) {
                    plugin.lang().send(p, "keno.busy");
                    return;
                }
                KenoGame.Play play = keno.start(p);
                if (play == null) return;
                playing = play;
                animate(play, true);
                return;
            }
        }
        status(p);
    }

    /** A draw from the menu opened here: the board plays it too (the menu pays). */
    void show(KenoGame.Play play, int step) {
        if (!spawned() || playing != null) return;
        animate(play, false);
    }

    // --- The draw ---

    private void animate(KenoGame.Play play, boolean settle) {
        stop();
        World w = header.getWorld();
        Location at = base(w);
        for (Entity e : drawShown) e.remove();
        drawShown.clear();
        drawn = play.drawn;
        drawMarks = new TreeSet<>(play.marks);
        out = 0;
        who = play.player.getName();
        drawer = play.player.getUniqueId();
        render();
        w.playSound(at(w, BLOWER.x, BLOWER.y + 0.4f, BLOWER.z), Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.6f);
        shaking = Tasks.timer(plugin, this::shake, 0, 2);
        for (int i = 0; i < Keno.DRAWN; i++) {
            int k = i;
            steps.add(Tasks.later(plugin, () -> {
                if (!spawned()) return;
                // A ball leaves the dome by the cap and flies to its place on the rack.
                Vector3f from = new Vector3f(BLOWER.x, BLOWER.y + 0.12f + DOME, BLOWER.z), to = new Vector3f(rackX(k), RACK_Y, BOARD_Z + 0.08f);
                TextDisplay ball = ball(w, from, drawn[k], drawMarks.contains(drawn[k]), RACK_BALL);
                drawShown.add(ball);
                w.playSound(at(w, from.x, from.y, from.z), Sound.ENTITY_CHICKEN_EGG, 0.5f, 1.4f);
                Tasks.later(plugin, () -> {
                    roll(ball, to, RACK_BALL, STEP);
                }, 1);
            }, LEAD + (long) STEP * i));
            steps.add(Tasks.later(plugin, () -> {
                if (!spawned()) return;
                out = k + 1;
                boolean hit = drawMarks.contains(drawn[k]);
                w.playSound(at(w, cellX(drawn[k]), cellY(drawn[k]), BOARD_Z), hit ? Sound.BLOCK_NOTE_BLOCK_BELL : Sound.BLOCK_NOTE_BLOCK_HAT,
                        hit ? 0.8f : 0.4f, hit ? 1.6f : 1.3f);
                render();
                if (k == Keno.DRAWN - 1) finishDraw(settle);
            }, LEAD + (long) STEP * i + STEP + 1));
        }
    }

    /** The blower stirs its balls while drawing. */
    private void shake() {
        if (!spawned()) {
            stop();
            return;
        }
        ThreadLocalRandom r = ThreadLocalRandom.current();
        float h = DOME / 2 - 0.08f;
        for (TextDisplay ball : balls) {
            if (!ball.isValid()) continue;
            Vector3f c = new Vector3f(BLOWER.x + (r.nextFloat() * 2 - 1) * h, BLOWER.y + 0.14f + r.nextFloat() * (DOME - 0.2f), BLOWER.z + (r.nextFloat() * 2 - 1) * h);
            roll(ball, c, BALL, 2);
        }
    }

    /** The balls settle at the bottom of the blower. */
    private void rest() {
        for (int i = 0; i < balls.size(); i++) {
            TextDisplay ball = balls.get(i);
            if (!ball.isValid()) continue;
            roll(ball, restingBall(i), BALL, 6);
        }
    }

    private void finishDraw(boolean settle) {
        if (shaking != null) shaking.cancel();
        shaking = null;
        steps.clear();
        rest();
        KenoGame.Play play = playing;
        playing = null;
        out = drawn.length;
        render();
        blanking = Tasks.later(plugin, this::blank, SHOW_RESULT);
        if (settle && play != null) {
            play.settle();
            if (play.deposited && spawned()) result(play);
        }
    }

    /** The count of hits beside the rack, and on a win the take rising over it; gone when the board blanks. */
    private void result(KenoGame.Play play) {
        World w = header.getWorld();
        int hits = play.hits();
        long paid = Keno.payout(play.bet, play.marks.size(), hits);
        String colour = paid > 0 ? "<gold><b>" : "<gray>";
        drawShown.add(popText(plugin, at(w, -1.15f, RACK_Y, 0.15f), colour + sign(plugin, "sign.keno.hit", "hits", hits, "marks", play.marks.size()), 0.45f));
        if (paid <= play.bet) return;
        // What the player is up: the bet came back too.
        drawShown.add(winText(plugin, at(w, -1.15f, RACK_Y + 0.25f, 0.15f),
                List.of("<white>" + MiniText.escape(play.player.getName()) + " <gold><b>+" + plugin.money().format(paid - play.bet)), 0.45f));
        w.playSound(at(w, 0, RACK_Y, 0), Sound.BLOCK_CHAIN_PLACE, 0.8f, 1.5f);
        if (paid >= 10 * play.bet) bigWin(at(w, 0, RACK_Y + 0.8f, 0.2f));
    }

    private void stop() {
        if (blanking != null) blanking.cancel();
        blanking = null;
        if (shaking != null) shaking.cancel();
        shaking = null;
        for (BukkitTask t : steps) t.cancel();
        steps.clear();
    }

    @Override
    void finish(LuckyCasinoPlugin plugin) {
        stop();
        // Leaving mid-draw (plugin stopping, lounge removed): pay at once.
        if (playing != null) {
            KenoGame.Play play = playing;
            playing = null;
            play.settle();
        }
    }

    @Override
    protected List<Solid> solids() {
        // The board's posts and the desk and blower, one block high; the board and buttons stay above, clickable.
        return List.of(new Solid(-1.4f, -1.0f, 1.4f, -0.6f, 0, 1), new Solid(-1.4f, 0, 1.4f, 0.3f, 0, 1));
    }

    @Override
    protected void cleared() {
        java.util.Arrays.fill(lamps, null);
        java.util.Arrays.fill(numbers, null);
        cells.clear();
        buttons.clear();
        balls.clear();
        marks.clear();
        drawShown.clear();
        header = null;
        caption = null;
    }
}
