package sh.aki.luckycasino.paper;

import org.bukkit.entity.Player;
import sh.aki.luckycasino.core.sicbo.Dice;
import sh.aki.luckycasino.core.sicbo.SicBoBet;

/** Sic bo: three dice shaken under a cover. */
final class SicBoGame extends SharedGame<SicBoBet, Dice> {
    /** Die faces as characters. */
    static final String[] FACES = {"", "⚀", "⚁", "⚂", "⚃", "⚄", "⚅"};

    SicBoGame(LuckyCasinoPlugin plugin) {
        super(plugin);
    }

    @Override
    String id() {
        return "sicbo";
    }

    @Override
    Settings.TableGameSettings settings() {
        return plugin.settings().sicbo();
    }

    @Override
    Dice draw() {
        return Dice.roll(random);
    }

    @Override
    String describe(Player p, Dice d) {
        String kind = d.triple() ? plugin.lang().raw(p, "sicbo.triple")
                : plugin.lang().raw(p, d.total() <= 10 ? "sicbo.bet.small" : "sicbo.bet.big");
        return "<white><b>" + d.a() + " " + d.b() + " " + d.c() + "</b></white> <gray>(" + d.total() + ", " + kind + ")</gray>";
    }

    @Override
    String name(Player p, SicBoBet bet) {
        Lang lang = plugin.lang();
        return switch (bet.type()) {
            case TOTAL -> lang.raw(p, "sicbo.bet.total").replace("<n>", Integer.toString(bet.a()));
            case TRIPLE -> lang.raw(p, "sicbo.bet.triple").replace("<n>", Integer.toString(bet.a()));
            case DOUBLE -> lang.raw(p, "sicbo.bet.double").replace("<n>", Integer.toString(bet.a()));
            case SINGLE -> lang.raw(p, "sicbo.bet.single").replace("<n>", Integer.toString(bet.a()));
            case COMBINATION -> lang.raw(p, "sicbo.bet.combination").replace("<a>", Integer.toString(bet.a())).replace("<b>", Integer.toString(bet.b()));
            default -> lang.raw(p, "sicbo.bet." + bet.id());
        };
    }

    @Override
    String pays(SicBoBet bet) {
        if (bet.type() == SicBoBet.Type.SINGLE) return "1:1 / 2:1 / 3:1";
        return bet.pays(new Dice(1, 1, 1)) + ":1";
    }
}
