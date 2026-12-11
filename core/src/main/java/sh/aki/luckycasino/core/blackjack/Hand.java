package sh.aki.luckycasino.core.blackjack;

import java.util.ArrayList;
import java.util.List;

/** One blackjack hand: its cards, its bet, and whether it was doubled or split. Totals count one ace as 11 when that does not bust. */
public final class Hand {
    final List<Card> cards = new ArrayList<>();
    long bet;
    boolean doubled;
    boolean fromSplit;
    boolean splitAces;
    boolean done;

    Hand(long bet) {
        this.bet = bet;
    }

    public List<Card> cards() {
        return List.copyOf(cards);
    }

    public long bet() {
        return bet;
    }

    public boolean doubled() {
        return doubled;
    }

    public boolean done() {
        return done;
    }

    /** Best total: one ace counts 11 when that does not bust. */
    public int total() {
        return total(cards);
    }

    public static int total(List<Card> cards) {
        int sum = 0;
        boolean ace = false;
        for (Card c : cards) {
            sum += c.points();
            if (c.rank() == 1) ace = true;
        }
        return ace && sum + 10 <= 21 ? sum + 10 : sum;
    }

    /** An ace is counted as 11. */
    public boolean soft() {
        int sum = 0;
        boolean ace = false;
        for (Card c : cards) {
            sum += c.points();
            if (c.rank() == 1) ace = true;
        }
        return ace && sum + 10 <= 21;
    }

    public boolean blackjack() {
        return cards.size() == 2 && total() == 21 && !fromSplit;
    }

    public boolean bust() {
        return total() > 21;
    }

    @Override
    public String toString() {
        return cards + "=" + total();
    }
}
