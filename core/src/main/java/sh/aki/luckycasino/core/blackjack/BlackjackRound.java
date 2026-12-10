package sh.aki.luckycasino.core.blackjack;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * One round at a table: any number of seats against the dealer. Seats play in order, each hand in turn.
 * Everything that happens is also kept as a list of {@link Event}s, so a table can show it card by card.
 *
 * <p>Rules: the dealer peeks for blackjack under an ace or a ten; with one, the round ends at once
 * (blackjacks push, everything else loses). Doubling gets one card. Split aces get one card each, and
 * 21 on a split hand is not a blackjack.
 */
public final class BlackjackRound {
    public enum Action { HIT, STAND, DOUBLE, SPLIT }

    public enum Result { WIN, BLACKJACK, PUSH, LOSE }

    public sealed interface Event permits Dealt, Split, Revealed {}

    /** A card to a hand; seat -1 is the dealer. The dealer's second card comes face down. */
    public record Dealt(int seat, int hand, Card card, boolean faceDown) implements Event {}

    /** {@code seat}'s hand {@code from} was split; its second card now starts hand {@code to}. */
    public record Split(int seat, int from, int to, Card moved) implements Event {}

    /** The dealer's face-down card is turned over. */
    public record Revealed(Card card) implements Event {}

    /** What one hand got back: {@code payout} includes the returned bet (0 when lost). */
    public record Outcome(int seat, int hand, Result result, long bet, long payout) {}

    private final BlackjackRules rules;
    private final Shoe shoe;
    private final List<List<Hand>> seats = new ArrayList<>();
    private final Hand dealer = new Hand(0);
    private final List<Event> events = new ArrayList<>();
    private int seat;
    private int hand;
    private boolean revealed;
    private boolean dealerDone;

    public BlackjackRound(BlackjackRules rules, Shoe shoe, List<Long> bets) {
        if (bets.isEmpty()) throw new IllegalArgumentException("no seats");
        this.rules = rules;
        this.shoe = shoe;
        for (long bet : bets) {
            if (bet <= 0) throw new IllegalArgumentException("bet must be positive");
            List<Hand> hands = new ArrayList<>();
            hands.add(new Hand(bet));
            seats.add(hands);
        }
    }

    /** Two cards to every seat and the dealer, the usual way round. */
    public void deal() {
        if (!dealer.cards.isEmpty()) throw new IllegalStateException("already dealt");
        for (int round = 0; round < 2; round++) {
            for (int s = 0; s < seats.size(); s++) give(s, 0);
            Card c = shoe.draw();
            dealer.cards.add(c);
            events.add(new Dealt(-1, 0, c, round == 1));
        }
        for (List<Hand> hands : seats) {
            if (hands.getFirst().blackjack()) hands.getFirst().done = true;
        }
        int up = dealer.cards.getFirst().points();
        if ((up == 1 || up == 10) && dealer.blackjack()) {
            for (List<Hand> hands : seats) hands.getFirst().done = true;
            reveal();
            dealerDone = true;
        }
        seat = 0;
        hand = 0;
        advance();
    }

    private void give(int s, int h) {
        Card c = shoe.draw();
        seats.get(s).get(h).cards.add(c);
        events.add(new Dealt(s, h, c, false));
    }

    private void reveal() {
        if (revealed) return;
        revealed = true;
        events.add(new Revealed(dealer.cards.get(1)));
    }

    private void advance() {
        while (seat < seats.size()) {
            List<Hand> hands = seats.get(seat);
            while (hand < hands.size()) {
                if (!hands.get(hand).done) return;
                hand++;
            }
            seat++;
            hand = 0;
        }
    }

    /** All hands are played; the dealer goes next. */
    public boolean playersDone() {
        return seat >= seats.size();
    }

    public int seat() {
        return seat;
    }

    public int hand() {
        return hand;
    }

    public Hand current() {
        return playersDone() ? null : seats.get(seat).get(hand);
    }

    public Set<Action> allowed() {
        Hand h = current();
        if (h == null) return Set.of();
        Set<Action> out = EnumSet.of(Action.HIT, Action.STAND);
        if (h.cards.size() == 2 && (!h.fromSplit || rules.doubleAfterSplit())) out.add(Action.DOUBLE);
        if (h.cards.size() == 2 && h.cards.get(0).points() == h.cards.get(1).points()
                && seats.get(seat).size() < rules.maxHands()) out.add(Action.SPLIT);
        return out;
    }

    /** Extra money the action needs on top of what is already bet: the hand's bet for double and split. */
    public long cost(Action a) {
        Hand h = current();
        return h != null && (a == Action.DOUBLE || a == Action.SPLIT) ? h.bet : 0;
    }

    public void act(Action a) {
        if (!allowed().contains(a)) throw new IllegalStateException(a + " is not allowed now");
        Hand h = current();
        switch (a) {
            case HIT -> {
                give(seat, hand);
                if (h.total() >= 21) h.done = true;
            }
            case STAND -> h.done = true;
            case DOUBLE -> {
                h.bet *= 2;
                h.doubled = true;
                give(seat, hand);
                h.done = true;
            }
            case SPLIT -> {
                List<Hand> hands = seats.get(seat);
                Hand second = new Hand(h.bet);
                Card moved = h.cards.remove(1);
                second.cards.add(moved);
                boolean aces = moved.rank() == 1;
                h.fromSplit = second.fromSplit = true;
                h.splitAces = second.splitAces = aces;
                hands.add(hand + 1, second);
                events.add(new Split(seat, hand, hand + 1, moved));
                give(seat, hand);
                give(seat, hand + 1);
                for (Hand x : List.of(h, second)) {
                    if (aces || x.total() == 21) x.done = true;
                }
            }
        }
        advance();
    }

    /** Turns the hole card and draws to 17. The dealer does not draw when every hand is bust. */
    public void playDealer() {
        if (!playersDone()) throw new IllegalStateException("players still playing");
        if (dealerDone) return;
        dealerDone = true;
        reveal();
        boolean anyLive = seats.stream().flatMap(List::stream).anyMatch(h -> !h.bust() && !h.blackjack());
        if (!anyLive) return;
        while (dealer.total() < 17 || (dealer.total() == 17 && dealer.soft() && rules.dealerHitsSoft17())) {
            Card c = shoe.draw();
            dealer.cards.add(c);
            events.add(new Dealt(-1, 0, c, false));
        }
    }

    public List<Outcome> outcomes() {
        if (!dealerDone) throw new IllegalStateException("dealer has not played");
        List<Outcome> out = new ArrayList<>();
        boolean dealerBj = dealer.blackjack();
        int d = dealer.total();
        for (int s = 0; s < seats.size(); s++) {
            List<Hand> hands = seats.get(s);
            for (int i = 0; i < hands.size(); i++) {
                Hand h = hands.get(i);
                Result r;
                if (dealerBj) r = h.blackjack() ? Result.PUSH : Result.LOSE;
                else if (h.bust()) r = Result.LOSE;
                else if (h.blackjack()) r = Result.BLACKJACK;
                else if (d > 21 || h.total() > d) r = Result.WIN;
                else if (h.total() == d) r = Result.PUSH;
                else r = Result.LOSE;
                long payout = switch (r) {
                    case WIN -> h.bet * 2;
                    case BLACKJACK -> h.bet + rules.blackjackWin(h.bet);
                    case PUSH -> h.bet;
                    case LOSE -> 0;
                };
                out.add(new Outcome(s, i, r, h.bet, payout));
            }
        }
        return out;
    }

    /** Events since the last call. */
    public List<Event> drain() {
        List<Event> out = List.copyOf(events);
        events.clear();
        return out;
    }

    public Hand dealer() {
        return dealer;
    }

    public boolean holeShown() {
        return revealed;
    }

    public List<Hand> hands(int seat) {
        return List.copyOf(seats.get(seat));
    }

    public int seats() {
        return seats.size();
    }

    public BlackjackRules rules() {
        return rules;
    }
}
