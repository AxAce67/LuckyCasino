package sh.aki.luckycasino.core.sicbo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SicBoTest {
    @Test
    void fiftyTwoBets() {
        assertEquals(52, SicBoBet.all().size());
    }

    @Test
    void tripleLosesSmallAndBig() {
        Dice t = new Dice(3, 3, 3);
        assertEquals(0, SicBoBet.of(SicBoBet.Type.SMALL).payout(10, t));
        assertEquals(0, SicBoBet.of(SicBoBet.Type.ODD).payout(10, t));
        assertEquals(310, SicBoBet.of(SicBoBet.Type.ANY_TRIPLE).payout(10, t));
        assertEquals(1810, SicBoBet.of(SicBoBet.Type.TRIPLE, 3).payout(10, t));
        assertEquals(40, SicBoBet.of(SicBoBet.Type.SINGLE, 3).payout(10, t));
        assertEquals(110, SicBoBet.of(SicBoBet.Type.DOUBLE, 3).payout(10, t));
    }

    @Test
    void combinationsAndTotals() {
        Dice d = new Dice(2, 5, 2);
        assertEquals(60, SicBoBet.combination(5, 2).payout(10, d));
        assertEquals(0, SicBoBet.combination(1, 2).payout(10, d));
        assertEquals(70, SicBoBet.of(SicBoBet.Type.TOTAL, 9).payout(10, d));
        assertEquals(20, SicBoBet.of(SicBoBet.Type.SMALL).payout(10, d));
        assertEquals(30, SicBoBet.of(SicBoBet.Type.SINGLE, 2).payout(10, d));
    }

    /** Every bet returns less than it takes, but not by much (Macau pays: 84% to 97%). */
    @Test
    void returnsOverAllRolls() {
        for (SicBoBet b : SicBoBet.all()) {
            long back = 0;
            for (int x = 1; x <= 6; x++) for (int y = 1; y <= 6; y++) for (int z = 1; z <= 6; z++) back += b.payout(1, new Dice(x, y, z));
            double r = back / 216.0;
            assertTrue(r < 1 && r > 0.8, b.id() + " returns " + r);
        }
    }
}
