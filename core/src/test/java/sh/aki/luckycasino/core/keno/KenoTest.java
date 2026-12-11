package sh.aki.luckycasino.core.keno;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class KenoTest {
    @Test
    void everyPickCountReturnsAboutNinetyPercent() {
        for (int picks = 1; picks <= Keno.MAX_PICKS; picks++) {
            double r = Keno.returned(picks);
            assertTrue(r > 0.87 && r < 0.91, picks + " picks returns " + r);
            double sum = 0;
            for (int h = 0; h <= picks; h++) sum += Keno.chance(picks, h);
            assertEquals(1, sum, 1e-9);
        }
    }

    @Test
    void drawsTenDifferentNumbers() {
        SplittableRandom r = new SplittableRandom(3);
        int[] seen = new int[Keno.NUMBERS + 1];
        for (int i = 0; i < 20_000; i++) {
            int[] d = Keno.draw(r);
            assertEquals(Keno.DRAWN, d.length);
            Set<Integer> s = new HashSet<>();
            for (int n : d) {
                assertTrue(n >= 1 && n <= Keno.NUMBERS);
                s.add(n);
                seen[n]++;
            }
            assertEquals(Keno.DRAWN, s.size());
        }
        for (int n = 1; n <= Keno.NUMBERS; n++) assertEquals(5000, seen[n], 300, "number " + n); // 20,000 draws of 20 of 80
    }

    @Test
    void simulatedReturnMatches() {
        SplittableRandom r = new SplittableRandom(11);
        List<Integer> picks = List.of(3, 7, 12, 25);
        long bet = 0, back = 0;
        for (int i = 0; i < 400_000; i++) {
            bet += 10;
            back += Keno.payout(10, 4, Keno.hits(picks, Keno.draw(r)));
        }
        assertEquals(Keno.returned(4), (double) back / bet, 0.01);
    }

    @Test
    void payoutRoundsDown() {
        assertEquals(36, Keno.payout(10, 1, 1));
        assertEquals(3, Keno.payout(1, 1, 1));
        assertEquals(0, Keno.payout(10, 1, 0));
        assertEquals(30, Keno.payout(10, 10, 0));
    }
}
