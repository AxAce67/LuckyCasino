package sh.aki.luckycasino.core.bigsix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BigSixTest {
    @Test
    void wheelHasFiftyFourSegments() {
        assertEquals(54, BigSix.WHEEL.size());
        assertEquals(BigSix.Segment.JOKER, BigSix.WHEEL.get(0));
        assertEquals(BigSix.Segment.LOGO, BigSix.WHEEL.get(27));
        for (BigSix.Segment s : BigSix.Segment.values()) {
            assertEquals(s.count, BigSix.WHEEL.stream().filter(x -> x == s).count(), s.name());
        }
    }

    @Test
    void everyBetLosesALittle() {
        for (BigSix.Segment bet : BigSix.Segment.values()) {
            long back = 0;
            for (BigSix.Segment s : BigSix.WHEEL) back += bet.payout(1, s);
            double r = back / 54.0;
            assertTrue(r < 1 && r > 0.75, bet + " returns " + r);
        }
    }
}
