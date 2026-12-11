package sh.aki.luckycasino.core.baccarat;

import java.util.ArrayList;
import java.util.List;
import sh.aki.luckycasino.core.blackjack.Card;
import sh.aki.luckycasino.core.blackjack.Shoe;

/** Punto banco: the cards are drawn by fixed rules, players only choose what to bet on. */
public final class Baccarat {
    private Baccarat() {}

    public enum Winner { PLAYER, BANKER, TIE }

    /** Tens and faces count nothing, aces one. */
    public static int value(Card c) {
        return c.rank() >= 10 ? 0 : c.rank();
    }

    /** A hand counts the last digit of its total. */
    public static int points(List<Card> hand) {
        int sum = 0;
        for (Card c : hand) sum += value(c);
        return sum % 10;
    }

    /** One coup: the cards in the order they were dealt to each side. */
    public record Coup(List<Card> player, List<Card> banker) {
        public Coup {
            player = List.copyOf(player);
            banker = List.copyOf(banker);
        }

        public int playerPoints() {
            return points(player);
        }

        public int bankerPoints() {
            return points(banker);
        }

        public Winner winner() {
            int p = playerPoints(), b = bankerPoints();
            return p > b ? Winner.PLAYER : b > p ? Winner.BANKER : Winner.TIE;
        }

        /** The first two cards of a side are the same rank. */
        public boolean playerPair() {
            return player.get(0).rank() == player.get(1).rank();
        }

        public boolean bankerPair() {
            return banker.get(0).rank() == banker.get(1).rank();
        }
    }

    /** Deals a coup from the shoe: player, banker, player, banker, then the third cards by the tableau. */
    public static Coup deal(Shoe shoe) {
        List<Card> player = new ArrayList<>(), banker = new ArrayList<>();
        player.add(shoe.draw());
        banker.add(shoe.draw());
        player.add(shoe.draw());
        banker.add(shoe.draw());
        int p = points(player), b = points(banker);
        if (p >= 8 || b >= 8) return new Coup(player, banker); // a natural: nobody draws
        Card third = null;
        if (p <= 5) {
            third = shoe.draw();
            player.add(third);
        }
        if (bankerDraws(b, third == null ? -1 : value(third))) banker.add(shoe.draw());
        return new Coup(player, banker);
    }

    /**
     * Whether the banker draws on {@code banker} points, given the player's third card's value
     * ({@code -1} when the player stood).
     */
    public static boolean bankerDraws(int banker, int third) {
        if (third < 0) return banker <= 5;
        return switch (banker) {
            case 0, 1, 2 -> true;
            case 3 -> third != 8;
            case 4 -> third >= 2 && third <= 7;
            case 5 -> third >= 4 && third <= 7;
            case 6 -> third == 6 || third == 7;
            default -> false;
        };
    }
}
