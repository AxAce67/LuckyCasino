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
import sh.aki.luckycasino.core.craps.Craps;
import sh.aki.luckycasino.core.craps.CrapsBet;

/**
 * A craps table as in a casino: long, with the same layout at both ends (pass line along the front, don't pass,
 * the field, come and don't come, big 6 and 8 in the corner, the place numbers along the back) and the hardways
 * and one-roll bets in the middle. The stickman's dice bowl sits at the front of the middle, the boxman behind;
 * each end has its puck. Same numbers as tools/draw-tables.py.
 */
final class CrapsTable extends SharedTable<CrapsBet, Craps.Roll> {
    static final float HALF_X = 2.7f, Z0 = -1.2f, Z1 = 0.8f, RAIL = 0.14f;
    /** One end's layout, for the right end (x > 0); the left end is its mirror image. */
    static final float PASS_Z = 0.54f, PASS_D = 0.2f, DONT_Z = 0.36f, DONT_D = 0.14f, FIELD_Z = 0.15f, FIELD_D = 0.26f;
    static final float LINE_X = 1.62f, LINE_W = 1.8f;
    static final float COME_X = 1.47f, COME_W = 1.5f, COME_Z = -0.15f, COME_D = 0.3f, DC_Z = -0.40f, DC_D = 0.18f;
    static final float BIG_X = 2.38f, BIG_W = 0.3f, BIG6_Z = -0.13f, BIG8_Z = -0.39f, BIG_D = 0.24f;
    static final float PLACE_X0 = 0.87f, PLACE_W = 0.3f, PLACE_Z = -0.78f, PLACE_D = 0.5f;
    /** The middle: hardways, any seven, the one-roll numbers, any craps. */
    static final float MID_W = 0.58f, MID_D = 0.22f;
    static final Vector3f BOWL = new Vector3f(0, TOP, 0.5f);
    private static final float DIE = 0.14f;

    /** The puck at each end. */
    private final TextDisplay[] pucks = new TextDisplay[2];
    private List<Map<CrapsBet, Cell>> ends;

    CrapsTable(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return "craps";
    }

    @Override
    SharedGame<CrapsBet, Craps.Roll> service(LuckyCasinoPlugin plugin) {
        return plugin.craps();
    }

    /** A place number's box, x at the right end (the 4 nearest the middle). */
    static float placeX(int n) {
        int k = switch (n) {
            case 4 -> 0;
            case 5 -> 1;
            case 6 -> 2;
            case 8 -> 3;
            case 9 -> 4;
            default -> 5;
        };
        return PLACE_X0 + PLACE_W * k;
    }

    private static Cell at(float side, float x, float z, float w, float d, Material m, String text) {
        return new Cell(new Vector3f(side * x, TOP, z), w, d, m, text);
    }

    /** One end's cells: side 1 for the right end, -1 for the left. */
    private static Map<CrapsBet, Cell> end(float side) {
        Map<CrapsBet, Cell> out = new LinkedHashMap<>();
        out.put(CrapsBet.of(CrapsBet.Type.PASS), at(side, LINE_X, PASS_Z, LINE_W, PASS_D, Material.WHITE_CONCRETE, "PASS LINE"));
        out.put(CrapsBet.of(CrapsBet.Type.DONT_PASS), at(side, LINE_X, DONT_Z, LINE_W, DONT_D, Material.BLACK_CONCRETE, "DON'T PASS"));
        out.put(CrapsBet.of(CrapsBet.Type.FIELD), at(side, LINE_X, FIELD_Z, LINE_W, FIELD_D, Material.YELLOW_CONCRETE, "FIELD"));
        out.put(CrapsBet.of(CrapsBet.Type.COME), at(side, COME_X, COME_Z, COME_W, COME_D, Material.RED_CONCRETE, "COME"));
        out.put(CrapsBet.of(CrapsBet.Type.DONT_COME), at(side, COME_X, DC_Z, COME_W, DC_D, Material.BLACK_CONCRETE, "DON'T COME"));
        out.put(new CrapsBet(CrapsBet.Type.BIG, 6), at(side, BIG_X, BIG6_Z, BIG_W, BIG_D, Material.RED_TERRACOTTA, "6"));
        out.put(new CrapsBet(CrapsBet.Type.BIG, 8), at(side, BIG_X, BIG8_Z, BIG_W, BIG_D, Material.RED_TERRACOTTA, "8"));
        for (int n : new int[] {4, 5, 6, 8, 9, 10}) {
            out.put(new CrapsBet(CrapsBet.Type.PLACE, n), at(side, placeX(n), PLACE_Z, PLACE_W, PLACE_D, Material.LIGHT_BLUE_CONCRETE, Integer.toString(n)));
        }
        return out;
    }

    /** The middle, shared by both ends. */
    private static Map<CrapsBet, Cell> middle() {
        Map<CrapsBet, Cell> out = new LinkedHashMap<>();
        out.put(new CrapsBet(CrapsBet.Type.HARD, 6), at(1, -0.3f, -0.88f, MID_W, MID_D, Material.MAGENTA_CONCRETE, "H6"));
        out.put(new CrapsBet(CrapsBet.Type.HARD, 10), at(1, 0.3f, -0.88f, MID_W, MID_D, Material.MAGENTA_CONCRETE, "H10"));
        out.put(new CrapsBet(CrapsBet.Type.HARD, 8), at(1, -0.3f, -0.64f, MID_W, MID_D, Material.MAGENTA_CONCRETE, "H8"));
        out.put(new CrapsBet(CrapsBet.Type.HARD, 4), at(1, 0.3f, -0.64f, MID_W, MID_D, Material.MAGENTA_CONCRETE, "H4"));
        out.put(CrapsBet.of(CrapsBet.Type.ANY_SEVEN), at(1, 0, -0.40f, 2 * MID_W + 0.02f, 0.2f, Material.RED_CONCRETE, "ANY 7"));
        out.put(CrapsBet.of(CrapsBet.Type.ACES), at(1, -0.3f, -0.18f, MID_W, 0.2f, Material.ORANGE_CONCRETE, "2"));
        out.put(CrapsBet.of(CrapsBet.Type.BOXCARS), at(1, 0.3f, -0.18f, MID_W, 0.2f, Material.ORANGE_CONCRETE, "12"));
        out.put(CrapsBet.of(CrapsBet.Type.ACE_DEUCE), at(1, -0.3f, 0.04f, MID_W, 0.2f, Material.ORANGE_CONCRETE, "3"));
        out.put(CrapsBet.of(CrapsBet.Type.YO), at(1, 0.3f, 0.04f, MID_W, 0.2f, Material.ORANGE_CONCRETE, "11"));
        out.put(CrapsBet.of(CrapsBet.Type.ANY_CRAPS), at(1, 0, 0.26f, 2 * MID_W + 0.02f, 0.2f, Material.RED_CONCRETE, "CRAPS"));
        return out;
    }

    @Override
    protected Map<CrapsBet, Cell> layout() {
        return ends().getFirst();
    }

    @Override
    protected List<Map<CrapsBet, Cell>> ends() {
        if (ends == null) {
            Map<CrapsBet, Cell> right = end(1);
            right.putAll(middle());
            ends = List.of(right, end(-1));
        }
        return ends;
    }

    /** Come bets moved to a number sit in its box, low for come and high for don't come; odds sit beside their line bet. */
    @Override
    protected Cell chipCell(CrapsBet bet, int end) {
        float side = end == 1 ? -1 : 1;
        return switch (bet.type()) {
            case COME, DONT_COME -> {
                if (bet.number() == 0) yield super.chipCell(bet, end);
                float z = bet.type() == CrapsBet.Type.COME ? PLACE_Z + 0.12f : PLACE_Z - 0.15f;
                yield at(side, placeX(bet.number()), z, 0.16f, 0.16f, null, null);
            }
            case PASS_ODDS -> at(side, LINE_X + 0.3f, PASS_Z, 0.16f, 0.16f, null, null);
            case DONT_PASS_ODDS -> at(side, LINE_X + 0.3f, DONT_Z, 0.16f, 0.14f, null, null);
            default -> super.chipCell(bet, end);
        };
    }

    @Override
    protected Interaction buildTable(LuckyCasinoPlugin plugin, World w, Location at) {
        model(plugin, at, Settings.CRAPS_TABLE, new Vector3f(0, 0, 0), 2f, 0);
        float width = 2 * HALF_X, cz = (Z0 + Z1) / 2, depth = Z1 - Z0;
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(0, 0.45f, cz), new Vector3f(width - 0.24f, 0.9f, depth - 0.24f));
        plainBlock(plugin, at, Material.GREEN_WOOL, new Vector3f(0, TOP - 0.05f, cz), new Vector3f(width, 0.1f, depth));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(0, TOP, Z1 - RAIL / 2), new Vector3f(width, 0.11f, RAIL));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(-HALF_X + RAIL / 2, TOP, cz), new Vector3f(RAIL, 0.11f, depth));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(HALF_X - RAIL / 2, TOP, cz), new Vector3f(RAIL, 0.11f, depth));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(0, TOP, Z0 + RAIL / 2), new Vector3f(width, 0.2f, RAIL));
        // The dice bowl, with a pair of dice waiting in it.
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(BOWL.x, TOP + 0.03f, BOWL.z), new Vector3f(0.3f, 0.06f, 0.3f));
        for (int i = 0; i < 2; i++) {
            model(plugin, at, Settings.dieModel(5 + i), new Vector3f(BOWL.x + (i - 0.5f) * 0.1f, TOP + 0.06f - 0.25f * DIE, BOWL.z), DIE, 0.3f * i);
        }
        for (int i = 0; i < 2; i++) {
            pucks[i] = text(plugin, at, 1f);
            pucks[i].setBillboard(Display.Billboard.FIXED);
        }
        drawPuck();
        return clickable(plugin, at(w, BOWL.x, TOP - 0.02f, BOWL.z), 0.34f, 0.2f);
    }

    @Override
    protected void clearedParts() {
        pucks[0] = pucks[1] = null;
    }

    /** Each end's puck: white side up (ON) on the point's box, black side up (OFF) in the don't come bar. */
    private void drawPuck() {
        int point = book == null ? 0 : plugin.craps().point(book);
        for (int i = 0; i < 2; i++) {
            TextDisplay puck = pucks[i];
            if (puck == null || !puck.isValid()) continue;
            float side = i == 0 ? 1 : -1;
            float x = side * (point == 0 ? COME_X - COME_W / 2 + 0.12f : placeX(point)), z = point == 0 ? DC_Z + 0.02f : PLACE_Z - 0.1f;
            puck.text(MiniText.of(point == 0 ? "<white><b>OFF" : "<black><b>ON"));
            puck.setBackgroundColor(point == 0 ? Color.fromARGB(255, 20, 20, 24) : Color.fromARGB(255, 245, 245, 240));
            Vector3f pos = new Vector3f(x, TOP + 0.012f, z).rotate(turn());
            puck.setInterpolationDelay(0);
            puck.setInterpolationDuration(6);
            puck.setTransformation(new Transformation(pos, new Quaternionf(turn()).rotateX((float) -Math.PI / 2), new Vector3f(0.4f), new Quaternionf()));
        }
    }

    @Override
    protected int play(Craps.Roll r) {
        World w = label.getWorld();
        Location at = base(w);
        // The two dice fly from the bowl, tumbling, and land on the felt.
        int[] v = {r.a(), r.b()};
        ItemDisplay[] dice = new ItemDisplay[2];
        // Thrown to the far end, as a shooter must: to one end or the other.
        float side = java.util.concurrent.ThreadLocalRandom.current().nextBoolean() ? 1 : -1;
        float[] landX = {side * 1.95f, side * 2.12f};
        float[] landZ = {-0.25f, -0.12f};
        for (int i = 0; i < 2; i++) {
            dice[i] = model(plugin, at, Settings.dieModel(1 + (i * 3)), new Vector3f(BOWL.x, TOP + 0.1f, BOWL.z), DIE, 0);
            shown.add(dice[i]);
        }
        int steps = 10;
        for (int s = 1; s <= steps; s++) {
            int k = s;
            Roulette.later(plugin, () -> {
                if (!spawned()) return;
                float f = (float) k / steps;
                for (int i = 0; i < 2; i++) {
                    if (!dice[i].isValid()) continue;
                    float x = BOWL.x + (landX[i] - BOWL.x) * f;
                    float z = BOWL.z + (landZ[i] - BOWL.z) * f;
                    float y = TOP + 0.5f * DIE + 0.55f * (float) Math.sin(Math.PI * f);
                    Quaternionf spin = new Quaternionf(turn()).rotateXYZ(2.1f * k + i, 1.7f * k, 0.9f * k * (i + 1));
                    dice[i].setInterpolationDelay(0);
                    dice[i].setInterpolationDuration(3);
                    dice[i].setTransformation(new Transformation(new Vector3f(x, y, z).rotate(turn()), spin, new Vector3f(DIE), new Quaternionf()));
                }
                if (k == steps) w.playSound(at(w, landX[0], TOP, landZ[0]), Sound.BLOCK_WOOD_HIT, 0.9f, 1.4f);
            }, 3L * k);
        }
        // Then they lie still, face up.
        Roulette.later(plugin, () -> {
            if (!spawned()) return;
            for (int i = 0; i < 2; i++) {
                if (dice[i].isValid()) dice[i].remove();
                float x = landX[i], z = landZ[i];
                shown.add(model(plugin, at, Settings.dieModel(v[i]), new Vector3f(x, TOP - 0.25f * DIE, z), DIE, 0.25f * (i - 0.5f)));
                shown.add(plainBlock(plugin, at, Material.WHITE_CONCRETE, new Vector3f(x, TOP + 0.035f, z), new Vector3f(0.07f)));
                TextDisplay t = text(plugin, at, 1f);
                t.setBillboard(Display.Billboard.FIXED);
                t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                t.text(MiniText.of(v[i] == 1 || v[i] == 4 ? "<red><b>" + v[i] : "<black><b>" + v[i]));
                Vector3f pos = new Vector3f(x, TOP + 0.0715f, z + 0.03f).rotate(turn());
                t.setTransformation(new Transformation(pos, new Quaternionf(turn()).rotateX((float) -Math.PI / 2), new Vector3f(0.25f), new Quaternionf()));
                plugin.looks().plainOnly(t);
                shown.add(t);
            }
            w.playSound(at(w, landX[0], TOP, landZ[0]), Sound.BLOCK_WOOD_PLACE, 0.9f, 1.1f);
            // The stickman calls the roll.
            callout(new Vector3f((landX[0] + landX[1]) / 2, TOP + 0.5f, -0.2f), call(v[0], v[1]));
        }, 3L * steps + 3);
        return 3 * steps + 18;
    }

    @Override
    protected void labels() {
        super.labels();
        drawPuck();
    }

    @Override
    protected SharedBoard<CrapsBet, Craps.Roll> board(Player p, Book<CrapsBet, Craps.Roll> book, Supplier<Component> status, Runnable ready) {
        return new CrapsBoard(plugin, p, book, status, ready);
    }

    @Override
    protected Vector3f dealerFeet() {
        return new Vector3f(0, 0, -1.65f); // the boxman, behind the middle
    }

    @Override
    protected Vector3f mainSpot() {
        return BOWL;
    }

    @Override
    protected Vector3f labelSpot() {
        return new Vector3f(1.1f, TOP + 1.05f, Z0 + 0.05f);
    }

    @Override
    protected String shortResult(Craps.Roll r) {
        int t = r.total();
        String what;
        if (r.comeOut()) what = t == 7 || t == 11 ? "<green>" + sign(plugin, "sign.craps.natural") : t == 2 || t == 3 || t == 12
                ? "<red>" + sign(plugin, "sign.craps.craps") : "<yellow>" + sign(plugin, "sign.craps.point", "number", t);
        else what = t == r.point() ? "<green>" + sign(plugin, "sign.craps.made") : t == 7 ? "<red>" + sign(plugin, "sign.craps.seven-out")
                : "<gray>" + sign(plugin, "sign.craps.point", "number", r.point());
        return "<white><b>" + r.a() + " " + r.b() + "</b> <gray>= <white>" + t + " " + what;
    }

    @Override
    protected String mainName() {
        return "dice";
    }

    @Override
    protected String historyMark(Craps.Roll r) {
        int t = r.total();
        return t == 7 ? "<red>7</red>" : (r.comeOut() && Craps.isPoint(t)) || t == r.point() ? "<yellow>" + t + "</yellow>" : "<white>" + t + "</white>";
    }

    /** How the stickman calls a roll. */
    private String call(int a, int b) {
        int total = a + b;
        String name = switch (total) {
            case 2, 3, 7, 11, 12 -> sign(plugin, "sign.craps.call." + total);
            default -> a == b ? sign(plugin, "sign.craps.hard", "number", total) : String.valueOf(total);
        };
        String colour = total == 7 ? "<red>" : total == 2 || total == 3 || total == 12 ? "<gray>" : "<gold>";
        return "<white>" + a + " " + b + "  " + colour + "<b>" + name;
    }

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-HALF_X, Z0, HALF_X, Z1, 0, 1));
    }
}
