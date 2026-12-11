package sh.aki.luckycasino.paper;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import sh.aki.luckycasino.core.race.HorseRace;

/** Horse racing: five horses at fixed odds, everyone betting on the same race. */
final class RaceGame extends SharedGame<HorseRace.Bet, HorseRace.Result> {
    static final String[] COLOURS = {"<red>", "<aqua>", "<yellow>", "<green>", "<light_purple>"};
    static final Material[] PLAIN = {Material.RED_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.YELLOW_CONCRETE, Material.LIME_CONCRETE,
            Material.MAGENTA_CONCRETE};

    RaceGame(LuckyCasinoPlugin plugin) {
        super(plugin);
    }

    @Override
    String id() {
        return "race";
    }

    @Override
    Settings.TableGameSettings settings() {
        return plugin.settings().race();
    }

    @Override
    HorseRace.Result draw() {
        return HorseRace.run(random);
    }

    String horse(Player p, int h) {
        return COLOURS[h] + (h + 1) + " " + plugin.lang().raw(p, "race.horse." + (h + 1)) + "</" + COLOURS[h].substring(1);
    }

    @Override
    String name(Player p, HorseRace.Bet bet) {
        return (bet.horse() + 1) + " " + plugin.lang().raw(p, "race.horse." + (bet.horse() + 1));
    }

    @Override
    String describe(Player p, HorseRace.Result r) {
        return plugin.lang().raw(p, "race.won").replace("<horse>", "<b>" + horse(p, r.winner()) + "</b>");
    }

    @Override
    String pays(HorseRace.Bet bet) {
        return HorseRace.ODDS[bet.horse()] + ":1";
    }

    /** When each place crosses the line, as a share of the race's time: the winner first, the last by 96%. */
    static float finishTime(int place) {
        return 0.80f + 0.04f * place;
    }

    /**
     * How far along the track a horse is at {@code t} (0 to 1 of the race's time): 0 at the start, 1 on the line.
     * Each crosses in the order of the result; on the way they surge and fade a little, never going backwards;
     * past the line they ease to a stop a little further on.
     */
    static float progress(HorseRace.Result r, int horse, float t, long seed) {
        float finish = finishTime(r.place(horse));
        if (t >= finish) {
            return 1 + RUN_OUT * (1 - (float) Math.exp(-(t - finish) / 0.035));
        }
        float u = t / finish;
        double phase = ((seed >>> (horse * 8)) & 0xff) / 255.0 * Math.PI * 2;
        // Speed builds from the gate, then the surges: zero at the start and on the line, small enough never to
        // make a horse go back.
        double start = u - 0.08 * Math.sin(Math.PI * u);
        double surge = 0.045 * Math.sin(2 * Math.PI * u + phase) * Math.sin(Math.PI * u);
        // How each runs its race: the winner comes from behind, one of the beaten horses goes out in front and
        // fades, so the lead changes in the straight. u(1-u)^2 is zero at both ends, so the order on the line holds.
        double shape = u * (1 - u) * (1 - u);
        return (float) Math.max(0, Math.min(1, start + surge + style(r, horse, seed) * shape));
    }

    /** Below zero comes from behind, above zero leads early. */
    static double style(HorseRace.Result r, int horse, long seed) {
        int place = r.place(horse);
        if (place == 0) return -0.5;
        int leader = 1 + (int) Math.floorMod(seed >>> 52, (long) (HorseRace.HORSES - 1));
        if (place == leader) return 0.6;
        return (((seed >>> (horse * 8 + 4)) & 0xff) / 255.0 - 0.5) * 0.5;
    }

    /** How far past the line the horses pull up, as a share of the track. */
    static final float RUN_OUT = 0.06f;
}
