package sh.aki.luckycasino.paper;

import sh.aki.luckycasino.core.SlotRules;

/**
 * Where each reel shows while it spins. The result is already decided: every reel moves one symbol
 * per tick and lands on its stop, the left one first.
 */
final class Reels {
    static final int FIRST_STOP = 20;
    static final int GAP = 8;

    private final SlotRules rules;
    private final int[] position;
    private final int[] left;

    Reels(SlotRules rules, int[] stops) {
        this.rules = rules;
        this.position = new int[stops.length];
        this.left = new int[stops.length];
        for (int i = 0; i < stops.length; i++) {
            left[i] = FIRST_STOP + GAP * i;
            position[i] = stops[i] + left[i];
        }
    }

    /** Moves every spinning reel down one symbol. Returns the bit of each reel that stopped on this tick. */
    int tick() {
        int stopped = 0;
        for (int i = 0; i < left.length; i++) {
            if (left[i] == 0) continue;
            position[i]--;
            if (--left[i] == 0) stopped |= 1 << i;
        }
        return stopped;
    }

    boolean done() {
        for (int l : left) if (l > 0) return false;
        return true;
    }

    boolean spinning(int reel) {
        return left[reel] > 0;
    }

    void finish() {
        while (!done()) tick();
    }

    /** Symbol in {@code row} (-1 top, 0 the line, 1 bottom) of {@code reel}. */
    String symbol(int reel, int row) {
        return rules.symbolAt(reel, position[reel], row);
    }

    int count() {
        return position.length;
    }
}
