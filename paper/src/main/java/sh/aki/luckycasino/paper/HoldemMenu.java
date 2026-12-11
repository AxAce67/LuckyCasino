package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import sh.aki.luckycasino.core.blackjack.Card;
import sh.aki.luckycasino.core.blackjack.Shoe;
import sh.aki.luckycasino.core.holdem.CasinoHoldem;
import sh.aki.luckycasino.core.holdem.PokerHand;

/**
 * Casino hold'em in a chest menu. Top: the dealer's two cards. Middle: the board. Lower: your two
 * cards. After the flop, call (twice the ante) or fold. Closing the menu before deciding folds.
 */
final class HoldemMenu implements Menu {
    private static final int DEALER_INFO = 0, YOU_INFO = 36;
    private static final int[] DEALER = {3, 5}, BOARD = {20, 21, 22, 23, 24}, YOU = {39, 41};
    private static final int BALANCE = 45, DOWN = 46, ANTE = 47, UP = 48, DEAL = 50, FOLD = 52, CALL = 53;

    private final LuckyCasinoPlugin plugin;
    private final Holdem holdem;
    private final Player player;
    private final Inventory inventory;
    private final Sequence seq;

    private final List<Card> hole = new ArrayList<>(), dealer = new ArrayList<>(), board = new ArrayList<>();
    private int boardShown, holeShown, dealerShownCards;
    private boolean dealerShown;
    private long ante;
    /** Cards are out and the player has not decided yet. */
    private boolean deciding;
    private boolean inHand;
    private String result = "";

    HoldemMenu(LuckyCasinoPlugin plugin, Player player) {
        this.plugin = plugin;
        this.holdem = plugin.holdem();
        this.player = player;
        this.inventory = Bukkit.createInventory(this, 54, plugin.lang().get(player, "holdem.menu.title"));
        this.seq = new Sequence(plugin);
        draw();
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    void open() {
        player.openInventory(inventory);
    }

    private void draw() {
        Lang lang = plugin.lang();
        Blackjack bj = plugin.blackjack();
        for (int i = 0; i < 45; i++) inventory.setItem(i, Slots.filler(Material.GREEN_STAINED_GLASS_PANE));
        for (int i = 45; i < 54; i++) inventory.setItem(i, Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
        for (int i = 0; i < 2; i++) {
            if (i < dealerShownCards) inventory.setItem(DEALER[i], dealerShown ? bj.card(dealer.get(i)) : bj.back());
            if (i < holeShown) inventory.setItem(YOU[i], bj.card(hole.get(i)));
        }
        for (int i = 0; i < boardShown; i++) inventory.setItem(BOARD[i], bj.card(board.get(i)));
        String dealerHand = dealerShown && boardShown == 5 ? holdem.handName(player, best(dealer)) : "?";
        inventory.setItem(DEALER_INFO, Slots.named(Material.SKELETON_SKULL, lang.get(player, "holdem.dealer", Lang.tag("hand", dealerHand)), List.of()));
        String mine = holeShown == 2 && boardShown >= 3 ? holdem.handName(player, best(hole)) : "-";
        List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
        if (ante > 0) lore.add(lang.get(player, "holdem.ante-lore", Lang.tag("bet", holdem.money(ante))));
        if (!result.isEmpty()) lore.add(MiniText.of(result));
        inventory.setItem(YOU_INFO, Slots.named(Material.PLAYER_HEAD, lang.get(player, "holdem.you", Lang.tag("hand", mine)), lore));

        inventory.setItem(BALANCE, Slots.named(Material.SUNFLOWER,
                lang.get(player, "menu.balance", Lang.tag("amount", holdem.money(plugin.money().balance(player)))), List.of()));
        if (!inHand) {
            inventory.setItem(DOWN, Slots.named(Material.RED_STAINED_GLASS_PANE, lang.get(player, "menu.bet-down"), List.of()));
            inventory.setItem(ANTE, Slots.named(Material.GOLD_NUGGET, lang.get(player, "holdem.ante", Lang.tag("bet", holdem.money(holdem.ante(player)))),
                    List.of(lang.get(player, "holdem.ante.lore"))));
            inventory.setItem(UP, Slots.named(Material.LIME_STAINED_GLASS_PANE, lang.get(player, "menu.bet-up"), List.of()));
            inventory.setItem(DEAL, Slots.named(Material.LIME_CONCRETE, lang.get(player, "holdem.deal"),
                    List.of(lang.get(player, "holdem.pays-lore"))));
        }
        if (deciding) {
            inventory.setItem(FOLD, Slots.named(Material.RED_CONCRETE, lang.get(player, "holdem.fold"),
                    List.of(lang.get(player, "holdem.fold.lore", Lang.tag("bet", holdem.money(ante))))));
            inventory.setItem(CALL, Slots.named(Material.LIME_CONCRETE, lang.get(player, "holdem.call"),
                    List.of(lang.get(player, "holdem.call.lore", Lang.tag("bet", holdem.money(2 * ante))))));
        }
    }

    private PokerHand.Value best(List<Card> two) {
        List<Card> all = new ArrayList<>(two);
        all.addAll(board.subList(0, Math.max(boardShown, 3)));
        return PokerHand.best(all);
    }

    @Override
    public void click(int slot) {
        if (seq.busy()) return;
        switch (slot) {
            case DOWN, UP -> {
                if (inHand) return;
                holdem.changeAnte(player, slot == UP ? 1 : -1);
                player.playSound(player, Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
                draw();
            }
            case DEAL -> {
                if (!inHand) deal();
            }
            case CALL -> {
                if (deciding) decide(true);
            }
            case FOLD -> {
                if (deciding) decide(false);
            }
            default -> { }
        }
    }

    private void deal() {
        long a = holdem.ante(player);
        if (!plugin.stake(player, a)) {
            if (!plugin.limits().justRefused(player)) plugin.lang().send(player, "no-money", Lang.tag("bet", holdem.money(a)));
            return;
        }
        ante = a;
        inHand = true;
        result = "";
        hole.clear();
        dealer.clear();
        board.clear();
        holeShown = boardShown = dealerShownCards = 0;
        dealerShown = false;
        Shoe deck = holdem.deck();
        for (int i = 0; i < 2; i++) {
            hole.add(deck.draw());
            dealer.add(deck.draw());
        }
        for (int i = 0; i < 5; i++) board.add(deck.draw());
        draw();
        for (int i = 0; i < 2; i++) {
            seq.then(8, () -> { holeShown++; flip(); });
            seq.then(8, () -> { dealerShownCards++; flip(); });
        }
        for (int i = 0; i < 3; i++) seq.then(8, () -> { boardShown++; flip(); });
        seq.then(4, () -> {
            deciding = true;
            draw();
        });
    }

    private void flip() {
        player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.2f);
        draw();
    }

    private void decide(boolean call) {
        if (call && !plugin.stake(player, 2 * ante)) {
            if (!plugin.limits().justRefused(player)) plugin.lang().send(player, "bj.no-money-more", Lang.tag("amount", holdem.money(2 * ante)));
            return;
        }
        deciding = false;
        draw();
        if (call) {
            seq.then(10, () -> { boardShown++; flip(); });
            seq.then(10, () -> { boardShown++; flip(); });
        }
        seq.then(12, () -> {
            dealerShown = true;
            boardShown = 5;
            flip();
        });
        seq.then(10, () -> {
            CasinoHoldem.Result r = holdem.settle(player, hole, dealer, board, ante, call);
            result = plugin.lang().raw(player, "holdem.outcome." + r.outcome().name().toLowerCase(java.util.Locale.ROOT).replace('_', '-'));
            inHand = false;
            draw();
        });
    }

    @Override
    public void close() {
        // Before deciding: a fold, as at a real table. Otherwise the hand plays out at once.
        seq.flush();
        if (deciding) {
            decide(false);
            seq.flush();
        }
    }
}
