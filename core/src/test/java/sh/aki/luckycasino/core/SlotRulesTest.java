package sh.aki.luckycasino.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class SlotRulesTest {
    // Same as the default config.yml.
    static final SlotRules DEFAULT = new SlotRules(List.of(
            strip("seven lemon grape cherry lemon bell grape lemon bar cherry lemon grape bell lemon grape cherry lemon bell bar grape lemon bell"),
            strip("seven grape lemon cherry bell grape bar lemon grape cherry bell lemon grape bell lemon bar cherry grape bell lemon"),
            strip("seven lemon bell grape cherry lemon grape bar bell lemon grape cherry lemon bell grape bar lemon grape cherry bell lemon grape")),
            List.of(
                    SlotRules.Pay.parse("seven seven seven", 250, true),
                    SlotRules.Pay.parse("bar bar bar", 50, false),
                    SlotRules.Pay.parse("bell bell bell", 20, false),
                    SlotRules.Pay.parse("grape grape grape", 14, false),
                    SlotRules.Pay.parse("lemon lemon lemon", 10, false),
                    SlotRules.Pay.parse("cherry cherry cherry", 8, false),
                    SlotRules.Pay.parse("cherry cherry *", 4, false),
                    SlotRules.Pay.parse("cherry * *", 2, false)));

    static List<String> strip(String s) {
        return List.of(s.split(" "));
    }

    @Test
    void defaultReturnIsAboutNinetyFivePercent() {
        SlotRules.Odds odds = DEFAULT.odds();
        assertEquals(22L * 20 * 22, odds.combinations());
        assertEquals(0.9580578512396695, odds.returnRate(), 1e-12);
        assertEquals(0.18109504132231405, odds.hitRate(), 1e-12);
        assertEquals(1, odds.hits()[0]); // one seven per reel
    }

    @Test
    void firstMatchingPayWins() {
        assertEquals(8, DEFAULT.payFor(List.of("cherry", "cherry", "cherry")).multiplier());
        assertEquals(4, DEFAULT.payFor(List.of("cherry", "cherry", "bar")).multiplier());
        assertEquals(2, DEFAULT.payFor(List.of("cherry", "bar", "cherry")).multiplier());
        assertNull(DEFAULT.payFor(List.of("bar", "cherry", "cherry")));
    }

    @Test
    void eitherToken() {
        SlotRules.Pay any = SlotRules.Pay.parse("bar|seven bar|seven bar|seven", 10, false);
        assertTrue(any.matches(List.of("bar", "seven", "bar")));
        assertFalse(any.matches(List.of("bar", "seven", "bell")));
    }

    @Test
    void spinReadsTheMiddleLine() {
        SlotRules.Spin spin = DEFAULT.result(new int[] {0, 0, 0});
        assertEquals(List.of("seven", "seven", "seven"), spin.line());
        assertEquals(250, spin.multiplier());
        assertEquals("bell", DEFAULT.symbolAt(0, 0, -1));
        assertEquals("lemon", DEFAULT.symbolAt(0, 0, 1));
    }

    @Test
    void spinsMatchTheOddsOverManyTries() {
        SplittableRandom random = new SplittableRandom(1);
        long paid = 0;
        int n = 2_000_000;
        for (int i = 0; i < n; i++) paid += DEFAULT.spin(random).multiplier();
        assertEquals(0.958, (double) paid / n, 0.02);
    }

    @Test
    void rejectsBadTables() {
        assertThrows(IllegalArgumentException.class, () -> new SlotRules(List.of(), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new SlotRules(List.of(List.of("a")), List.of(SlotRules.Pay.parse("a a", 2, false))));
        assertThrows(IllegalArgumentException.class, () -> SlotRules.Pay.parse("a", 0, false));
    }
}
