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

    /**
     * How far along the track a horse is at {@code t} (0 to 1 of the race's time), 0 to 1. Each finishes in the
     * order of the result, the winner at 85% of the time; on the way they surge and fade a little.
     */
    static float progress(HorseRace.Result r, int horse, float t, long seed) {
        int place = r.place(horse);
        float finish = 0.85f + 0.045f * place;
        float base = Math.min(1, t / finish);
        double phase = ((seed >>> (horse * 8)) & 0xff) / 255.0 * Math.PI * 2;
        float wobble = (float) (0.04 * Math.sin(Math.PI * 3 * t + phase) * (1 - base) * base * 4);
        return Math.max(0, Math.min(base >= 1 ? 1 : 0.995f, base + wobble));
    }
}
