package sh.aki.luckycasino.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ProgressiveTest {
    @Test
    void startsAtTheSeed() {
        assertEquals(10_000, new Progressive(0.01, 10_000, 0).pool());
        assertEquals(12_345, new Progressive(0.01, 10_000, 1_234_500).pool());
    }

    @Test
    void smallSharesAddUp() {
        Progressive p = new Progressive(0.01, 0, 0);
        for (int i = 0; i < 10; i++) p.contribute(10); // 0.1 each
        assertEquals(1, p.pool());
        assertEquals(100, p.poolHundredths());
    }

    @Test
    void biggestBetTakesItAllAndThePoolGoesBackToTheSeed() {
        Progressive p = new Progressive(0.01, 10_000, 2_000_000);
        assertEquals(20_000, p.win(1000, 1000));
        assertEquals(10_000, p.pool());
    }

    @Test
    void smallerBetTakesItsShare() {
        Progressive p = new Progressive(0.01, 10_000, 4_000_000);
        assertEquals(4_000, p.win(100, 1000));
        assertEquals(36_000, p.pool());
    }

    @Test
    void neverBelowTheSeed() {
        Progressive p = new Progressive(0.01, 10_000, 1_050_000);
        assertEquals(5_250, p.win(500, 1000));
        assertEquals(10_000, p.pool());
    }

    @Test
    void refusesNonsense() {
        assertThrows(IllegalArgumentException.class, () -> new Progressive(1.5, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Progressive(0.01, -1, 0));
        assertEquals(0, new Progressive(0.01, 0, 0).win(0, 100));
    }

    @Test
    void unpaidJackpotRemainsReservedAcrossRestartAndCompensation() {
        Progressive pool = new Progressive(0.01, 0, 2_000_000);
        long ordinary = 500;
        long owed = ordinary + pool.win(50, 100);
        assertEquals(10_500, owed);
        Progressive loaded = new Progressive(0.01, 0, pool.poolHundredths());
        long nextWin = loaded.win(100, 100);
        assertEquals(10_000, nextWin);
        assertEquals(20_000, owed - ordinary + nextWin);
    }
}
