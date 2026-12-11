package sh.aki.luckycasino.paper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckycasino.core.bigsix.BigSix;

/**
 * A big six table: the seven bets in a row on a small table, the wheel standing up behind it on its
 * post, the clapper at the top. Same numbers as tools/draw-tables.py.
 */
final class BigSixTable extends SharedTable<BigSix.Segment, BigSix.Segment> {
    private static final float HALF_X = 1.0f, Z0 = -0.5f, Z1 = 0.45f, RAIL = 0.14f;
    private static final float BET_Z = 0.05f, BET_W = 0.22f, BET_D = 0.4f;
    /** The stand's foot, and the wheel on its axle in front of the post. */
    private static final float STAND_Z = -0.95f, AXLE_Y = 1.95f, WHEEL_SCALE = 1.8f;
    private static final float WHEEL_Z = STAND_Z + 0.11f;
    private static final float STEP = 360f / 54;

    private ItemDisplay wheel;
    /** Plain look: the symbol under the clapper. */
    private TextDisplay pointer;
    /** Degrees the wheel is turned; segment {@code i} is at the top when this is 180 + i * STEP. */
    private float wheelAngle = 180;

    BigSixTable(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return "bigsix";
    }

    @Override
    SharedGame<BigSix.Segment, BigSix.Segment> service(LuckyCasinoPlugin plugin) {
        return plugin.bigsix();
    }

    private static Material plain(BigSix.Segment s) {
        return switch (s) {
            case JOKER -> Material.RED_CONCRETE;
            case LOGO -> Material.WHITE_CONCRETE;
            default -> BigSixBoard.material(s);
        };
    }

    private static String symbol(BigSix.Segment s) {
        return switch (s) {
            case JOKER -> "JOKER";
            case LOGO -> "LOGO";
            default -> Integer.toString(s.pays);
        };
    }

    @Override
    protected Map<BigSix.Segment, Cell> layout() {
        Map<BigSix.Segment, Cell> out = new LinkedHashMap<>();
        BigSix.Segment[] all = BigSix.Segment.values();
        for (int k = 0; k < all.length; k++) {
            out.put(all[k], new Cell(new Vector3f(-0.72f + 0.24f * k, TOP, BET_Z), BET_W, BET_D, plain(all[k]), symbol(all[k])));
        }
        return out;
    }

    @Override
    protected Interaction buildTable(LuckyCasinoPlugin plugin, World w, Location at) {
        model(plugin, at, Settings.BIGSIX_TABLE, new Vector3f(0, 0, 0), 2f, 0);
        float width = 2 * HALF_X, cz = (Z0 + Z1) / 2, depth = Z1 - Z0;
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(0, 0.45f, cz), new Vector3f(width - 0.24f, 0.9f, depth - 0.24f));
        plainBlock(plugin, at, Material.GREEN_WOOL, new Vector3f(0, TOP - 0.05f, cz), new Vector3f(width, 0.1f, depth));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(0, TOP, Z1 - RAIL / 2), new Vector3f(width, 0.11f, RAIL));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(-HALF_X + RAIL / 2, TOP, cz), new Vector3f(RAIL, 0.11f, depth));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(HALF_X - RAIL / 2, TOP, cz), new Vector3f(RAIL, 0.11f, depth));

        // The stand and the wheel.
        model(plugin, at, Settings.BIGSIX_STAND, new Vector3f(0, 0, STAND_Z), 2f, 0);
        wheel = plugin.looks().packOnly(itemDisplay(plugin, at, plugin.picture(Settings.BIGSIX_WHEEL), wheelTransform(wheelAngle)));
        // Without the pack: a post, a board for the wheel, and the symbol under the clapper written on it.
        plainBlock(plugin, at, Material.DARK_OAK_LOG, new Vector3f(0, AXLE_Y / 2, STAND_Z), new Vector3f(0.12f, AXLE_Y, 0.12f));
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(0, AXLE_Y, WHEEL_Z), new Vector3f(1.3f, 1.3f, 0.06f));
        plainBlock(plugin, at, Material.GOLD_BLOCK, new Vector3f(0, AXLE_Y + 0.72f, WHEEL_Z + 0.04f), new Vector3f(0.08f, 0.14f, 0.04f));
        pointer = text(plugin, at, 1f);
        pointer.setBillboard(Display.Billboard.FIXED);
        pointer.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        Vector3f p = new Vector3f(0, AXLE_Y - 0.2f, WHEEL_Z + 0.04f).rotate(turn());
        pointer.setTransformation(new Transformation(p, new Quaternionf(turn()), new Vector3f(1.4f), new Quaternionf()));
        plugin.looks().plainOnly(pointer);
        showPointer(BigSix.WHEEL.get(indexAt(wheelAngle)));
        return clickable(plugin, at(w, 0, AXLE_Y - 0.9f, WHEEL_Z), 0.6f, 1.8f);
    }

    @Override
    protected void clearedParts() {
        wheel = null;
        pointer = null;
    }

    /** The wheel stood up facing the players, turned {@code degrees} about its axle. */
    private Transformation wheelTransform(float degrees) {
        Vector3f c = new Vector3f(0, AXLE_Y, WHEEL_Z).rotate(turn());
        // Built lying flat: tip it so its face looks out of the table's front, then turn it on its axle.
        Quaternionf rot = new Quaternionf(turn()).rotateX((float) Math.PI / 2).rotateY((float) Math.toRadians(degrees));
        return new Transformation(c, rot, new Vector3f(WHEEL_SCALE), new Quaternionf());
    }

    /** The segment under the clapper with the wheel turned this far. */
    private static int indexAt(float degrees) {
        return Math.floorMod(Math.round((degrees - 180) / STEP), 54);
    }

    private void showPointer(BigSix.Segment s) {
        if (pointer != null && pointer.isValid()) pointer.text(MiniText.of(BigSixGame.colour(s) + "<b>" + symbol(s)));
    }

    @Override
    protected int play(BigSix.Segment s) {
        World w = label.getWorld();
        int target = plugin.bigsix().lastIndex;
        float from = wheelAngle % 360;
        float to = 180 + target * STEP;
        // Two or three turns, slowing all the way, to just short of the peg before the segment; then it creeps
        // over the peg (will it make it?), rocks a little past and settles back.
        float end = to + (float) java.util.concurrent.ThreadLocalRandom.current().nextDouble(-0.25, 0.25) * STEP;
        float total = 720 + Math.floorMod(Math.round(to - from), 360) + (end - to);
        float shy = total - (end - (to - 0.5f * STEP)) - 0.12f * STEP;
        int spin = 112, creep = 30, rock = 8, ticks = spin + creep + rock;
        int[] lastPeg = {(int) Math.floor(from / STEP)};
        for (int t = 2; t <= ticks; t += 2) {
            float angle;
            if (t <= spin) {
                float f = (float) t / spin;
                angle = from + shy * (1 - (float) Math.pow(1 - f, 4));
            } else if (t <= spin + creep) {
                float f = (float) (t - spin) / creep;
                angle = from + shy + (total + 0.1f * STEP - shy) * (f * f * (3 - 2 * f));
            } else {
                float f = (float) (t - spin - creep) / rock;
                angle = from + total + 0.1f * STEP * (1 - f);
            }
            float a2 = angle;
            boolean last = t == ticks;
            Roulette.later(plugin, () -> {
                if (!spawned()) return;
                wheelAngle = a2;
                if (wheel != null && wheel.isValid()) {
                    wheel.setInterpolationDelay(0);
                    wheel.setInterpolationDuration(2);
                    wheel.setTransformation(wheelTransform(a2));
                }
                showPointer(last ? s : BigSix.WHEEL.get(indexAt(a2)));
                int peg = (int) Math.floor(a2 / STEP);
                if (peg != lastPeg[0]) {
                    lastPeg[0] = peg;
                    w.playSound(at(w, 0, AXLE_Y + 0.85f, WHEEL_Z), Sound.BLOCK_WOODEN_BUTTON_CLICK_ON, 0.6f, 1.6f);
                }
            }, t);
        }
        if (dealer != null) Roulette.later(plugin, () -> {
            if (spawned() && dealer != null) dealer.look(0, WHEEL_Z);
        }, 2);
        return ticks + 10;
    }

    @Override
    protected SharedBoard<BigSix.Segment, BigSix.Segment> board(Player p, Book<BigSix.Segment, BigSix.Segment> book, Supplier<Component> status, Runnable ready) {
        return new BigSixBoard(plugin, p, book, status, ready);
    }

    @Override
    protected Vector3f dealerFeet() {
        return new Vector3f(1.0f, 0, -1.05f);
    }

    @Override
    protected Vector3f mainSpot() {
        return new Vector3f(0, AXLE_Y, WHEEL_Z);
    }

    @Override
    protected Vector3f labelSpot() {
        return new Vector3f(0, AXLE_Y + 1.25f, WHEEL_Z);
    }

    @Override
    protected String shortResult(BigSix.Segment s) {
        return BigSixGame.colour(s) + "<b>" + sign(plugin, "bigsix.bet." + s.id()) + "</b> " + sign(plugin, "sign.pays", "odds", s.pays + ":1");
    }

    @Override
    protected String mainName() {
        return "wheel";
    }

    @Override
    protected String historyMark(BigSix.Segment s) {
        String t = switch (s) {
            case JOKER -> sign(plugin, "bigsix.bet.joker");
            case LOGO -> sign(plugin, "bigsix.bet.logo");
            default -> sign(plugin, "sign.history.pays", "n", s.pays);
        };
        return BigSixGame.colour(s) + t + "</" + BigSixGame.colour(s).substring(1);
    }

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-HALF_X, Z0, HALF_X, Z1, 0, 1), new Solid(-0.5f, STAND_Z - 0.3f, 0.5f, STAND_Z + 0.3f, 0, 1));
    }
}
