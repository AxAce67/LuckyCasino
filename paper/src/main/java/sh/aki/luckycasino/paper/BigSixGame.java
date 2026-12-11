package sh.aki.luckycasino.paper;

import org.bukkit.entity.Player;
import sh.aki.luckycasino.core.bigsix.BigSix;

/** The big six wheel. The outcome is the segment the clapper stops on. */
final class BigSixGame extends SharedGame<BigSix.Segment, BigSix.Segment> {
    /** The last spin's place on the wheel, for tables that turn to it. */
    int lastIndex;

    BigSixGame(LuckyCasinoPlugin plugin) {
        super(plugin);
    }

    @Override
    String id() {
        return "bigsix";
    }

    @Override
    Settings.TableGameSettings settings() {
        return plugin.settings().bigsix();
    }

    @Override
    BigSix.Segment draw() {
        lastIndex = BigSix.spin(random);
        return BigSix.WHEEL.get(lastIndex);
    }

    @Override
    String describe(Player p, BigSix.Segment s) {
        return colour(s) + "<b>" + plugin.lang().raw(p, "bigsix.bet." + s.id()) + "</b>";
    }

    static String colour(BigSix.Segment s) {
        return switch (s) {
            case ONE -> "<yellow>";
            case TWO -> "<aqua>";
            case FIVE -> "<light_purple>";
            case TEN -> "<green>";
            case TWENTY -> "<gold>";
            case JOKER -> "<red>";
            case LOGO -> "<white>";
        };
    }

    @Override
    String pays(BigSix.Segment bet) {
        return bet.pays + ":1";
    }
}
