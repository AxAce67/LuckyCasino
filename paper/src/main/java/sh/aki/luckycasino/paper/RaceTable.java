package sh.aki.luckycasino.paper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckycasino.core.race.HorseRace;

/**
 * A horse racing table: five lanes on the back of the table, the horses at the start, the bets in a row in front,
 * and a bell that starts the race. Same numbers as tools/draw-tables.py.
 */
final class RaceTable extends SharedTable<HorseRace.Bet, HorseRace.Result> {
    private static final float HALF_X = 1.8f, Z0 = -1.0f, Z1 = 0.7f, RAIL = 0.14f;
    static final float START_X = -1.45f, FINISH_X = 1.35f, LANE0_Z = -0.75f, LANE_STEP = 0.14f;
    private static final float BET_Z = 0.3f, BET_W = 0.48f, BET_D = 0.4f;
    private static final Vector3f BELL = new Vector3f(1.5f, TOP, 0.3f);
    private static final float HORSE = 0.32f;
    private static final int RACE_TICKS = 140;

    private final ItemDisplay[] horses = new ItemDisplay[HorseRace.HORSES];
    private final BlockDisplay[] plainHorses = new BlockDisplay[HorseRace.HORSES];
    private final TextDisplay[] numbers = new TextDisplay[HorseRace.HORSES];

    RaceTable(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return "race";
    }

    @Override
    SharedGame<HorseRace.Bet, HorseRace.Result> service(LuckyCasinoPlugin plugin) {
        return plugin.race();
    }

    static float betX(int horse) {
        return -1.0f + 0.5f * horse;
    }

    static float laneZ(int horse) {
        return LANE0_Z + LANE_STEP * horse;
    }

    @Override
    protected Map<HorseRace.Bet, Cell> layout() {
        Map<HorseRace.Bet, Cell> out = new LinkedHashMap<>();
        for (int h = 0; h < HorseRace.HORSES; h++) {
            out.put(new HorseRace.Bet(h), new Cell(new Vector3f(betX(h), TOP, BET_Z), BET_W, BET_D, RaceGame.PLAIN[h],
                    (h + 1) + " " + HorseRace.ODDS[h] + ":1"));
        }
        return out;
    }

    @Override
    protected Interaction buildTable(LuckyCasinoPlugin plugin, World w, Location at) {
        model(plugin, at, Settings.RACE_TABLE, new Vector3f(0, 0, 0), 2f, 0);
        float width = 2 * HALF_X, cz = (Z0 + Z1) / 2, depth = Z1 - Z0;
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(0, 0.45f, cz), new Vector3f(width - 0.24f, 0.9f, depth - 0.24f));
        plainBlock(plugin, at, Material.GREEN_WOOL, new Vector3f(0, TOP - 0.05f, cz), new Vector3f(width, 0.1f, depth));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(0, TOP, Z1 - RAIL / 2), new Vector3f(width, 0.11f, RAIL));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(-HALF_X + RAIL / 2, TOP, cz), new Vector3f(RAIL, 0.11f, depth));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(HALF_X - RAIL / 2, TOP, cz), new Vector3f(RAIL, 0.11f, depth));
        float laneMid = laneZ(2), laneSpan = LANE_STEP * HorseRace.HORSES;
        plainBlock(plugin, at, Material.BROWN_CONCRETE_POWDER, new Vector3f((START_X + FINISH_X) / 2, TOP + 0.002f, laneMid),
                new Vector3f(FINISH_X - START_X + 0.2f, 0.002f, laneSpan));
        plainBlock(plugin, at, Material.WHITE_CONCRETE, new Vector3f(FINISH_X, TOP + 0.004f, laneMid), new Vector3f(0.03f, 0.002f, laneSpan));
        // The bell, seen by everyone.
        itemDisplay(plugin, at, new ItemStack(Material.BELL), item(new Vector3f(BELL.x, TOP + 0.12f, BELL.z), 0.3f));
        for (int h = 0; h < HorseRace.HORSES; h++) {
            horses[h] = plugin.looks().packOnly(itemDisplay(plugin, at, plugin.picture(Settings.horseModel(h + 1)), horseTransform(h, 0)));
            plainHorses[h] = plainBlock(plugin, at, RaceGame.PLAIN[h], new Vector3f(START_X, TOP + 0.04f, laneZ(h)), new Vector3f(0.12f, 0.08f, 0.07f));
            numbers[h] = text(plugin, at(w, START_X, TOP + 0.12f, laneZ(h)), 0.25f);
            numbers[h].text(MiniText.of(RaceGame.COLOURS[h] + "<b>" + (h + 1)));
            numbers[h].setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            numbers[h].setTeleportDuration(2);
            plugin.looks().plainOnly(numbers[h]);
        }
        return clickable(plugin, at(w, BELL.x, TOP - 0.02f, BELL.z), 0.34f, 0.35f);
    }

    @Override
    protected void clearedParts() {
        java.util.Arrays.fill(horses, null);
        java.util.Arrays.fill(plainHorses, null);
        java.util.Arrays.fill(numbers, null);
    }

    /** A horse in its lane, {@code along} of the way from the start (0) to the finish (1). */
    private Transformation horseTransform(int h, float along) {
        float x = START_X + (FINISH_X - START_X) * along;
        Vector3f c = new Vector3f(x, TOP + 0.5f * HORSE, laneZ(h)).rotate(turn());
        // The model's nose points the other way: turn it to face the finish.
        return new Transformation(c, new Quaternionf(turn()).rotateY((float) Math.PI), new Vector3f(HORSE), new Quaternionf());
    }

    private void moveHorses(HorseRace.Result r, float t, long seed, int ticks) {
        for (int h = 0; h < HorseRace.HORSES; h++) {
            float along = r == null ? 0 : RaceGame.progress(r, h, t, seed);
            // A gallop: one bound every 6 ticks while running, fading out as they pull up past the line.
            float running = r == null ? 0 : Math.max(0, 1 - (along - 1) / RaceGame.RUN_OUT * 1.2f);
            if (along < 1) running = along > 0 ? 1 : 0;
            float hop = 0.02f * running * (float) Math.abs(Math.sin(Math.PI * t * RACE_TICKS / 6 + h * 1.3));
            if (horses[h] != null && horses[h].isValid()) {
                Transformation tr = horseTransform(h, along);
                horses[h].setInterpolationDelay(0);
                horses[h].setInterpolationDuration(ticks);
                horses[h].setTransformation(new Transformation(new Vector3f(tr.getTranslation()).add(0, hop, 0), tr.getLeftRotation(), tr.getScale(),
                        tr.getRightRotation()));
            }
            float x = START_X + (FINISH_X - START_X) * along;
            if (plainHorses[h] != null && plainHorses[h].isValid()) {
                plainHorses[h].setInterpolationDelay(0);
                plainHorses[h].setInterpolationDuration(ticks);
                plainHorses[h].setTransformation(box(new Vector3f(x, TOP + 0.04f + hop, laneZ(h)), new Vector3f(0.12f, 0.08f, 0.07f), null, 0));
            }
            if (numbers[h] != null && numbers[h].isValid()) numbers[h].teleport(at(numbers[h].getWorld(), x, TOP + 0.12f, laneZ(h)));
        }
    }

    @Override
    protected int play(HorseRace.Result r) {
        World w = label.getWorld();
        long seed = ThreadLocalRandom.current().nextLong();
        moveHorses(null, 0, seed, 1);
        w.playSound(at(w, BELL.x, TOP + 0.2f, BELL.z), Sound.BLOCK_BELL_USE, 1f, 1.0f);
        int step = 2;
        for (int tick = step; tick <= RACE_TICKS; tick += step) {
            float t = (float) tick / RACE_TICKS;
            int k = tick;
            Roulette.later(plugin, () -> {
                if (!spawned()) return;
                moveHorses(r, t, seed, step);
                if (k % 6 == 0 && t < RaceGame.finishTime(HorseRace.HORSES - 1)) w.playSound(at(w, 0, TOP, laneZ(2)), Sound.ENTITY_HORSE_GALLOP, 0.5f, 1.3f);
                if (dealer != null) dealer.look(START_X + (FINISH_X - START_X) * RaceGame.progress(r, r.winner(), t, seed), laneZ(2));
            }, 10 + tick);
        }
        Roulette.later(plugin, () -> {
            if (spawned()) w.playSound(at(w, FINISH_X, TOP + 0.2f, laneZ(2)), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.4f);
        }, 10 + (long) Math.ceil(RACE_TICKS * RaceGame.finishTime(0)));
        return 10 + RACE_TICKS + 10;
    }

    @Override
    protected void clearShown() {
        super.clearShown();
        // Back to the start for the next race.
        if (spawned()) moveHorses(null, 0, 0, 6);
    }

    @Override
    protected SharedBoard<HorseRace.Bet, HorseRace.Result> board(Player p, Book<HorseRace.Bet, HorseRace.Result> book, Supplier<Component> status,
            Runnable ready) {
        return new RaceBoard(plugin, p, book, status, ready);
    }

    @Override
    protected Vector3f dealerFeet() {
        return new Vector3f(0, 0, -1.45f);
    }

    @Override
    protected Vector3f mainSpot() {
        return BELL;
    }

    @Override
    protected Vector3f labelSpot() {
        return new Vector3f(0, TOP + 1.05f, Z0 - 0.05f);
    }

    @Override
    protected String shortResult(HorseRace.Result r) {
        int h = r.winner();
        return RaceGame.COLOURS[h] + "<b>" + sign(plugin, "sign.race.wins", "horse", (h + 1) + " " + sign(plugin, "race.horse." + (h + 1))) + "</b> "
                + sign(plugin, "sign.pays", "odds", HorseRace.ODDS[h] + ":1");
    }

    @Override
    protected String mainName() {
        return "bell";
    }

    @Override
    protected String historyMark(HorseRace.Result r) {
        int h = r.winner();
        return RaceGame.COLOURS[h] + sign(plugin, "sign.history.horse", "n", h + 1) + "</" + RaceGame.COLOURS[h].substring(1);
    }

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-HALF_X, Z0, HALF_X, Z1, 0, 1));
    }
}
