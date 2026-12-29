package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckycasino.core.roulette.Bet;
import sh.aki.luckycasino.core.roulette.Wheel;

/**
 * A roulette table: the wheel on the left, the layout on the right. Right-click a place on the layout
 * to put a chip down, left-click to take yours off; right-click the wheel for the layout as a menu,
 * left-click it to change the chip. Betting closes a while after the first chip, then the wheel spins.
 */
final class RouletteTable extends Table {
    private static final float TOP = 0.955f;
    private static final Vector3f WHEEL = new Vector3f(-1.3f, TOP, 0f);
    // The wheel model is 16 pixels across, shown this many blocks across. Radii and heights below are in its pixels
    // (see tools/draw-roulette.py).
    private static final float WHEEL_SIZE = 1.25f, PX = WHEEL_SIZE / 16;
    private static final float TRACK_R = 6.95f * PX, TRACK_Y = 2.02f * PX, CUP_R = 4.35f * PX, CUP_Y = 1.17f * PX;
    private static final float BALL_SCALE = 0.21f;
    /** The table: x from TABLE_X0 to TABLE_X1, z from -TABLE_Z to TABLE_Z, a padded rail round it. */
    private static final float TABLE_X0 = -2.0f, TABLE_X1 = 1.95f, TABLE_Z = 0.72f, RAIL = 0.14f;
    // Without the pack: a smaller wheel of coloured number tiles.
    private static final float POCKET_R = 0.40f, RIM_R = 0.46f;
    private static final float CELL = 0.16f, X0 = -0.28f;
    private static final float[] ROW_Z = {-0.08f, -0.24f, -0.40f}; // numbers 1, 2, 3 mod 3, near to far
    private static final float DOZEN_Z = 0.08f, EVEN_Z = 0.24f;
    private static final int SPIN_TICKS = 150, DROP_TICK = 110;

    private enum Phase { IDLE, BETTING, SPINNING, RESULT }

    private LuckyCasinoPlugin plugin;
    private Roulette.Game game;
    private final Runnable onChange = this::drawChips;
    private Phase phase = Phase.IDLE;
    private int countdown;
    private final java.util.Set<UUID> ready = new java.util.HashSet<>();
    private BukkitTask timer;

    // Entities
    private final Map<Entity, Bet> cells = new HashMap<>();
    private Interaction wheelHit;
    private final TextDisplay[] pockets = new TextDisplay[37];
    private BlockDisplay ball;
    private ItemDisplay head, packBall;
    private final ItemDisplay[] frets = new ItemDisplay[37];
    private TextDisplay label;
    private Dealer dealer;
    private final List<Entity> chips = new ArrayList<>();
    private final List<Entity> dolly = new ArrayList<>();

    // Wheel
    private float wheelAngle;
    private int result = -1;

    RouletteTable(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return "roulette";
    }

    @Override
    boolean spawned() {
        return label != null && label.isValid();
    }

    private Roulette.Game theGame(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
        if (game == null) {
            game = plugin.roulette().game();
            game.onBets(onChange);
        }
        return game;
    }

    // --- Layout ---

    /** Centre of a straight-up number on the layout. */
    private static Vector3f numberSpot(int n) {
        if (n == 0) return new Vector3f(X0 - CELL, TOP, ROW_Z[1]);
        int col = (n - 1) / 3;
        return new Vector3f(X0 + col * CELL, TOP, ROW_Z[(n - 1) % 3]);
    }

    /** Where chips on a bet go. */
    private static Vector3f betSpot(Bet b) {
        return switch (b.type()) {
            case STRAIGHT -> numberSpot(b.number());
            case DOZEN_1 -> new Vector3f(X0 + 1.5f * CELL, TOP, DOZEN_Z);
            case DOZEN_2 -> new Vector3f(X0 + 5.5f * CELL, TOP, DOZEN_Z);
            case DOZEN_3 -> new Vector3f(X0 + 9.5f * CELL, TOP, DOZEN_Z);
            case COLUMN_1 -> new Vector3f(X0 + 12 * CELL, TOP, ROW_Z[0]);
            case COLUMN_2 -> new Vector3f(X0 + 12 * CELL, TOP, ROW_Z[1]);
            case COLUMN_3 -> new Vector3f(X0 + 12 * CELL, TOP, ROW_Z[2]);
            default -> new Vector3f(X0 + (0.5f + 2 * evenIndex(b.type())) * CELL, TOP, EVEN_Z);
        };
    }

    private static int evenIndex(Bet.Type t) {
        return switch (t) {
            case LOW -> 0;
            case EVEN -> 1;
            case RED -> 2;
            case BLACK -> 3;
            case ODD -> 4;
            default -> 5;
        };
    }

    private static List<Bet> allBets() {
        List<Bet> out = new ArrayList<>();
        for (int n = 0; n <= 36; n++) out.add(Bet.straight(n));
        for (Bet.Type t : Bet.Type.values()) if (t != Bet.Type.STRAIGHT) out.add(Bet.of(t));
        return out;
    }

    @Override
    protected void build(LuckyCasinoPlugin plugin, World w, Location at) {
        theGame(plugin);
        // The table: a model for players with the pack (built at half size), blocks for the rest.
        model(plugin, at, Settings.ROULETTE_TABLE, new Vector3f(0, 0, 0), 2f, 0);
        Material wood = Material.DARK_OAK_PLANKS, rail = Material.BROWN_TERRACOTTA;
        float cx = (TABLE_X0 + TABLE_X1) / 2, width = TABLE_X1 - TABLE_X0;
        plainBlock(plugin, at, wood, new Vector3f(cx, 0.45f, 0), new Vector3f(width - 0.24f, 0.9f, 2 * TABLE_Z - 0.24f));
        plainBlock(plugin, at, Material.GREEN_WOOL, new Vector3f(cx, TOP - 0.05f, 0), new Vector3f(width, 0.1f, 2 * TABLE_Z));
        plainBlock(plugin, at, rail, new Vector3f(cx, TOP, TABLE_Z - RAIL / 2), new Vector3f(width, 0.11f, RAIL));
        plainBlock(plugin, at, rail, new Vector3f(cx, TOP, -TABLE_Z + RAIL / 2), new Vector3f(width, 0.11f, RAIL));
        plainBlock(plugin, at, rail, new Vector3f(TABLE_X0 + RAIL / 2, TOP, 0), new Vector3f(RAIL, 0.11f, 2 * TABLE_Z));
        plainBlock(plugin, at, rail, new Vector3f(TABLE_X1 - RAIL / 2, TOP, 0), new Vector3f(RAIL, 0.11f, 2 * TABLE_Z));

        // Layout: white lines under coloured cells, a flat label on each.
        plainBlock(plugin, at, Material.WHITE_CONCRETE, new Vector3f(X0 + 5.5f * CELL - 0.5f * CELL, TOP + 0.001f, -0.08f),
                new Vector3f(15 * CELL - 0.12f, 0.002f, 0.85f));
        for (Bet b : allBets()) layoutCell(plugin, at, b);

        // Wheel: an eight-sided bowl, the pockets, a spindle and the ball.
        Vector3f bowl = new Vector3f(1.05f, 0.03f, 1.05f);
        plainOctagon(plugin, at, Material.STRIPPED_DARK_OAK_WOOD, new Vector3f(WHEEL.x, TOP + 0.015f, WHEEL.z), bowl);
        plainOctagon(plugin, at, Material.GREEN_CONCRETE, new Vector3f(WHEEL.x, TOP + 0.032f, WHEEL.z), new Vector3f(0.62f, 0.004f, 0.62f));
        model(plugin, at, Settings.ROULETTE_BOWL, new Vector3f(WHEEL.x, TOP, WHEEL.z), WHEEL_SIZE, 0);
        head = model(plugin, at, Settings.ROULETTE_HEAD, new Vector3f(WHEEL.x, TOP, WHEEL.z), WHEEL_SIZE, 0);
        head.setTransformation(headTransform(wheelAngle));
        for (int i = 0; i < 37; i++) {
            frets[i] = model(plugin, at, Settings.ROULETTE_FRET, new Vector3f(WHEEL.x, TOP, WHEEL.z), WHEEL_SIZE, 0);
            frets[i].setTransformation(headTransform(wheelAngle + fretAngle(i)));
        }
        plainBlock(plugin, at, Material.GOLD_BLOCK, new Vector3f(WHEEL.x, TOP + 0.07f, WHEEL.z), new Vector3f(0.12f, 0.08f, 0.12f));
        plainBlock(plugin, at, Material.GOLD_BLOCK, new Vector3f(WHEEL.x, TOP + 0.13f, WHEEL.z), new Vector3f(0.04f, 0.06f, 0.04f));
        for (int i = 0; i < 37; i++) {
            int n = Wheel.ORDER.get(i);
            TextDisplay t = text(plugin, at, 1f);
            t.setBillboard(Display.Billboard.FIXED);
            t.setBackgroundColor(n == 0 ? Color.fromARGB(255, 20, 130, 50) : Wheel.red(n) ? Color.fromARGB(255, 190, 24, 32) : Color.fromARGB(255, 22, 22, 26));
            t.text(Component.text(Integer.toString(n)));
            t.setTransformation(pocketTransform(i, wheelAngle));
            plugin.looks().plainOnly(t);
            pockets[i] = t;
        }
        ball = plainBlock(plugin, at, Material.WHITE_CONCRETE, new Vector3f(), new Vector3f(0.045f));
        packBall = model(plugin, at, Settings.ROULETTE_BALL, new Vector3f(), BALL_SCALE, 0);
        moveBall(wheelAngle, 0, 0, 0);
        wheelHit = clickable(plugin, at(w, WHEEL.x, TOP - 0.05f, WHEEL.z), WHEEL_SIZE, 0.3f);

        dealer = new Dealer(plugin, this, at, new Vector3f(-0.4f, 0, -1.15f));
        label = text(plugin, at(w, WHEEL.x, TOP + 1.0f, -TABLE_Z - 0.1f), 0.4f);
        drawChips();
        labels();
    }

    private void plainOctagon(LuckyCasinoPlugin plugin, Location at, Material m, Vector3f c, Vector3f size) {
        for (float a : new float[] {0, (float) Math.PI / 4}) {
            Quaternionf turn = turn();
            Quaternionf rot = new Quaternionf(turn).rotateY(a);
            Vector3f corner = new Vector3f(-size.x / 2, -size.y / 2, -size.z / 2).rotate(new Quaternionf().rotationY(a)).add(c);
            Transformation t = new Transformation(corner.rotate(new Quaternionf(turn)), rot, new Vector3f(size), new Quaternionf());
            org.bukkit.block.data.BlockData data = m.createBlockData();
            BlockDisplay d = at.getWorld().spawn(at, BlockDisplay.class, b -> {
                prepare(plugin, b);
                b.setBlock(data);
                b.setTransformation(t);
            });
            parts.add(d);
            plugin.looks().plainOnly(d);
        }
    }

    private void layoutCell(LuckyCasinoPlugin plugin, Location at, Bet b) {
        Vector3f c = betSpot(b);
        float w, d;
        Material m;
        String text;
        switch (b.type()) {
            case STRAIGHT -> {
                int n = b.number();
                w = CELL;
                d = n == 0 ? 3 * CELL : CELL;
                m = n == 0 ? Material.LIME_CONCRETE : Wheel.red(n) ? Material.RED_CONCRETE : Material.BLACK_CONCRETE;
                text = Integer.toString(n);
            }
            case DOZEN_1, DOZEN_2, DOZEN_3 -> {
                w = 4 * CELL;
                d = CELL;
                m = Material.GREEN_CONCRETE;
                text = switch (b.type()) {
                    case DOZEN_1 -> "1st 12";
                    case DOZEN_2 -> "2nd 12";
                    default -> "3rd 12";
                };
            }
            case COLUMN_1, COLUMN_2, COLUMN_3 -> {
                w = CELL;
                d = CELL;
                m = Material.GREEN_CONCRETE;
                text = "2:1";
            }
            default -> {
                w = 2 * CELL;
                d = CELL;
                m = b.type() == Bet.Type.RED ? Material.RED_CONCRETE : b.type() == Bet.Type.BLACK ? Material.BLACK_CONCRETE : Material.GREEN_CONCRETE;
                text = switch (b.type()) {
                    case LOW -> "1-18";
                    case EVEN -> "EVEN";
                    case ODD -> "ODD";
                    case HIGH -> "19-36";
                    default -> "";
                };
            }
        }
        plainBlock(plugin, at, m, new Vector3f(c.x, TOP + 0.003f, c.z), new Vector3f(w - 0.012f, 0.002f, d - 0.012f));
        if (!text.isEmpty()) {
            float scale = text.length() <= 2 ? 0.4f : 0.3f;
            TextDisplay t = text(plugin, at, 1f);
            t.setBillboard(Display.Billboard.FIXED);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.text(Component.text(text));
            // Text grows up from its origin; laid flat that is away from the players, so start half its height nearer.
            Vector3f pos = new Vector3f(c.x, TOP + 0.006f, c.z + 0.125f * scale).rotate(turn());
            t.setTransformation(new Transformation(pos, new Quaternionf(turn()).rotateX((float) -Math.PI / 2), new Vector3f(scale), new Quaternionf()));
            plugin.looks().plainOnly(t);
        }
        // Clickable spots: one per cell width, so wide bets can be clicked anywhere along them.
        int spots = Math.round(w / CELL);
        int deep = Math.round(d / CELL);
        for (int i = 0; i < spots; i++) {
            for (int j = 0; j < deep; j++) {
                float sx = c.x - w / 2 + CELL * (i + 0.5f), sz = c.z - d / 2 + CELL * (j + 0.5f);
                cells.put(clickable(plugin, at(at.getWorld(), sx, TOP - 0.02f, sz), CELL - 0.01f, 0.075f), b); // above the barrier
            }
        }
    }

    // --- Wheel geometry ---

    /** Where pocket {@code i} (along the wheel from zero) is on the wheel, in degrees; clockwise seen from above. */
    private static float pocketAngle(int i) {
        return (float) (-i * 360.0 / 37);
    }

    /** The wall after pocket {@code i}, between it and the next. */
    private static float fretAngle(int i) {
        return pocketAngle(i) - 180f / 37;
    }

    private Transformation headTransform(float wheel) {
        Vector3f c = new Vector3f(WHEEL.x, TOP + 0.5f * WHEEL_SIZE, WHEEL.z).rotate(turn());
        Quaternionf rot = new Quaternionf(turn()).rotateY((float) Math.toRadians(wheel));
        return new Transformation(c, rot, new Vector3f(WHEEL_SIZE), new Quaternionf());
    }

    private Transformation pocketTransform(int i, float wheel) {
        float a = (float) Math.toRadians(wheel + pocketAngle(i));
        Quaternionf spin = new Quaternionf().rotationY(a);
        float scale = 0.2f;
        Vector3f pos = new Vector3f(0, 0.036f, POCKET_R).rotate(spin).add(WHEEL.x, WHEEL.y, WHEEL.z).rotate(turn());
        // Lie flat, the number's top towards the rim.
        Quaternionf rot = new Quaternionf(turn()).mul(spin).rotateY((float) Math.PI).rotateX((float) -Math.PI / 2);
        return new Transformation(pos, rot, new Vector3f(scale), new Quaternionf());
    }

    private Transformation ballTransform(float angle, float r, float y) {
        float s = 0.045f;
        Vector3f p = new Vector3f(0, 0, r).rotate(new Quaternionf().rotationY((float) Math.toRadians(angle)))
                .add(WHEEL.x, y, WHEEL.z).sub(s / 2, 0, s / 2).rotate(turn());
        return new Transformation(p, turn(), new Vector3f(s), new Quaternionf());
    }

    /** The ball from the pack: centred on its point (item displays draw round their middle). */
    private Transformation packBallTransform(float angle, float r, float y) {
        double a = Math.toRadians(angle);
        Vector3f p = new Vector3f((float) (r * Math.sin(a)), y, (float) (r * Math.cos(a))).add(WHEEL.x, 0, WHEEL.z).rotate(turn());
        return new Transformation(p, turn(), new Vector3f(BALL_SCALE), new Quaternionf());
    }

    private void moveWheel(int ticks) {
        if (head != null && head.isValid()) {
            head.setInterpolationDelay(0);
            head.setInterpolationDuration(ticks);
            head.setTransformation(headTransform(wheelAngle));
        }
        for (int i = 0; i < 37; i++) {
            ItemDisplay f = frets[i];
            if (f == null || !f.isValid()) continue;
            f.setInterpolationDelay(0);
            f.setInterpolationDuration(ticks);
            f.setTransformation(headTransform(wheelAngle + fretAngle(i)));
        }
        for (int i = 0; i < 37; i++) {
            TextDisplay t = pockets[i];
            if (t == null || !t.isValid()) continue;
            t.setInterpolationDelay(0);
            t.setInterpolationDuration(ticks);
            t.setTransformation(pocketTransform(i, wheelAngle));
        }
    }

    /**
     * Puts both balls (with and without the pack) at {@code angle} on the wheel; {@code drop} is 0 on the track, 1 in a
     * pocket, and {@code hop} lifts it a little as it bounces.
     */
    private void moveBall(float angle, float drop, float hop, int ticks) {
        if (ball != null && ball.isValid()) {
            ball.setInterpolationDelay(0);
            ball.setInterpolationDuration(ticks);
            ball.setTransformation(ballTransform(angle, RIM_R + (POCKET_R - RIM_R) * drop, TOP + 0.05f - 0.01f * drop + 0.03f * hop));
        }
        if (packBall != null && packBall.isValid()) {
            packBall.setInterpolationDelay(0);
            packBall.setInterpolationDuration(ticks);
            packBall.setTransformation(packBallTransform(angle, TRACK_R + (CUP_R - TRACK_R) * drop,
                    TOP + TRACK_Y + (CUP_Y - TRACK_Y) * drop + 0.04f * hop));
        }
    }

    // --- Clicks ---

    @Override
    void use(LuckyCasinoPlugin plugin, Player p, Entity part) {
        theGame(plugin);
        // The wheel: with a bet down, right-click says you're ready (it spins when everyone betting is);
        // otherwise it opens the board (also a button in the chip menu).
        if (part == wheelHit && phase == Phase.BETTING && !game.of(p.getUniqueId()).isEmpty()) {
            spinNow(p);
            return;
        }
        if (part == wheelHit) {
            new RouletteBoard(plugin, p, game, () -> status(p), () -> spinNow(p)).open();
            return;
        }
        Bet b = cells.get(part);
        if (b == null) return;
        if (phase == Phase.RESULT) {
            // Betting on the next spin ends the last one's show.
            cancelTimer();
            clearResult();
        }
        if (game.place(p, b) && phase == Phase.IDLE) startBetting();
    }

    @Override
    protected java.util.List<ChipMenu.Extra> extras(LuckyCasinoPlugin plugin, Player p) {
        theGame(plugin);
        return java.util.List.of(ChipMenu.extra(org.bukkit.Material.MAP, plugin.lang().get(p, "chips.board"),
                () -> new RouletteBoard(plugin, p, game, () -> status(p), () -> spinNow(p)).open()));
    }

    @Override
    void hit(LuckyCasinoPlugin plugin, Player p, Entity part) {
        theGame(plugin);
        if (part == wheelHit) {
            Roulette r = plugin.roulette();
            r.changeChip(p, 1);
            p.sendActionBar(plugin.lang().get(p, "roulette.chip-status", Lang.tag("bet", r.money(r.chip(p))),
                    Lang.tag("amount", r.money(plugin.money().balance(p)))));
            p.playSound(p, Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
            return;
        }
        Bet b = cells.get(part);
        if (b != null) game.remove(p, b);
    }

    /** Called by the board too, so bets from the menu start the countdown. */
    private void drawChips() {
        // Whoever took all their bets back is asked again when they next bet.
        if (game != null) ready.retainAll(game.all().keySet());
        if (game != null && phase == Phase.IDLE && !game.empty() && plugin != null) startBetting();
        for (Entity e : chips) e.remove();
        chips.clear();
        parts.removeIf(e -> !e.isValid());
        if (!spawned() || game == null) return;
        Location at = base(label.getWorld());
        // Each player's chips on a bet: a short stack in the colour of the biggest chip it can be paid in,
        // a little apart from the next player's.
        List<Long> values = plugin.roulette().settings().chips();
        Map<Bet, Integer> players = new HashMap<>();
        for (Map.Entry<UUID, Map<Bet, Long>> e : game.all().entrySet()) {
            for (Map.Entry<Bet, Long> b : e.getValue().entrySet()) {
                int k = players.merge(b.getKey(), 1, Integer::sum) - 1;
                Vector3f c = betSpot(b.getKey());
                chips.addAll(chipPile(plugin, at, values, new Vector3f(c.x + 0.035f * k, TOP + 0.006f, c.z - 0.03f * k), b.getValue(), 0.11f));
            }
        }
    }

    // --- Spin ---

    /** Ready to spin: like the blackjack table, the wheel goes once everyone with a bet down is ready. */
    void spinNow(Player p) {
        if (phase != Phase.BETTING) return;
        Map<Bet, Long> mine = game.all().get(p.getUniqueId());
        if (mine == null || mine.isEmpty()) {
            plugin.lang().send(p, "roulette.spin-needs-bet");
            return;
        }
        ready.add(p.getUniqueId());
        p.playSound(p, Sound.UI_BUTTON_CLICK, 0.6f, 1.4f);
        if (ready.containsAll(game.all().keySet())) spin();
        else {
            plugin.lang().send(p, "roulette.ready");
            labels();
        }
    }

    private int readyCount() {
        int n = 0;
        for (UUID id : game.all().keySet()) if (ready.contains(id)) n++;
        return n;
    }

    private void startBetting() {
        phase = Phase.BETTING;
        countdown = plugin.roulette().settings().bettingSeconds();
        cancelTimer();
        timer = Tasks.timer(plugin, () -> {
            if (game.empty()) {
                cancelTimer();
                phase = Phase.IDLE;
                labels();
                return;
            }
            for (UUID id : List.copyOf(game.all().keySet())) {
                Player p = Bukkit.getPlayer(id);
                if (p == null) continue;
                Location at = base(p.getWorld());
                if (!p.getWorld().getName().equals(world) || p.getLocation().distanceSquared(at) > BlackjackTable.AWAY * BlackjackTable.AWAY) {
                    game.clear(p);
                    plugin.lang().send(p, "roulette.left");
                }
            }
            if (game.empty()) return;
            if (--countdown <= 0) {
                if (spawned()) closeBell(label.getWorld());
                if (dealer != null) dealer.wave();
                spin();
            } else {
                if (spawned()) tickAloud(label.getWorld(), countdown);
                labels();
                game.touch();
            }
        }, 20, 20);
        labels();
    }

    private void spin() {
        cancelTimer();
        ready.clear();
        clearDolly();
        result = plugin.roulette().spin();
        phase = Phase.SPINNING;
        game.open(false);
        if (!spawned()) {
            finishSpin(); // bet from a menu left open while the table was out of sight: nothing to show
            return;
        }
        labels();
        World w = label.getWorld();
        w.playSound(at(w, WHEEL.x, TOP, WHEEL.z), Sound.BLOCK_GRINDSTONE_USE, 0.6f, 1.6f);
        float target = pocketAngle(Wheel.pocket(result));
        int[] t = {0};
        wheelAngle %= 360;
        timer = Tasks.timer(plugin, () -> {
            if (!spawned()) {
                finishSpin();
                return;
            }
            int now = ++t[0];
            float speed = 8f - 5f * now / SPIN_TICKS;
            wheelAngle += speed;
            if (now % 2 == 0) moveWheel(2);
            // The ball runs the other way round the track, slows, drops down the slope and bounces into its pocket.
            float rel, drop = 0, hop = 0;
            if (now < DROP_TICK) {
                float left = 1f - (float) now / DROP_TICK;
                rel = target + 4 * 360 * left * left;
                if (now > DROP_TICK - 25) {
                    float k = (now - (DROP_TICK - 25)) / 25f;
                    drop = k;
                    hop = (float) Math.abs(Math.sin(k * Math.PI * 3)) * (1 - k);
                    if (now % 5 == 0) w.playSound(at(w, WHEEL.x, TOP, WHEEL.z), Sound.BLOCK_BAMBOO_HIT, 0.5f, 1.8f);
                }
            } else {
                rel = target;
                drop = 1;
            }
            moveBall(wheelAngle + rel, drop, hop, 1);
            if (now % 4 == 0 && now < DROP_TICK) w.playSound(at(w, WHEEL.x, TOP, WHEEL.z), Sound.BLOCK_NOTE_BLOCK_HAT, 0.15f, 1.9f);
            if (now == DROP_TICK + 15) settle();
            if (now >= SPIN_TICKS) {
                cancelTimer();
                Roulette.later(plugin, () -> {
                    if (phase == Phase.RESULT) clearResult();
                }, RESULT_TICKS / 2);
            }
        }, 1, 1);
        if (dealer != null) dealer.look(WHEEL.x, WHEEL.z);
    }

    private void settle() {
        if (phase != Phase.SPINNING) return;
        phase = Phase.RESULT;
        int n = result;
        // What was on the layout, for the dealer to take in and pay out once the bets are settled.
        Map<UUID, Map<Bet, Long>> before = new HashMap<>();
        for (Map.Entry<UUID, Map<Bet, Long>> e : game.all().entrySet()) before.put(e.getKey(), new HashMap<>(e.getValue()));
        before.keySet().removeAll(game.settle(n));
        labels();
        if (dealer != null) dealer.rest();
        if (!spawned()) return;
        World w = label.getWorld();
        payout(w, before, n);
        Vector3f c = numberSpot(n);
        dolly.add(plainBlock(plugin, base(w), Material.GOLD_BLOCK, new Vector3f(c.x, TOP + 0.04f, c.z), new Vector3f(0.05f, 0.06f, 0.05f)));
        dolly.add(model(plugin, base(w), Settings.ROULETTE_DOLLY, new Vector3f(c.x, TOP + 0.004f, c.z), 0.12f, 0));
        Location l = at(w, c.x, TOP + 0.1f, c.z);
        w.spawnParticle(Particle.HAPPY_VILLAGER, l, 8, 0.05, 0.05, 0.05, 0);
        w.playSound(l, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.2f);
    }

    /**
     * The settling on the layout: winning places light up, losing chips go to the dealer, winnings are pushed out
     * beside the chips that won them, and each winner's take floats over the table.
     */
    private void payout(World w, Map<UUID, Map<Bet, Long>> before, int n) {
        Location at = base(w);
        Vector3f tray = new Vector3f(-0.4f, TOP + 0.006f, -0.58f);
        List<Long> values = plugin.roulette().settings().chips();
        Map<Bet, Integer> seen = new HashMap<>();
        java.util.Set<Bet> lit = new java.util.HashSet<>();
        List<String> winners = new ArrayList<>();
        boolean big = false, swept = false, pays = false;
        int order = 0;
        Vector3f lost = null, won = null;
        for (Map.Entry<UUID, Map<Bet, Long>> e : before.entrySet()) {
            long staked = 0, paid = 0;
            for (Map.Entry<Bet, Long> b : e.getValue().entrySet()) {
                long amount = b.getValue(), back = b.getKey().payout(amount, n);
                staked += amount;
                paid += back;
                int k = seen.merge(b.getKey(), 1, Integer::sum) - 1;
                Vector3f c = betSpot(b.getKey());
                Vector3f spot = new Vector3f(c.x + 0.035f * k, TOP + 0.006f, c.z - 0.03f * k);
                dolly.addAll(settleStake(plugin, at, values, spot, 0.11f, amount, back, tray, order++));
                if (back > 0) lit.add(b.getKey());
                else swept = true;
                if (back <= 0 && lost == null) lost = spot;
                if (back > amount && won == null) won = spot;
                if (back > amount) pays = true;
            }
            if (paid > staked) {
                // What the player is up, the way the chat says it: the bets that won came back too.
                String name = Bukkit.getOfflinePlayer(e.getKey()).getName();
                winners.add("<white>" + MiniText.escape(name == null ? "?" : name) + " <gold><b>+" + plugin.roulette().money(paid - staked));
                if (paid >= 10 * staked) big = true;
            }
        }
        chipSounds(plugin, w, swept, pays);
        // The dolly goes on the number first, then the chips are taken in and paid.
        Vector3f n0 = numberSpot(n);
        if (dealer != null) dealer.reach(n0.x, n0.z);
        Vector3f l0 = lost, w0 = won;
        later(plugin, () -> dealerSettles(plugin, dealer, l0, w0), 8);
        for (Bet b : lit) {
            Vector3f c = betSpot(b);
            float[] size = cellSize(b);
            dolly.add(winPlate(plugin, at, c.x, TOP, c.z, size[0] - 0.012f, size[1] - 0.012f));
        }
        lamp(plugin, winners.isEmpty() ? Lamp.IDLE : Lamp.WIN);
        if (!winners.isEmpty()) dolly.add(winText(plugin, at(w, 0.8f, TOP + 0.55f, -0.2f), winners, 0.45f));
        if (big) bigWin(at(w, 0.8f, TOP + 0.45f, 0));
    }

    @Override
    void ambient(LuckyCasinoPlugin plugin, int beat) {
        if (!spawned()) return;
        if (phase == Phase.IDLE && dealer != null && beat % 2 == 0) dealer.glance();
        else if (phase == Phase.BETTING) clatter(label.getWorld());
    }

    /** Width and depth of a place on the layout. */
    private static float[] cellSize(Bet b) {
        return switch (b.type()) {
            case STRAIGHT -> new float[] {CELL, b.number() == 0 ? 3 * CELL : CELL};
            case DOZEN_1, DOZEN_2, DOZEN_3 -> new float[] {4 * CELL, CELL};
            case COLUMN_1, COLUMN_2, COLUMN_3 -> new float[] {CELL, CELL};
            default -> new float[] {2 * CELL, CELL};
        };
    }

    private void clearResult() {
        clearDolly();
        phase = Phase.IDLE;
        if (game != null && !game.empty()) startBetting();
        labels();
    }

    /** Spin cut short (chunk unloading, table removed): the number was drawn when betting closed. */
    private void finishSpin() {
        cancelTimer();
        if (phase == Phase.SPINNING) settle();
        phase = Phase.IDLE;
    }

    @Override
    void finish(LuckyCasinoPlugin plugin) {
        theGame(plugin);
        cancelTimer();
        if (phase == Phase.SPINNING) finishSpin();
        // Bets left after the spin (put down while the result showed) go back too.
        game.refundAll();
        clearDolly();
        phase = Phase.IDLE;
    }

    private void clearDolly() {
        for (Entity e : dolly) e.remove();
        dolly.clear();
    }

    private void cancelTimer() {
        if (timer != null) timer.cancel();
        timer = null;
    }

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(TABLE_X0, -TABLE_Z, TABLE_X1, TABLE_Z, 0, 1));
    }

    @Override
    protected void cleared() {
        cells.clear();
        wheelHit = null;
        java.util.Arrays.fill(pockets, null);
        java.util.Arrays.fill(frets, null);
        ball = null;
        label = null;
        dealer = null;
        chips.clear();
        dolly.clear();
        head = null;
        packBall = null;
    }

    // --- Signs ---

    private Component status(Player p) {
        Lang lang = plugin.lang();
        return switch (phase) {
            case IDLE -> lang.get(p, "roulette.status.idle");
            case BETTING -> lang.get(p, "roulette.status.betting", Lang.tag("seconds", countdown));
            case SPINNING -> lang.get(p, "roulette.status.spinning");
            case RESULT -> lang.get(p, "roulette.status.result", Lang.tag("number", MiniText.of(Roulette.mini(result))));
        };
    }

    private void labels() {
        if (!spawned()) return;
        lamp(plugin, switch (phase) {
            case IDLE -> Lamp.IDLE;
            case BETTING -> Lamp.BETTING;
            case SPINNING -> Lamp.PLAYING;
            case RESULT -> null;
        });
        StringBuilder s = new StringBuilder("<gold><b>" + sign(plugin, "sign.title.roulette") + "</b>\n");
        switch (phase) {
            case IDLE -> s.append(sign(plugin, "sign.idle")).append("\n").append(sign(plugin, "sign.roulette.board"))
                    .append("\n").append(sign(plugin, "sign.chips"));
            case BETTING -> s.append(sign(plugin, "sign.closing", "seconds", countdown)).append("\n")
                    .append(sign(plugin, "sign.roulette.spin", "ready", readyCount(), "all", game.all().size()));
            case SPINNING -> s.append(sign(plugin, "sign.no-more"));
            case RESULT -> s.append(Roulette.mini(result)).append(" <white>").append(sign(plugin, "sign.roulette." + Roulette.colour(result)));
        }
        if (game != null && !game.history().isEmpty()) {
            // The last spins, newest first, the way a casino's result board shows them.
            s.append("\n").append(sign(plugin, "sign.history")).append("\n");
            int k = 0;
            for (int n : game.history()) {
                if (k++ >= 6) break;
                // Black in white: dark grey is lost on the sign's dark back.
                String colour = n == 0 ? "green" : Roulette.colour(n).equals("red") ? "red" : "white";
                s.append("<").append(colour).append(">")
                        .append(sign(plugin, n == 0 ? "sign.history.zero" : "sign.history." + Roulette.colour(n), "n", n))
                        .append("</").append(colour).append(">  ");
            }
        }
        label.text(MiniText.of(s.toString().trim()));
    }
}
