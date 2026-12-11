package sh.aki.luckycasino.paper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.bukkit.entity.Player;
import org.joml.Vector3f;
import sh.aki.luckycasino.core.baccarat.Baccarat;
import sh.aki.luckycasino.core.baccarat.BaccaratBet;
import sh.aki.luckycasino.core.blackjack.Card;

/**
 * A baccarat table: five bets in a row before the players, the player's and banker's cards dealt
 * from the shoe into their boxes. Same numbers as tools/draw-tables.py.
 */
final class BaccaratTable extends SharedTable<BaccaratBet, Baccarat.Coup> {
    private static final float HALF_X = 1.5f, Z0 = -0.7f, Z1 = 0.7f, RAIL = 0.14f;
    private static final float CARDS_Z = -0.28f, PLAYER_X = -0.45f, BANKER_X = 0.45f, CARD = 0.3f, CARD_STEP = 0.2f;
    private static final float BET_Z = 0.25f, BET_W = 0.38f, BET_D = 0.36f;
    private static final float[] BET_X = {-0.84f, -0.42f, 0f, 0.42f, 0.84f};
    private static final Vector3f SHOE = new Vector3f(1.12f, TOP, -0.35f);

    BaccaratTable(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return "baccarat";
    }

    @Override
    SharedGame<BaccaratBet, Baccarat.Coup> service(LuckyCasinoPlugin plugin) {
        return plugin.baccarat();
    }

    @Override
    protected Map<BaccaratBet, Cell> layout() {
        Map<BaccaratBet, Cell> out = new LinkedHashMap<>();
        String[] text = {"P PAIR", "PLAYER", "TIE", "BANKER", "B PAIR"};
        Material[] plain = {Material.LIGHT_BLUE_CONCRETE, Material.BLUE_CONCRETE, Material.LIME_CONCRETE, Material.RED_CONCRETE, Material.PINK_CONCRETE};
        // Left to right as printed on the felt, which is not the order the bets are declared in.
        BaccaratBet[] bets = {BaccaratBet.PLAYER_PAIR, BaccaratBet.PLAYER, BaccaratBet.TIE, BaccaratBet.BANKER, BaccaratBet.BANKER_PAIR};
        for (int i = 0; i < 5; i++) {
            out.put(bets[i], new Cell(new Vector3f(BET_X[i], TOP, BET_Z), BET_W, BET_D, plain[i], text[i]));
        }
        return out;
    }

    @Override
    protected Interaction buildTable(LuckyCasinoPlugin plugin, World w, Location at) {
        model(plugin, at, Settings.BAC_TABLE, new Vector3f(0, 0, 0), 2f, 0);
        float width = 2 * HALF_X;
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(0, 0.45f, 0), new Vector3f(width - 0.24f, 0.9f, Z1 - Z0 - 0.24f));
        plainBlock(plugin, at, Material.GREEN_WOOL, new Vector3f(0, TOP - 0.05f, 0), new Vector3f(width, 0.1f, Z1 - Z0));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(0, TOP, Z1 - RAIL / 2), new Vector3f(width, 0.11f, RAIL));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(-HALF_X + RAIL / 2, TOP, 0), new Vector3f(RAIL, 0.11f, Z1 - Z0));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(HALF_X - RAIL / 2, TOP, 0), new Vector3f(RAIL, 0.11f, Z1 - Z0));
        for (float x : new float[] {PLAYER_X, BANKER_X}) {
            plainBlock(plugin, at, x < 0 ? Material.LIGHT_BLUE_CARPET : Material.RED_CARPET, new Vector3f(x, TOP + 0.002f, CARDS_Z),
                    new Vector3f(0.68f, 0.002f, 0.28f));
        }
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(SHOE.x, TOP + 0.065f, SHOE.z), new Vector3f(0.22f, 0.13f, 0.32f));
        return clickable(plugin, at(w, SHOE.x, TOP - 0.02f, SHOE.z), 0.34f, 0.2f);
    }

    private record Deal(Card card, boolean player, int index) {
        float x() {
            return (player ? PLAYER_X : BANKER_X) + (index - 1) * CARD_STEP;
        }

        /** Third cards lie sideways, as at a real table. */
        float spin() {
            return index == 2 ? (float) Math.PI / 2 : 0;
        }

        Vector3f spot() {
            return new Vector3f(x(), TOP + 0.004f + 0.002f * index, CARDS_Z);
        }
    }

    @Override
    protected int play(Baccarat.Coup c) {
        World w = label.getWorld();
        Location at = base(w);
        // Player, banker, player, banker slide from the shoe face down; the player's pair is turned, then the
        // banker's; any third card comes sideways and is turned; then the winning hand's total shows gold.
        List<Deal> four = List.of(new Deal(c.player().get(0), true, 0), new Deal(c.banker().get(0), false, 0),
                new Deal(c.player().get(1), true, 1), new Deal(c.banker().get(1), false, 1));
        Map<Deal, ItemDisplay> cards = new java.util.HashMap<>();
        TextDisplay[] totals = new TextDisplay[2];
        int t = 0;
        for (Deal d : four) {
            t += 7;
            Roulette.later(plugin, () -> slide(at, d, cards), t);
        }
        t += 14;
        t = turnHand(at, four, true, 0, cards, totals, t);
        t += 12;
        t = turnHand(at, four, false, 0, cards, totals, t);
        for (boolean player : new boolean[] {true, false}) {
            List<Card> hand = player ? c.player() : c.banker();
            if (hand.size() < 3) continue;
            Deal third = new Deal(hand.get(2), player, 2);
            t += 16;
            Roulette.later(plugin, () -> slide(at, third, cards), t);
            t += 12;
            List<Deal> all = new java.util.ArrayList<>(four);
            all.add(third);
            t = turnHand(at, all, player, 2, cards, totals, t);
        }
        t += 10;
        Roulette.later(plugin, () -> {
            if (!spawned() || phase != Phase.PLAYING) return;
            Baccarat.Winner win = c.winner();
            for (int i = 0; i < 2; i++) {
                boolean won = win == (i == 0 ? Baccarat.Winner.PLAYER : Baccarat.Winner.BANKER);
                int points = i == 0 ? c.playerPoints() : c.bankerPoints();
                if (totals[i] != null && totals[i].isValid()) totals[i].text(MiniText.of(totalText(i == 0, points, won, win == Baccarat.Winner.TIE)));
            }
            boolean natural = Baccarat.points(c.player().subList(0, 2)) >= 8 || Baccarat.points(c.banker().subList(0, 2)) >= 8;
            w.playSound(at(w, 0, TOP, CARDS_Z), natural ? Sound.BLOCK_NOTE_BLOCK_PLING : Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1.4f);
        }, t);
        return t + 14;
    }

    /** A card leaves the shoe face down and slides to its place. */
    private void slide(Location at, Deal d, Map<Deal, ItemDisplay> cards) {
        if (!spawned() || phase != Phase.PLAYING) return;
        World w = at.getWorld();
        ItemDisplay card = itemDisplay(plugin, at, plugin.blackjack().back(), flat(new Vector3f(SHOE.x - 0.12f, TOP + 0.14f, SHOE.z + 0.05f), CARD, 0.3f));
        shown.add(card);
        cards.put(d, card);
        Roulette.later(plugin, () -> glide(card, flat(d.spot(), CARD, d.spin()), 5), 2);
        w.playSound(at(w, SHOE.x, TOP, SHOE.z), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.3f);
        if (dealer != null) dealer.look(d.x(), CARDS_Z);
    }

    /**
     * Turns one hand's cards from the {@code from}-th on face up, one after the other, then shows the hand's total;
     * returns the tick it is done.
     */
    private int turnHand(Location at, List<Deal> deals, boolean player, int from, Map<Deal, ItemDisplay> cards, TextDisplay[] totals, int t) {
        List<Card> hand = new java.util.ArrayList<>();
        for (Deal d : deals) {
            if (d.player() != player) continue;
            hand.add(d.card());
            if (d.index() < from) continue;
            Roulette.later(plugin, () -> turn(d, cards.get(d)), t);
            t += 8;
        }
        int points = Baccarat.points(hand);
        Roulette.later(plugin, () -> {
            if (!spawned() || phase != Phase.PLAYING) return;
            int i = player ? 0 : 1;
            if (totals[i] == null || !totals[i].isValid()) {
                totals[i] = text(plugin, at(at.getWorld(), player ? PLAYER_X : BANKER_X, TOP + 0.32f, CARDS_Z - 0.05f), 0.32f);
                shown.add(totals[i]);
            }
            totals[i].text(MiniText.of(totalText(player, points, false, false)));
            if (dealer != null) dealer.look(player ? PLAYER_X : BANKER_X, CARDS_Z);
        }, t);
        return t;
    }

    /** Lifts a card on its long edge and lays it back face up. */
    private void turn(Deal d, ItemDisplay card) {
        if (card == null || !card.isValid() || !spawned()) return;
        Vector3f lifted = new Vector3f(d.spot()).add(0, 0.07f, 0).rotate(turn());
        Quaternionf edge = new Quaternionf(turn()).rotateY(d.spin()).rotateX((float) -Math.PI / 2).rotateY((float) Math.PI / 2);
        glide(card, new Transformation(lifted, edge, new Vector3f(CARD), new Quaternionf()), 3);
        Roulette.later(plugin, () -> {
            if (!card.isValid()) return;
            card.setItemStack(plugin.blackjack().card(d.card()));
            glide(card, flat(d.spot(), CARD, d.spin()), 3);
        }, 3);
        World w = card.getWorld();
        w.playSound(card.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 0.9f);
    }

    private static String totalText(boolean player, int points, boolean won, boolean tie) {
        String name = player ? "<aqua>PLAYER" : "<red>BANKER";
        if (won) return "<gold><b>" + (player ? "PLAYER " : "BANKER ") + points + " WIN";
        if (tie) return "<green><b>" + (player ? "PLAYER " : "BANKER ") + points;
        return name + " <white><b>" + points;
    }

    @Override
    protected SharedBoard<BaccaratBet, Baccarat.Coup> board(Player p, Book<BaccaratBet, Baccarat.Coup> book, Supplier<Component> status, Runnable ready) {
        return new BaccaratBoard(plugin, p, book, status, ready);
    }

    @Override
    protected Vector3f dealerFeet() {
        return new Vector3f(0, 0, -1.15f);
    }

    @Override
    protected Vector3f mainSpot() {
        return SHOE;
    }

    @Override
    protected Vector3f labelSpot() {
        return new Vector3f(0, TOP + 1.05f, Z0 - 0.1f);
    }

    @Override
    protected String shortResult(Baccarat.Coup c) {
        return "<aqua>P " + c.playerPoints() + "</aqua> <white>-</white> <red>B " + c.bankerPoints() + "</red> <white>"
                + switch (c.winner()) {
                    case PLAYER -> "PLAYER";
                    case BANKER -> "BANKER";
                    case TIE -> "TIE";
                };
    }

    @Override
    protected String mainName() {
        return "shoe";
    }

    @Override
    protected String historyMark(Baccarat.Coup c) {
        return switch (c.winner()) {
            case PLAYER -> "<aqua>P</aqua>";
            case BANKER -> "<red>B</red>";
            case TIE -> "<green>T</green>";
        };
    }

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-HALF_X, Z0, HALF_X, Z1, 0, 1));
    }
}
