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
import sh.aki.luckycasino.core.sicbo.Dice;
import sh.aki.luckycasino.core.sicbo.SicBoBet;

/**
 * A sic bo table: the layout in five rows (small, doubles, any triple, big / odd, triples, even /
 * totals / combinations / singles) and the shaker behind it. Same numbers as tools/draw-tables.py.
 */
final class SicBoTable extends SharedTable<SicBoBet, Dice> {
    private static final float HALF_X = 1.85f, Z0 = -1.05f, Z1 = 0.75f, RAIL = 0.14f;
    private static final float CW = 0.21f;
    private static final float[] ROW = {-0.50f, -0.29f, -0.08f, 0.13f, 0.36f};
    private static final Vector3f SHAKER = new Vector3f(0, TOP, -0.78f);
    private static final float SHAKER_SCALE = 0.42f, DIE = 0.14f;

    private ItemDisplay shaker;

    SicBoTable(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return "sicbo";
    }

    @Override
    SharedGame<SicBoBet, Dice> service(LuckyCasinoPlugin plugin) {
        return plugin.sicbo();
    }

    private static float pos(int p) {
        return (p - 7) * CW;
    }

    @Override
    protected Map<SicBoBet, Cell> layout() {
        Map<SicBoBet, Cell> out = new LinkedHashMap<>();
        out.put(SicBoBet.of(SicBoBet.Type.SMALL), new Cell(new Vector3f(pos(1), TOP, ROW[0]), 3 * CW, CW, Material.ORANGE_CONCRETE, "SMALL"));
        out.put(SicBoBet.of(SicBoBet.Type.ANY_TRIPLE), new Cell(new Vector3f(pos(7), TOP, ROW[0]), 3 * CW, CW, Material.YELLOW_CONCRETE, "ANY 3"));
        out.put(SicBoBet.of(SicBoBet.Type.BIG), new Cell(new Vector3f(pos(13), TOP, ROW[0]), 3 * CW, CW, Material.ORANGE_CONCRETE, "BIG"));
        int[] sides = {3, 4, 5, 9, 10, 11};
        for (int i = 0; i < 6; i++) {
            out.put(SicBoBet.of(SicBoBet.Type.DOUBLE, i + 1), new Cell(new Vector3f(pos(sides[i]), TOP, ROW[0]), CW, CW, Material.MAGENTA_CONCRETE, (i + 1) + "" + (i + 1)));
            out.put(SicBoBet.of(SicBoBet.Type.TRIPLE, i + 1), new Cell(new Vector3f(pos(sides[i]), TOP, ROW[1]), CW, CW, Material.PURPLE_CONCRETE, (i + 1) + "" + (i + 1) + (i + 1)));
        }
        out.put(SicBoBet.of(SicBoBet.Type.ODD), new Cell(new Vector3f(pos(1), TOP, ROW[1]), 3 * CW, CW, Material.YELLOW_TERRACOTTA, "ODD"));
        out.put(SicBoBet.of(SicBoBet.Type.EVEN), new Cell(new Vector3f(pos(13), TOP, ROW[1]), 3 * CW, CW, Material.YELLOW_TERRACOTTA, "EVEN"));
        for (int k = 0; k < 14; k++) {
            out.put(SicBoBet.of(SicBoBet.Type.TOTAL, k + 4), new Cell(new Vector3f((k - 6.5f) * CW, TOP, ROW[2]), CW, CW, Material.CYAN_CONCRETE, Integer.toString(k + 4)));
        }
        int k = 0;
        for (int a = 1; a <= 6; a++) {
            for (int b = a + 1; b <= 6; b++) {
                out.put(SicBoBet.combination(a, b), new Cell(new Vector3f(pos(k), TOP, ROW[3]), CW, CW, Material.LIGHT_BLUE_CONCRETE, a + "-" + b));
                k++;
            }
        }
        for (int n = 1; n <= 6; n++) {
            out.put(SicBoBet.of(SicBoBet.Type.SINGLE, n), new Cell(new Vector3f((n - 3.5f) * 0.525f, TOP, ROW[4]), 0.525f, 0.24f, Material.WHITE_CONCRETE, Integer.toString(n)));
        }
        return out;
    }

    @Override
    protected float clickSize() {
        return CW;
    }

    @Override
    protected Interaction buildTable(LuckyCasinoPlugin plugin, World w, Location at) {
        model(plugin, at, Settings.SICBO_TABLE, new Vector3f(0, 0, 0), 2f, 0);
        float width = 2 * HALF_X, cz = (Z0 + Z1) / 2, depth = Z1 - Z0;
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(0, 0.45f, cz), new Vector3f(width - 0.24f, 0.9f, depth - 0.24f));
        plainBlock(plugin, at, Material.GREEN_WOOL, new Vector3f(0, TOP - 0.05f, cz), new Vector3f(width, 0.1f, depth));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(0, TOP, Z1 - RAIL / 2), new Vector3f(width, 0.11f, RAIL));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(-HALF_X + RAIL / 2, TOP, cz), new Vector3f(RAIL, 0.11f, depth));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(HALF_X - RAIL / 2, TOP, cz), new Vector3f(RAIL, 0.11f, depth));
        // The shaker: a dome over a base.
        shaker = model(plugin, at, Settings.SICBO_SHAKER, new Vector3f(SHAKER), SHAKER_SCALE, 0);
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(SHAKER.x, TOP + 0.02f, SHAKER.z), new Vector3f(0.26f, 0.04f, 0.26f));
        plainBlock(plugin, at, Material.GLASS, new Vector3f(SHAKER.x, TOP + 0.13f, SHAKER.z), new Vector3f(0.22f, 0.18f, 0.22f));
        return clickable(plugin, at(w, SHAKER.x, TOP - 0.02f, SHAKER.z), 0.3f, 0.3f);
    }

    @Override
    protected void clearedParts() {
        shaker = null;
    }

    @Override
    protected int play(Dice d) {
        World w = label.getWorld();
        Location at = base(w);
        // Shake: the dome rattles up and down.
        Transformation rest = shaker != null ? shaker.getTransformation() : null;
        for (int i = 0; i < 12; i++) {
            int k = i;
            Roulette.later(plugin, () -> {
                if (!spawned()) return;
                if (shaker != null && shaker.isValid() && rest != null) {
                    float up = k % 2 == 0 ? 0.04f : 0f;
                    Vector3f t = new Vector3f(0, up, 0).add(rest.getTranslation());
                    shaker.setInterpolationDelay(0);
                    shaker.setInterpolationDuration(2);
                    shaker.setTransformation(new Transformation(t, rest.getLeftRotation(), rest.getScale(), rest.getRightRotation()));
                }
                w.playSound(at(w, SHAKER.x, TOP + 0.1f, SHAKER.z), Sound.BLOCK_BAMBOO_HIT, 0.7f, 1.4f + 0.04f * k);
            }, 2 + 3L * i);
        }
        // Then the dice drop out in front of the shaker, tumbling once, and lie face up; the total is called.
        int[] v = d.values();
        Roulette.later(plugin, () -> {
            if (!spawned()) return;
            for (int i = 0; i < 3; i++) {
                float x = SHAKER.x + (i - 1) * 0.1f, z = SHAKER.z + 0.17f + (i == 1 ? 0.03f : 0);
                float spin = (float) (Math.PI / 2 * ((v[i] + i) % 4)) + 0.2f * (i - 1);
                ItemDisplay die = model(plugin, at, Settings.dieModel(v[i]), new Vector3f(x, TOP - 0.25f * DIE, z), DIE, spin);
                shown.add(die);
                Transformation still = die.getTransformation();
                die.setTransformation(new Transformation(new Vector3f(still.getTranslation()).add(0, 0.22f, 0),
                        new Quaternionf(still.getLeftRotation()).rotateXYZ(1.3f + i, 0.8f, 0.6f * i), still.getScale(), new Quaternionf()));
                Roulette.later(plugin, () -> glide(die, still, 4), 2 + i);
            }
            w.playSound(at(w, SHAKER.x, TOP + 0.1f, SHAKER.z), Sound.BLOCK_BAMBOO_HIT, 0.8f, 1.0f);
        }, 40);
        Roulette.later(plugin, () -> {
            if (!spawned()) return;
            for (int i = 0; i < 3; i++) {
                float x = SHAKER.x + (i - 1) * 0.1f, z = SHAKER.z + 0.17f + (i == 1 ? 0.03f : 0);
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
            int total = v[0] + v[1] + v[2];
            boolean triple = v[0] == v[1] && v[1] == v[2];
            String word = triple ? "<light_purple>" + sign(plugin, "sign.sicbo.triple") : total <= 10 ? "<aqua>" + sign(plugin, "sign.sicbo.small") : "<red>" + sign(plugin, "sign.sicbo.big");
            callout(new Vector3f(SHAKER.x, TOP + 0.5f, SHAKER.z + 0.15f), "<white>" + v[0] + " " + v[1] + " " + v[2] + "  <gold><b>" + total + "</b> " + word);
            w.playSound(at(w, SHAKER.x, TOP + 0.1f, SHAKER.z), Sound.BLOCK_WOOD_PLACE, 0.9f, 1.1f);
        }, 47);
        return 64;
    }

    @Override
    protected SharedBoard<SicBoBet, Dice> board(Player p, Book<SicBoBet, Dice> book, Supplier<Component> status, Runnable ready) {
        return new SicBoBoard(plugin, p, book, status, ready);
    }

    @Override
    protected Vector3f dealerFeet() {
        return new Vector3f(0.45f, 0, -1.5f);
    }

    @Override
    protected Vector3f mainSpot() {
        return SHAKER;
    }

    @Override
    protected Vector3f labelSpot() {
        return new Vector3f(-0.9f, TOP + 1.05f, Z0 + 0.05f);
    }

    @Override
    protected String shortResult(Dice d) {
        return "<white><b>" + d.a() + " " + d.b() + " " + d.c() + "</b> <gray>= <white>" + d.total()
                + (d.triple() ? " <gold>" + sign(plugin, "sign.sicbo.triple") : " <yellow>" + sign(plugin, d.total() <= 10 ? "sign.sicbo.small" : "sign.sicbo.big"));
    }

    @Override
    protected String mainName() {
        return "shaker";
    }

    @Override
    protected String historyMark(Dice d) {
        String key = d.triple() ? "sign.history.triple" : d.total() <= 10 ? "sign.history.small" : "sign.history.big";
        String colour = d.triple() ? "gold" : d.total() <= 10 ? "aqua" : "red";
        return "<" + colour + ">" + sign(plugin, key, "n", d.total()) + "</" + colour + ">";
    }

    @Override
    protected int historyCount() {
        return 6;
    }

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-HALF_X, Z0, HALF_X, Z1, 0, 1));
    }
}
