package sh.aki.luckycasino.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RankingTest {
    private static Ranking.Entry e(String name, long bet, long paid, long best) {
        return new Ranking.Entry(UUID.nameUUIDFromBytes(name.getBytes()), name, bet, paid, 1, best);
    }

    @Test
    void roundsAddUp() {
        Ranking.Entry x = new Ranking.Entry(UUID.randomUUID(), "x", 0, 0, 0, 0).plus(100, 0).plus(10, 360).plus(50, 100);
        assertEquals(160, x.bet());
        assertEquals(460, x.paid());
        assertEquals(300, x.net());
        assertEquals(3, x.plays());
        assertEquals(350, x.best());
    }

    @Test
    void topByNetThenName() {
        List<Ranking.Entry> all = List.of(e("Cara", 100, 50, 0), e("abe", 100, 300, 200), e("Bob", 100, 300, 150),
                new Ranking.Entry(UUID.randomUUID(), "Idle", 0, 0, 0, 0));
        assertEquals(List.of("abe", "Bob", "Cara"), Ranking.top(all, Ranking.By.NET, 10).stream().map(Ranking.Entry::name).toList());
        assertEquals(List.of("abe"), Ranking.top(all, Ranking.By.NET, 1).stream().map(Ranking.Entry::name).toList());
    }

    @Test
    void topByBestLeavesOutPlayersWhoNeverWon() {
        List<Ranking.Entry> all = List.of(e("Cara", 100, 50, 0), e("abe", 100, 300, 200), e("Bob", 100, 300, 250));
        assertEquals(List.of("Bob", "abe"), Ranking.top(all, Ranking.By.BEST, 10).stream().map(Ranking.Entry::name).toList());
    }

    @Test
    void isoWeeks() {
        assertEquals("2026-W50", Ranking.week(LocalDate.of(2026, 12, 11)));
        assertEquals("2026-W50", Ranking.week(LocalDate.of(2026, 12, 7)));   // Monday
        assertEquals("2026-W51", Ranking.week(LocalDate.of(2026, 12, 14)));
        assertEquals("2026-W53", Ranking.week(LocalDate.of(2027, 1, 1)));    // still 2026's last week
    }

    @org.junit.jupiter.api.Test
    void readsLegacyWeekDigits() {
        org.junit.jupiter.api.Assertions.assertEquals("2026-W53", Ranking.normalizedWeek("2026-W٥٣"));
    }
}
