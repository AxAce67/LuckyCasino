package sh.aki.luckycasino.core.race;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class HorseRaceTest {
    @Test
    void everyHorseKeepsTheSameEdge() {
        double sum = 0;
        for (int h = 0; h < HorseRace.HORSES; h++) {
            sum += HorseRace.chance(h);
            assertEquals(1 - HorseRace.edge(), HorseRace.chance(h) * (HorseRace.ODDS[h] + 1), 1e-12);
        }
        assertEquals(1, sum, 1e-12);
        assertEquals(0.0698, HorseRace.edge(), 0.0001);
    }

    @Test
    void racesFinishEveryHorseOnceAndWinAsOften() {
        SplittableRandom r = new SplittableRandom(7);
        int n = 200_000;
        int[] wins = new int[HorseRace.HORSES];
        for (int i = 0; i < n; i++) {
            HorseRace.Result res = HorseRace.run(r);
            int[] sorted = res.order().clone();
            Arrays.sort(sorted);
            assertEquals("[0, 1, 2, 3, 4]", Arrays.toString(sorted));
            wins[res.winner()]++;
        }
        for (int h = 0; h < HorseRace.HORSES; h++) {
            assertEquals(HorseRace.chance(h), (double) wins[h] / n, 0.004, "horse " + h);
        }
    }

    @Test
    void winBetsPayTheirOdds() {
        HorseRace.Result res = new HorseRace.Result(new int[] {4, 0, 1, 2, 3});
        assertEquals(80, new HorseRace.Bet(4).payout(10, res));
        assertEquals(0, new HorseRace.Bet(0).payout(10, res));
        assertEquals(1, res.place(0));
        assertTrue(new HorseRace.Bet(2).id().equals("horse-3"));
    }
}
