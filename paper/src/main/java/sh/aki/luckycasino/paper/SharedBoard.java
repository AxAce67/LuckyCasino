package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import sh.aki.luckycasino.core.Wager;

/**
 * A chest menu for a game where everyone bets on one outcome. Left-click a bet to put a chip down,
 * right-click to take your chips off. Alone it has a button that plays the round in the menu; at a
 * table it shows the table's bets and countdown, and the table plays the round.
 *
 * <p>The bottom row holds the controls: four slots a game may use ({@link #EXTRA}), then the chip,
 * take back or repeat, and play.
 */
abstract class SharedBoard<B extends Wager<O>, O> implements Menu {
    static final int EXTRA = 45, DOWN = 49, CHIP = 50, UP = 51, CLEAR = 52, PLAY = 53;

    protected final LuckyCasinoPlugin plugin;
    protected final SharedGame<B, O> game;
    protected final Player player;
    protected final Inventory inventory;
    protected final Book<B, O> book;
    /** The table's status line, or null when playing alone. */
    private final Supplier<Component> status;
    /** At a table: says the player is ready. */
    private final Runnable ready;
    private final Runnable redraw = this::draw;
    protected final Sequence seq;
    /** The outcome being shown: while it plays out, and after. */
    protected O shown;
    protected boolean playing;

    SharedBoard(LuckyCasinoPlugin plugin, SharedGame<B, O> game, Player player, Book<B, O> book, Supplier<Component> status, Runnable ready) {
        this.plugin = plugin;
        this.game = game;
        this.player = player;
        this.book = book;
        this.status = status;
        this.ready = ready;
        this.seq = new Sequence(plugin);
        this.inventory = Bukkit.createInventory(this, 54, plugin.lang().get(player, game.id() + ".menu.title"));
        if (!book.history().isEmpty()) shown = book.history().getFirst();
        book.watch(redraw);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    void open() {
        draw();
        if (player.openInventory(inventory) == null) close(); // another plugin did not let it open
    }

    /** The bet in a slot, or null. */
    protected abstract B betAt(int slot);

    /** How a bet looks, before lore. */
    protected abstract ItemStack cell(B bet);

    /** Draws the game's own parts: the cards, the dice, the wheel. */
    protected abstract void drawDisplay();

    /** Plays {@code outcome} out in the menu with {@link #seq}; ends by calling {@code done}. */
    protected abstract void animate(O outcome, Runnable done);

    protected void draw() {
        Lang lang = plugin.lang();
        UUID me = player.getUniqueId();
        Map<B, Long> mine = book.of(me);
        for (int slot = 0; slot < 45; slot++) {
            B bet = betAt(slot);
            if (bet == null) continue;
            ItemStack item = cell(bet);
            ItemMeta meta = item.getItemMeta();
            List<Component> lore = new ArrayList<>();
            Long amount = mine.get(bet);
            if (amount != null) lore.add(lang.get(player, "roulette.yours", Lang.tag("bet", game.money(amount))));
            long others = 0;
            for (Map.Entry<UUID, Map<B, Long>> e : book.all().entrySet()) {
                if (!e.getKey().equals(me)) others += e.getValue().getOrDefault(bet, 0L);
            }
            if (others > 0) lore.add(lang.get(player, "roulette.others", Lang.tag("bet", game.money(others))));
            moreLore(bet, mine, lore);
            lore.add(lang.get(player, "game.pays", Lang.tag("pays", game.pays(bet))));
            meta.lore(lore);
            boolean won = shown != null && !playing && Book.won(bet, shown);
            if (amount != null || won) meta.setEnchantmentGlintOverride(true);
            item.setItemMeta(meta);
            inventory.setItem(slot, item);
        }
        drawDisplay();
        String chip = game.money(game.chip(player));
        inventory.setItem(DOWN, Slots.named(Material.RED_CONCRETE, lang.get(player, "roulette.chip-down"), List.of()));
        inventory.setItem(CHIP, Slots.named(Material.GOLD_NUGGET, lang.get(player, "roulette.chip", Lang.tag("bet", chip)),
                List.of(lang.get(player, "roulette.total", Lang.tag("amount", game.money(book.total(me)))),
                        lang.get(player, "menu.balance", Lang.tag("amount", game.money(plugin.money().balance(player)))))));
        inventory.setItem(UP, Slots.named(Material.LIME_CONCRETE, lang.get(player, "roulette.chip-up"), List.of()));
        if (!mine.isEmpty()) {
            inventory.setItem(CLEAR, Slots.named(Material.BARRIER, lang.get(player, "roulette.clear"), List.of()));
        } else if (book.hasLast(player) && book.open()) {
            inventory.setItem(CLEAR, Slots.named(Material.HOPPER, lang.get(player, "roulette.repeat"), List.of()));
        } else {
            inventory.setItem(CLEAR, Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
        }
        if (status != null) {
            List<Component> lore = new ArrayList<>();
            if (ready != null && !mine.isEmpty()) lore.add(lang.get(player, "game.ready-button"));
            inventory.setItem(PLAY, Slots.named(Material.CLOCK, status.get(), lore));
        } else {
            inventory.setItem(PLAY, Slots.named(playing ? Material.CLOCK : Material.LIME_CONCRETE,
                    lang.get(player, playing ? game.id() + ".playing" : game.id() + ".play"), List.of()));
        }
    }

    /** Fills unused slots so the menu reads as a table. */
    protected void fill(int from, int to, Material m) {
        for (int i = from; i < to; i++) inventory.setItem(i, Slots.filler(m));
    }

    @Override
    public void click(int slot) {
        click(slot, ClickType.LEFT);
    }

    @Override
    public void click(int slot, ClickType type) {
        if (seq.busy()) return;
        B bet = slot < 45 ? betAt(slot) : null;
        if (bet != null) {
            if (type.isRightClick()) book.remove(player, bet);
            else book.place(player, bet);
            return;
        }
        switch (slot) {
            case DOWN, UP -> {
                game.changeChip(player, slot == UP ? 1 : -1);
                player.playSound(player, Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
                draw();
            }
            case CLEAR -> {
                if (!book.of(player.getUniqueId()).isEmpty()) book.clear(player);
                else book.repeat(player);
            }
            case PLAY -> {
                if (status == null) play();
                else if (ready != null && !book.of(player.getUniqueId()).isEmpty()) {
                    player.closeInventory();
                    ready.run();
                }
            }
            default -> clickOther(slot, type);
        }
    }

    /** More lines for a bet's item: what else of the player's rides there (craps: come bets, odds). */
    protected void moreLore(B bet, Map<B, Long> mine, List<Component> lore) {}

    /** Clicks on the game's own slots (a page button, say). */
    protected void clickOther(int slot, ClickType type) {}

    /** Alone: plays a round in the menu. */
    private void play() {
        if (book.empty()) {
            plugin.lang().send(player, "roulette.no-bets");
            return;
        }
        O outcome = game.draw(book);
        book.open(false);
        playing = true;
        shown = outcome;
        draw();
        animate(outcome, () -> {
            playing = false;
            book.settle(outcome);
            draw();
        });
    }

    /** A table's round just ended: show it. */
    void showResult(O outcome) {
        shown = outcome;
        draw();
    }

    @Override
    public void close() {
        book.unwatch(redraw);
        // Alone, a round in progress ends now and pays; at a table the table carries on.
        if (status != null) return;
        seq.flush();
        // Bets back; those carried over a roll can't be taken back, so they play out.
        if (!book.empty()) book.close();
    }
}
