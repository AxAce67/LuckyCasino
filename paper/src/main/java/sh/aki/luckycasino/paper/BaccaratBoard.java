package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import sh.aki.luckycasino.core.baccarat.Baccarat;
import sh.aki.luckycasino.core.baccarat.BaccaratBet;
import sh.aki.luckycasino.core.blackjack.Card;

/** Baccarat in a chest menu: the two hands at the top, the five bets below. */
final class BaccaratBoard extends SharedBoard<BaccaratBet, Baccarat.Coup> {
    private static final int[] PLAYER_CARDS = {10, 11, 12}, BANKER_CARDS = {14, 15, 16};
    private static final int PLAYER_HEAD = 2, BANKER_HEAD = 6;
    /** Slots of PLAYER_PAIR, PLAYER, TIE, BANKER, BANKER_PAIR. */
    private static final int[] BETS = {28, 29, 31, 33, 34};
    /** Cards turned so far while the coup plays out. */
    private final List<Card> playerShown = new ArrayList<>(), bankerShown = new ArrayList<>();

    BaccaratBoard(LuckyCasinoPlugin plugin, Player player, Book<BaccaratBet, Baccarat.Coup> book, Supplier<Component> status, Runnable ready) {
        super(plugin, plugin.baccarat(), player, book, status, ready);
        if (shown != null) {
            playerShown.addAll(shown.player());
            bankerShown.addAll(shown.banker());
        }
    }

    @Override
    protected BaccaratBet betAt(int slot) {
        for (int i = 0; i < BETS.length; i++) if (BETS[i] == slot) return BaccaratBet.values()[i];
        return null;
    }

    @Override
    protected ItemStack cell(BaccaratBet bet) {
        Material m = switch (bet) {
            case PLAYER -> Material.LIGHT_BLUE_CONCRETE;
            case BANKER -> Material.RED_CONCRETE;
            case TIE -> Material.LIME_CONCRETE;
            case PLAYER_PAIR -> Material.LIGHT_BLUE_STAINED_GLASS;
            case BANKER_PAIR -> Material.RED_STAINED_GLASS;
        };
        return Slots.named(m, plugin.lang().get(player, "roulette.cell", Lang.tag("name", game.name(player, bet))), List.of());
    }

    @Override
    protected void drawDisplay() {
        Lang lang = plugin.lang();
        for (int i = 0; i < 45; i++) if (betAt(i) == null) inventory.setItem(i, Slots.filler(Material.GREEN_STAINED_GLASS_PANE));
        inventory.setItem(PLAYER_HEAD, Slots.named(Material.LIGHT_BLUE_BANNER, lang.get(player, "baccarat.side.player",
                Lang.tag("points", playerShown.isEmpty() ? "-" : Integer.toString(Baccarat.points(playerShown)))), List.of()));
        inventory.setItem(BANKER_HEAD, Slots.named(Material.RED_BANNER, lang.get(player, "baccarat.side.banker",
                Lang.tag("points", bankerShown.isEmpty() ? "-" : Integer.toString(Baccarat.points(bankerShown)))), List.of()));
        for (int i = 0; i < 3; i++) {
            inventory.setItem(PLAYER_CARDS[i], i < playerShown.size() ? plugin.blackjack().card(playerShown.get(i)) : Slots.filler(Material.LIME_STAINED_GLASS_PANE));
            inventory.setItem(BANKER_CARDS[i], i < bankerShown.size() ? plugin.blackjack().card(bankerShown.get(i)) : Slots.filler(Material.LIME_STAINED_GLASS_PANE));
        }
        for (int i = EXTRA; i < DOWN; i++) inventory.setItem(i, Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
        if (!book.history().isEmpty()) {
            StringBuilder h = new StringBuilder();
            for (Baccarat.Coup c : book.history()) h.append(switch (c.winner()) {
                case PLAYER -> "<aqua>P</aqua> ";
                case BANKER -> "<red>B</red> ";
                case TIE -> "<green>T</green> ";
            });
            inventory.setItem(EXTRA, Slots.named(Material.PAPER, lang.get(player, "game.history", Lang.tag("results", MiniText.of(h.toString().trim()))), List.of()));
        }
    }

    @Override
    protected void animate(Baccarat.Coup c, Runnable done) {
        playerShown.clear();
        bankerShown.clear();
        draw();
        // Player, banker, player, banker, then any third cards: as dealt from the shoe.
        List<Runnable> steps = new ArrayList<>();
        steps.add(() -> playerShown.add(c.player().get(0)));
        steps.add(() -> bankerShown.add(c.banker().get(0)));
        steps.add(() -> playerShown.add(c.player().get(1)));
        steps.add(() -> bankerShown.add(c.banker().get(1)));
        if (c.player().size() > 2) steps.add(() -> playerShown.add(c.player().get(2)));
        if (c.banker().size() > 2) steps.add(() -> bankerShown.add(c.banker().get(2)));
        for (Runnable r : steps) {
            seq.then(14, () -> {
                r.run();
                player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.2f);
                draw();
            });
        }
        seq.then(16, done);
    }

    @Override
    void showResult(Baccarat.Coup c) {
        playerShown.clear();
        bankerShown.clear();
        playerShown.addAll(c.player());
        bankerShown.addAll(c.banker());
        super.showResult(c);
    }
}
