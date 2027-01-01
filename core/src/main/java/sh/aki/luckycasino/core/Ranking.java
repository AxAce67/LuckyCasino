package sh.aki.luckycasino.core;

import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Leaderboards from each player's totals: who won most, this week or ever, and the biggest single wins. */
public final class Ranking {
    private Ranking() {}

    /** One player's totals over some period. {@code best}: the most won in one round, bets taken off. */
    public record Entry(UUID id, String name, long bet, long paid, long plays, long best) {
        public long net() {
            return paid - bet;
        }

        /** These totals with one more round added. */
        public Entry plus(long roundBet, long roundPaid) {
            return new Entry(id, name, Math.addExact(bet, roundBet), Math.addExact(paid, roundPaid), plays + 1,
                    Math.max(best, roundPaid - roundBet));
        }
    }

    public enum By { NET, BEST }

    /** The top {@code n}, biggest first; players who never played are left out, and ties go to the name. */
    public static List<Entry> top(List<Entry> all, By by, int n) {
        Comparator<Entry> c = by == By.NET ? Comparator.comparingLong(Entry::net) : Comparator.comparingLong(Entry::best);
        return all.stream().filter(e -> e.plays() > 0 && (by == By.NET || e.best() > 0))
                .sorted(c.reversed().thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER)).limit(n).toList();
    }

    /** The week a day falls in, as "2026-W50" (ISO weeks start on Monday). */
    public static String week(LocalDate day) {
        return day.get(IsoFields.WEEK_BASED_YEAR) + "-W" + String.format(java.util.Locale.ROOT, "%02d", day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
    }

    /** Older saves used JVM-local digits for the week number. */
    public static String normalizedWeek(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder();
        value.codePoints().forEach(c -> {
            int digit = Character.digit(c, 10);
            out.appendCodePoint(digit < 0 ? c : '0' + digit);
        });
        return out.toString();
    }
}
