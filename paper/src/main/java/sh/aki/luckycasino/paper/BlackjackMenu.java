package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import sh.aki.luckycasino.core.blackjack.BlackjackRound;
import sh.aki.luckycasino.core.blackjack.SeatResult;
import sh.aki.luckycasino.core.blackjack.BlackjackRound.Action;
import sh.aki.luckycasino.core.blackjack.Card;
import sh.aki.luckycasino.core.blackjack.Hand;
import sh.aki.luckycasino.core.blackjack.Shoe;

/**
 * Blackjack against the dealer in a chest menu. Top row: the dealer. Rows 2-5: your hands (more than one
 * after a split). Bottom row: money, bet and moves. Closing the menu mid-round stands on every hand.
 */
final class BlackjackMenu implements Menu, Blackjack.Game {
    private static final int BALANCE = 45, BET_SHOWN = 46, DOWN = 49, BET = 50, UP = 51, DEAL = 53;
    private static final int HIT = 50, STAND = 51, DOUBLE = 52, SPLIT = 53;
    private static final int CARDS = 7;

    private final LuckyCasinoPlugin plugin;
    private final Blackjack bj;
    private final Player player;
    private final Inventory inventory;
    private final Shoe shoe;
    private final Sequence seq;
    private BlackjackRound round;
    /** Waiting for the player's move (buttons live). */
    private boolean awaiting;

    // What is on screen, which runs behind the round while cards are being dealt.
    private final List<Card> dealerCards = new ArrayList<>();
    private boolean holeHidden;
    private final List<List<Card>> hands = new ArrayList<>();
    private List<String> results = List.of();

    BlackjackMenu(LuckyCasinoPlugin plugin, Player player) {
        this.plugin = plugin;
        this.bj = plugin.blackjack();
        this.player = player;
        this.inventory = Bukkit.createInventory(this, 54, plugin.lang().get(player, "bj.menu.title"));
        this.shoe = bj.shoe();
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

    // --- Drawing ---

    private void draw() {
        for (int i = 0; i < 54; i++) inventory.setItem(i, Slots.filler(Material.GREEN_STAINED_GLASS_PANE));
        for (int row = 0; row < 5; row++) inventory.setItem(row * 9 + 1, Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
        for (int i = 45; i < 54; i++) inventory.setItem(i, Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
        drawTable();
        drawControls();
    }

    private void drawTable() {
        Lang lang = plugin.lang();
        for (int i = 0; i < CARDS; i++) {
            inventory.setItem(2 + i, i < dealerCards.size()
                    ? (i == 1 && holeHidden ? bj.back() : bj.card(dealerCards.get(i))) : Slots.filler(Material.GREEN_STAINED_GLASS_PANE));
        }
        String dealerTotal = dealerCards.isEmpty() ? "-"
                : holeHidden ? Hand.total(List.of(dealerCards.getFirst())) + " + ?" : Integer.toString(Hand.total(dealerCards));
        inventory.setItem(0, Slots.named(Material.SKELETON_SKULL, lang.get(player, "bj.dealer", Lang.tag("total", dealerTotal)), List.of()));

        boolean playing = awaiting;
        for (int h = 0; h < 4; h++) {
            int row = (h + 1) * 9;
            List<Card> cards = h < hands.size() ? hands.get(h) : List.of();
            for (int i = 0; i < CARDS; i++) {
                inventory.setItem(row + 2 + i, i < cards.size() ? bj.card(cards.get(i)) : Slots.filler(Material.GREEN_STAINED_GLASS_PANE));
            }
            if (cards.isEmpty()) {
                inventory.setItem(row, Slots.filler(Material.GREEN_STAINED_GLASS_PANE));
                continue;
            }
            long bet = round != null && h < round.hands(0).size() ? round.hands(0).get(h).bet() : 0;
            List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
            if (bet > 0) lore.add(lang.get(player, "bj.hand.bet", Lang.tag("bet", bj.money(bet))));
            if (h < results.size()) lore.add(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(results.get(h)));
            ItemStack info = Slots.named(Material.PAPER, lang.get(player, "bj.hand", Lang.tag("n", h + 1),
                    Lang.tag("total", Integer.toString(Hand.total(cards)))), lore);
            if (playing && round.hand() == h) {
                ItemMeta meta = info.getItemMeta();
                meta.setEnchantmentGlintOverride(true);
                info.setItemMeta(meta);
            }
            inventory.setItem(row, info);
        }
    }

    private void drawControls() {
        Lang lang = plugin.lang();
        String bet = bj.money(bj.bet(player));
        inventory.setItem(BALANCE, Slots.named(Material.SUNFLOWER,
                lang.get(player, "menu.balance", Lang.tag("amount", bj.money(plugin.money().balance(player)))), List.of()));
        boolean idle = round == null;
        boolean waiting = awaiting;
        if (idle) {
            inventory.setItem(DOWN, Slots.named(Material.RED_CONCRETE, lang.get(player, "menu.bet-down"), List.of()));
            inventory.setItem(BET, Slots.named(Material.GOLD_NUGGET, lang.get(player, "menu.bet", Lang.tag("bet", bet)),
                    List.of(lang.get(player, "menu.bet.lore"))));
            inventory.setItem(UP, Slots.named(Material.LIME_CONCRETE, lang.get(player, "menu.bet-up"), List.of()));
            inventory.setItem(BET_SHOWN, Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
            inventory.setItem(52, Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
            inventory.setItem(DEAL, Slots.named(Material.LIME_CONCRETE, lang.get(player, "bj.deal"),
                    List.of(lang.get(player, "menu.spin.lore", Lang.tag("bet", bet)))));
            return;
        }
        inventory.setItem(DOWN, Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
        inventory.setItem(BET_SHOWN, Slots.named(Material.GOLD_NUGGET, lang.get(player, "menu.bet", Lang.tag("bet", bet)), List.of()));
        Set<Action> allowed = waiting ? round.allowed() : Set.of();
        long cost = waiting ? round.cost(Action.DOUBLE) : 0;
        button(HIT, allowed.contains(Action.HIT), Material.LIME_CONCRETE, "bj.button.hit", List.of());
        button(STAND, allowed.contains(Action.STAND), Material.RED_CONCRETE, "bj.button.stand", List.of());
        button(DOUBLE, allowed.contains(Action.DOUBLE), Material.GOLD_BLOCK, "bj.button.double",
                List.of(lang.get(player, "bj.costs", Lang.tag("amount", bj.money(cost)))));
        button(SPLIT, allowed.contains(Action.SPLIT), Material.LIGHT_BLUE_CONCRETE, "bj.button.split",
                List.of(lang.get(player, "bj.costs", Lang.tag("amount", bj.money(cost)))));
    }

    private void button(int slot, boolean on, Material m, String key, List<net.kyori.adventure.text.Component> lore) {
        inventory.setItem(slot, on ? Slots.named(m, plugin.lang().get(player, key), lore) : Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
    }

    // --- Play ---

    @Override
    public void click(int slot) {
        if (round == null) {
            if (seq.busy()) return;
            switch (slot) {
                case DOWN, UP -> {
                    bj.changeBet(player, slot == UP ? 1 : -1);
                    player.playSound(player, Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
                    drawControls();
                }
                case DEAL -> deal();
                default -> { }
            }
            return;
        }
        Action a = switch (slot) {
            case HIT -> Action.HIT;
            case STAND -> Action.STAND;
            case DOUBLE -> Action.DOUBLE;
            case SPLIT -> Action.SPLIT;
            default -> null;
        };
        if (a != null) act(player, a);
    }

    private void deal() {
        long bet = bj.bet(player);
        if (!bj.sit(player, this)) return;
        if (!plugin.stake(player, bet)) {
            bj.leave(player, this);
            if (!plugin.limits().justRefused(player)) plugin.lang().send(player, "no-money", Lang.tag("bet", bj.money(bet)));
            return;
        }
        if (shoe.due()) shoe.shuffle();
        round = new BlackjackRound(bj.settings().rules(), shoe, List.of(bet));
        round.deal();
        dealerCards.clear();
        hands.clear();
        results = List.of();
        holeHidden = false;
        show(round.drain(), 7);
        seq.then(2, this::next);
        drawControls();
    }

    @Override
    public void act(Player p, Action a) {
        if (round == null || !awaiting || !round.allowed().contains(a)) return;
        long cost = round.cost(a);
        if (cost > 0 && !bj.takeMore(p, cost)) return;
        awaiting = false;
        round.act(a);
        player.playSound(player, Sound.UI_BUTTON_CLICK, 0.5f, 1f);
        show(round.drain(), 6);
        seq.then(2, this::next);
        drawControls();
    }

    /** After the cards land: the player's move, or the dealer once every hand is done. */
    private void next() {
        if (round == null) return;
        if (!round.playersDone()) {
            awaiting = true;
            drawTable();
            drawControls();
            bj.prompt(player, round.current(), round.dealer().cards().getFirst(), round.allowed(), round.cost(Action.DOUBLE));
            return;
        }
        round.playDealer();
        show(round.drain(), 12);
        seq.then(10, this::settle);
        drawControls();
    }

    private void settle() {
        if (round == null) return;
        BlackjackRound done = round;
        round = null;
        SeatResult result = SeatResult.of(done.outcomes(), 0);
        boolean deposited = bj.settle(player, done, result);
        bj.leave(player, this);
        List<String> lines = new ArrayList<>();
        for (BlackjackRound.Outcome o : deposited ? result.hands() : List.<BlackjackRound.Outcome>of()) {
            String key = switch (o.result()) {
                case WIN -> "<green>" + plugin.lang().raw(player, "bj.menu.win") + " +" + bj.money(o.payout() - o.bet());
                case BLACKJACK -> "<gold>BLACKJACK +" + bj.money(o.payout() - o.bet());
                case PUSH -> "<yellow>" + plugin.lang().raw(player, "bj.menu.push");
                case LOSE -> "<red>" + plugin.lang().raw(player, "bj.menu.lose") + " -" + bj.money(o.bet());
            };
            lines.add(key);
        }
        results = lines;
        drawTable();
        drawControls();
    }

    /** Puts each card on the table, one per {@code delay} ticks. */
    private void show(List<BlackjackRound.Event> events, int delay) {
        for (BlackjackRound.Event e : events) {
            seq.then(delay, () -> {
                switch (e) {
                    case BlackjackRound.Dealt d when d.seat() < 0 -> {
                        dealerCards.add(d.card());
                        if (d.faceDown()) holeHidden = true;
                    }
                    case BlackjackRound.Dealt d -> {
                        while (hands.size() <= d.hand()) hands.add(new ArrayList<>());
                        hands.get(d.hand()).add(d.card());
                    }
                    case BlackjackRound.Split s -> {
                        List<Card> from = hands.get(s.from());
                        from.removeLast();
                        List<Card> to = new ArrayList<>();
                        to.add(s.moved());
                        hands.add(s.to(), to);
                    }
                    case BlackjackRound.Revealed r -> holeHidden = false;
                }
                player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.2f);
                drawTable();
            });
        }
    }

    /** Menu closed, player gone or plugin stopping: stand on every hand and pay now. */
    @Override
    public void close() {
        seq.flush();
        if (round == null) return;
        awaiting = false;
        while (!round.playersDone()) round.act(Action.STAND);
        round.drain();
        next();
        seq.flush();
    }
}
