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
 * A craps table. From the players back: the pass line, don't pass, the field, the hardways and one-roll bets,
 * the place bets; the dice bowl at the back corner, and the puck on the point. Same numbers as tools/draw-tables.py.
 */
final class CrapsTable extends SharedTable<CrapsBet, Craps.Roll> {
    private static final float HALF_X = 1.6f, Z0 = -1.1f, Z1 = 0.7f, RAIL = 0.14f;
    private static final float PASS_Z = 0.46f, DONT_Z = 0.28f, FIELD_Z = 0.07f, PROP_Z = -0.2f, PLACE_Z = -0.5f;
    private static final float LINE_W = 2.8f, LINE_D = 0.16f, FIELD_D = 0.22f, PROP_W = 0.27f, PROP_D = 0.24f, PLACE_W = 0.36f, PLACE_D = 0.28f;
    private static final Vector3f BOWL = new Vector3f(1.2f, TOP, -0.8f);
    private static final float DIE = 0.14f, LAND_Z = -0.82f;

    /** The puck: white "ON" on the point's place box, black "OFF" when there is none. */
    private TextDisplay puck;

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

    static float placeX(int n) {
        int k = switch (n) {
            case 4 -> 0;
            case 5 -> 1;
            case 6 -> 2;
            case 8 -> 3;
            case 9 -> 4;
            default -> 5;
        };
        return -0.9f + PLACE_W * k;
    }

    @Override
    protected Map<CrapsBet, Cell> layout() {
        Map<CrapsBet, Cell> out = new LinkedHashMap<>();
        out.put(CrapsBet.of(CrapsBet.Type.PASS), new Cell(new Vector3f(0, TOP, PASS_Z), LINE_W, LINE_D, Material.WHITE_CONCRETE, "PASS LINE"));
        out.put(CrapsBet.of(CrapsBet.Type.DONT_PASS), new Cell(new Vector3f(0, TOP, DONT_Z), LINE_W, LINE_D, Material.BLACK_CONCRETE, "DON'T PASS"));
        out.put(CrapsBet.of(CrapsBet.Type.FIELD), new Cell(new Vector3f(0, TOP, FIELD_Z), LINE_W, FIELD_D, Material.YELLOW_CONCRETE, "FIELD"));
        String[][] props = {{"HARD", "4"}, {"HARD", "6"}, {"HARD", "8"}, {"HARD", "10"}, {"ANY_SEVEN", "ANY 7"}, {"ANY_CRAPS", "CRAPS"},
                {"YO", "YO 11"}, {"ACES", "2"}, {"ACE_DEUCE", "3"}, {"BOXCARS", "12"}};
        for (int k = 0; k < props.length; k++) {
            CrapsBet bet = props[k][0].equals("HARD") ? new CrapsBet(CrapsBet.Type.HARD, Integer.parseInt(props[k][1]))
                    : CrapsBet.of(CrapsBet.Type.valueOf(props[k][0]));
            String text = bet.type() == CrapsBet.Type.HARD ? "H" + bet.number() : props[k][1];
            out.put(bet, new Cell(new Vector3f(-1.215f + PROP_W * k, TOP, PROP_Z), PROP_W, PROP_D, CrapsBoard.material(bet), text));
        }
        for (int n : new int[] {4, 5, 6, 8, 9, 10}) {
            out.put(new CrapsBet(CrapsBet.Type.PLACE, n), new Cell(new Vector3f(placeX(n), TOP, PLACE_Z), PLACE_W, PLACE_D, Material.LIGHT_BLUE_CONCRETE,
                    Integer.toString(n)));
        }
        return out;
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
        puck = text(plugin, at, 1f);
        puck.setBillboard(Display.Billboard.FIXED);
        drawPuck();
        return clickable(plugin, at(w, BOWL.x, TOP - 0.02f, BOWL.z), 0.34f, 0.2f);
    }

    @Override
    protected void clearedParts() {
        puck = null;
    }

    /** The puck sits on the point's place box, or off to the side. */
    private void drawPuck() {
        if (puck == null || !puck.isValid()) return;
        int point = book == null ? 0 : plugin.craps().point(book);
        float x = point == 0 ? -1.3f : placeX(point), z = PLACE_Z - 0.08f;
        puck.text(MiniText.of(point == 0 ? "<white><b>OFF" : "<black><b>ON"));
        puck.setBackgroundColor(point == 0 ? Color.fromARGB(255, 20, 20, 24) : Color.fromARGB(255, 245, 245, 240));
        Vector3f pos = new Vector3f(x, TOP + 0.012f, z).rotate(turn());
        puck.setInterpolationDelay(0);
        puck.setInterpolationDuration(6);
        puck.setTransformation(new Transformation(pos, new Quaternionf(turn()).rotateX((float) -Math.PI / 2), new Vector3f(0.4f), new Quaternionf()));
    }

    @Override
    protected int play(Craps.Roll r) {
        World w = label.getWorld();
        Location at = base(w);
        // The two dice fly from the bowl, tumbling, and land on the felt.
        int[] v = {r.a(), r.b()};
        ItemDisplay[] dice = new ItemDisplay[2];
        float[] landX = {-0.18f, 0.12f};
        for (int i = 0; i < 2; i++) {
            dice[i] = model(plugin, at, Settings.dieModel(1 + (i * 3)), new Vector3f(BOWL.x, TOP + 0.1f, BOWL.z), DIE, 0);
            shown.add(dice[i]);
        }
        int steps = 8;
        for (int s = 1; s <= steps; s++) {
            int k = s;
            Roulette.later(plugin, () -> {
                if (!spawned()) return;
                float f = (float) k / steps;
                for (int i = 0; i < 2; i++) {
                    if (!dice[i].isValid()) continue;
                    float x = BOWL.x + (landX[i] - BOWL.x) * f;
                    float z = BOWL.z + (LAND_Z + 0.04f * i - BOWL.z) * f;
                    float y = TOP + 0.5f * DIE + 0.35f * (float) Math.sin(Math.PI * f);
                    Quaternionf spin = new Quaternionf(turn()).rotateXYZ(2.1f * k + i, 1.7f * k, 0.9f * k * (i + 1));
                    dice[i].setInterpolationDelay(0);
                    dice[i].setInterpolationDuration(3);
                    dice[i].setTransformation(new Transformation(new Vector3f(x, y, z).rotate(turn()), spin, new Vector3f(DIE), new Quaternionf()));
                }
                if (k == steps) w.playSound(at(w, 0, TOP, LAND_Z), Sound.BLOCK_WOOD_HIT, 0.9f, 1.4f);
            }, 3L * k);
        }
        // Then they lie still, face up.
        Roulette.later(plugin, () -> {
            if (!spawned()) return;
            for (int i = 0; i < 2; i++) {
                if (dice[i].isValid()) dice[i].remove();
                float x = landX[i], z = LAND_Z + 0.04f * i;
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
            w.playSound(at(w, 0, TOP, LAND_Z), Sound.BLOCK_WOOD_PLACE, 0.9f, 1.1f);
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
        return new Vector3f(0.6f, 0, -1.55f);
    }

    @Override
    protected Vector3f mainSpot() {
        return BOWL;
    }

    @Override
    protected Vector3f labelSpot() {
        return new Vector3f(-0.6f, TOP + 1.05f, Z0 + 0.05f);
    }

    @Override
    protected String shortResult(Craps.Roll r) {
        int t = r.total();
        String what;
        if (r.comeOut()) what = t == 7 || t == 11 ? "<green>NATURAL" : t == 2 || t == 3 || t == 12 ? "<red>CRAPS" : "<yellow>POINT " + t;
        else what = t == r.point() ? "<green>POINT MADE" : t == 7 ? "<red>SEVEN OUT" : "<gray>POINT " + r.point();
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

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-HALF_X, Z0, HALF_X, Z1, 0, 1));
    }
}
