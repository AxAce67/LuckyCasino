package sh.aki.luckycasino.core.blackjack;

/** A playing card. Rank 1 is the ace, 11-13 are jack, queen and king. */
public record Card(int rank, Suit suit) {
    public enum Suit {
        SPADES("s", "♠"), HEARTS("h", "♥"), DIAMONDS("d", "♦"), CLUBS("c", "♣");

        public final String code;
        public final String symbol;

        Suit(String code, String symbol) {
            this.code = code;
            this.symbol = symbol;
        }

        public boolean red() {
            return this == HEARTS || this == DIAMONDS;
        }
    }

    public Card {
        if (rank < 1 || rank > 13) throw new IllegalArgumentException("rank " + rank);
    }

    /** Blackjack points: ace 1 (a hand may count one as 11), faces 10. */
    public int points() {
        return Math.min(rank, 10);
    }

    public String rankName() {
        return switch (rank) {
            case 1 -> "A";
            case 11 -> "J";
            case 12 -> "Q";
            case 13 -> "K";
            default -> Integer.toString(rank);
        };
    }

    /** Short id for pictures and logs, such as "as", "10h", "kc". */
    public String id() {
        return rankName().toLowerCase(java.util.Locale.ROOT) + suit.code;
    }

    @Override
    public String toString() {
        return rankName() + suit.symbol;
    }
}
