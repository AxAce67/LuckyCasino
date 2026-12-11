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
    CrapsBet adjust(Book<CrapsBet, Craps.Roll> book, java.util.UUID player, CrapsBet bet) {
        // Once the point is on, more chips behind your pass or don't pass bet are odds.
        int point = point(book);
        if (point == 0) return bet;
        var mine = book.of(player);
        if (bet.type() == CrapsBet.Type.PASS && mine.containsKey(bet)) return new CrapsBet(CrapsBet.Type.PASS_ODDS, point);
        if (bet.type() == CrapsBet.Type.DONT_PASS && mine.containsKey(bet)) return new CrapsBet(CrapsBet.Type.DONT_PASS_ODDS, point);
        return bet;
    }

    @Override
    String refuse(Book<CrapsBet, Craps.Roll> book, java.util.UUID player, CrapsBet bet, long amount) {
        // Nothing riding on the point: start again from a come-out roll.
        if (book.empty()) points.remove(book);
        int point = point(book);
        var mine = book.of(player);
        return switch (bet.type()) {
            case PASS, DONT_PASS -> point != 0 ? "craps.line-closed" : null;
            case COME, DONT_COME -> bet.number() != 0 ? "game.locked" : point == 0 ? "craps.come-closed" : null;
            case PASS_ODDS, DONT_PASS_ODDS -> {
                CrapsBet line = CrapsBet.of(bet.type() == CrapsBet.Type.PASS_ODDS ? CrapsBet.Type.PASS : CrapsBet.Type.DONT_PASS);
                Long flat = mine.get(line);
                if (point == 0 || bet.number() != point || flat == null) yield "craps.odds-needs-line";
                long now = mine.getOrDefault(bet, 0L);
                yield now + amount > CrapsBet.maxOdds(bet.type(), point, flat) ? "craps.odds-max" : null;
            }
            default -> null;
        };
    }

    @Override
    CrapsBet carry(CrapsBet bet, Craps.Roll r) {
        return bet.after(r);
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
