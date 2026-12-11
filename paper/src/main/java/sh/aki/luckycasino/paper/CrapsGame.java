package sh.aki.luckycasino.paper;

import java.util.Map;
import java.util.WeakHashMap;
import org.bukkit.entity.Player;
import sh.aki.luckycasino.core.craps.Craps;
import sh.aki.luckycasino.core.craps.CrapsBet;

/** Craps: two dice, and a point kept for each table and menu between rolls. */
final class CrapsGame extends SharedGame<CrapsBet, Craps.Roll> {
    private final Map<Book<CrapsBet, Craps.Roll>, Integer> points = new WeakHashMap<>();

    CrapsGame(LuckyCasinoPlugin plugin) {
        super(plugin);
    }

    @Override
    String id() {
        return "craps";
    }

    @Override
    Settings.TableGameSettings settings() {
        return plugin.settings().craps();
    }

    /** The point at a table or menu, 0 when off. */
    int point(Book<CrapsBet, Craps.Roll> book) {
        return points.getOrDefault(book, 0);
    }

    @Override
    Craps.Roll draw() {
        return Craps.roll(random, 0);
    }

    @Override
    Craps.Roll draw(Book<CrapsBet, Craps.Roll> book) {
        Craps.Roll r = Craps.roll(random, point(book));
        points.put(book, r.nextPoint());
        return r;
    }

    @Override
    String refuse(Book<CrapsBet, Craps.Roll> book, CrapsBet bet) {
        // Nothing riding on the point: start again from a come-out roll.
        if (book.empty()) points.remove(book);
        boolean line = bet.type() == CrapsBet.Type.PASS || bet.type() == CrapsBet.Type.DONT_PASS;
        return line && point(book) != 0 ? "craps.line-closed" : null;
    }

    @Override
    String describe(Player p, Craps.Roll r) {
        Lang lang = plugin.lang();
        int t = r.total();
        String what;
        if (r.comeOut()) {
            what = t == 7 || t == 11 ? lang.raw(p, "craps.roll.natural") : t == 2 || t == 3 || t == 12 ? lang.raw(p, "craps.roll.craps")
                    : lang.raw(p, "craps.roll.point-set").replace("<n>", Integer.toString(t));
        } else {
            what = t == r.point() ? lang.raw(p, "craps.roll.point-made") : t == 7 ? lang.raw(p, "craps.roll.seven-out")
                    : lang.raw(p, "craps.roll.point").replace("<n>", Integer.toString(r.point()));
        }
        return "<white><b>" + SicBoGame.FACES[r.a()] + " " + SicBoGame.FACES[r.b()] + " " + t + (r.hard() && t % 2 == 0 && t > 2 && t < 12 ? " " + lang.raw(p, "craps.roll.hard") : "")
                + "</b></white> <gray>(" + what + ")</gray>";
    }

    @Override
    String name(Player p, CrapsBet bet) {
        String key = "craps.bet." + bet.type().name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
        return plugin.lang().raw(p, key).replace("<n>", Integer.toString(bet.number()));
    }

    @Override
    String pays(CrapsBet bet) {
        return bet.type() == CrapsBet.Type.FIELD ? "1:1 / 2:1 / 3:1" : bet.pays();
    }
}
