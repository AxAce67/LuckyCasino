package sh.aki.luckycasino.core.blackjack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.random.RandomGenerator;

/** Several decks shuffled together. Reshuffled between rounds once the cut card is reached. */
public final class Shoe {
    private final List<Card> cards = new ArrayList<>();
    private final RandomGenerator random;
    private final int cut;
    private int next;

    public Shoe(int decks, double penetration, RandomGenerator random) {
        if (decks < 1 || decks > 8) throw new IllegalArgumentException("decks must be 1-8");
        if (penetration <= 0.1 || penetration >= 1) throw new IllegalArgumentException("penetration must be between 0.1 and 1");
        for (int d = 0; d < decks; d++) {
            for (Card.Suit s : Card.Suit.values()) {
                for (int r = 1; r <= 13; r++) cards.add(new Card(r, s));
            }
        }
        this.random = random;
        this.cut = (int) (cards.size() * penetration);
        shuffle();
    }

    /** A shoe dealt in exactly this order, never shuffled: for tests. */
    public static Shoe stacked(List<Card> order) {
        return new Shoe(order);
    }

    private Shoe(List<Card> order) {
        cards.addAll(order);
        random = null;
        cut = Integer.MAX_VALUE;
    }

    public void shuffle() {
        if (random == null) {
            next = 0;
            return;
        }
        Collections.shuffle(cards, random instanceof Random r ? r : Random.from(random));
        next = 0;
    }

    /** True once the cut card is reached: shuffle before the next round. */
    public boolean due() {
        return next >= cut;
    }

    public Card draw() {
        if (next >= cards.size()) shuffle(); // only with many players and many splits
        return cards.get(next++);
    }

    public int left() {
        return cards.size() - next;
    }
}
