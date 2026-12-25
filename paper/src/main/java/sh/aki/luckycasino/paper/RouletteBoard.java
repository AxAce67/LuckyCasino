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
import sh.aki.luckycasino.core.roulette.Bet;
import sh.aki.luckycasino.core.roulette.Wheel;

/**
 * The roulette layout in a chest menu: 1-36 in the top four rows, zero and the outside bets below.
 * Left-click puts a chip down, right-click takes your chips off. Alone it has a spin button; at a
 * table it shows the table's bets and countdown, and the table spins.
 */
final class RouletteBoard implements Menu {
    private static final Bet[] ROW4 = {Bet.straight(0), Bet.of(Bet.Type.LOW), Bet.of(Bet.Type.EVEN), Bet.of(Bet.Type.RED),
            Bet.of(Bet.Type.BLACK), Bet.of(Bet.Type.ODD), Bet.of(Bet.Type.HIGH), Bet.of(Bet.Type.DOZEN_1), Bet.of(Bet.Type.DOZEN_2)};
    private static final Bet[] ROW5 = {Bet.of(Bet.Type.DOZEN_3), Bet.of(Bet.Type.COLUMN_1), Bet.of(Bet.Type.COLUMN_2), Bet.of(Bet.Type.COLUMN_3)};
    private static final int DOWN = 49, CHIP = 50, UP = 51, CLEAR = 52, SPIN = 53;

    private final LuckyCasinoPlugin plugin;
    private final Roulette roulette;
    private final Player player;
    private final Inventory inventory;
    private final Roulette.Game game;
    /** The table's status line, or null when playing alone. */
    private final Supplier<Component> status;
    private final Runnable redraw = this::draw;
    private final Sequence seq;
    private int ball = -1;
    private int result = -1;

    /** At a table: spins it now. */
    private final Runnable spinNow;

    RouletteBoard(LuckyCasinoPlugin plugin, Player player, Roulette.Game game, Supplier<Component> status) {
        this(plugin, player, game, status, null);
    }

    RouletteBoard(LuckyCasinoPlugin plugin, Player player, Roulette.Game game, Supplier<Component> status, Runnable spinNow) {
        this.spinNow = spinNow;
        this.plugin = plugin;
        this.roulette = plugin.roulette();
        this.player = player;
        this.game = game;
        this.status = status;
        this.seq = new Sequence(plugin);
        this.inventory = Bukkit.createInventory(this, 54, plugin.lang().get(player, "roulette.menu.title"));
        if (!game.history().isEmpty()) result = game.history().getFirst();
        game.watch(redraw);
        draw();
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    void open() {
        if (player.openInventory(inventory) == null) close(); // another plugin did not let it open
    }

    static Bet betAt(int slot) {
        if (slot >= 0 && slot < 36) return Bet.straight(slot + 1);
        if (slot >= 36 && slot < 45) return ROW4[slot - 36];
        if (slot >= 45 && slot < 49) return ROW5[slot - 45];
        return null;
    }

    private static int slotOf(int n) {
        return n == 0 ? 36 : n - 1;
    }

    private void draw() {
        Lang lang = plugin.lang();
        UUID me = player.getUniqueId();
        Map<Bet, Long> mine = game.of(me);
        for (int slot = 0; slot < 49; slot++) {
            Bet bet = betAt(slot);
            ItemStack item = cell(bet, slot == slotOf(ball));
            ItemMeta meta = item.getItemMeta();
            List<Component> lore = new ArrayList<>();
            Long amount = mine.get(bet);
            if (amount != null) lore.add(lang.get(player, "roulette.yours", Lang.tag("bet", roulette.money(amount))));
            long others = 0;
            for (Map.Entry<UUID, Map<Bet, Long>> e : game.all().entrySet()) {
                if (!e.getKey().equals(me)) others += e.getValue().getOrDefault(bet, 0L);
            }
            if (others > 0) lore.add(lang.get(player, "roulette.others", Lang.tag("bet", roulette.money(others))));
            lore.add(lang.get(player, "roulette.pays", Lang.tag("pays", bet.type().pays)));
            meta.lore(lore);
            boolean won = result >= 0 && ball < 0 && bet.covers(result);
            if (amount != null || won || slot == slotOf(ball)) meta.setEnchantmentGlintOverride(true);
            item.setItemMeta(meta);
            inventory.setItem(slot, item);
        }
        String chip = roulette.money(roulette.chip(player));
        inventory.setItem(DOWN, Slots.named(Material.RED_CONCRETE, lang.get(player, "roulette.chip-down"), List.of()));
        inventory.setItem(CHIP, Slots.named(Material.GOLD_NUGGET, lang.get(player, "roulette.chip", Lang.tag("bet", chip)),
                List.of(lang.get(player, "roulette.total", Lang.tag("amount", roulette.money(game.total(me)))),
                        lang.get(player, "menu.balance", Lang.tag("amount", roulette.money(plugin.money().balance(player)))))));
        inventory.setItem(UP, Slots.named(Material.LIME_CONCRETE, lang.get(player, "roulette.chip-up"), List.of()));
        if (!mine.isEmpty()) {
            inventory.setItem(CLEAR, Slots.named(Material.BARRIER, lang.get(player, "roulette.clear"), List.of()));
        } else if (game.hasLast(player) && game.open()) {
            inventory.setItem(CLEAR, Slots.named(Material.HOPPER, lang.get(player, "roulette.repeat"), List.of()));
        } else {
            inventory.setItem(CLEAR, Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
        }
        List<Component> history = new ArrayList<>();
        if (!game.history().isEmpty()) {
            StringBuilder h = new StringBuilder();
            for (int n : game.history()) h.append(Roulette.mini(n)).append(' ');
            history.add(lang.get(player, "roulette.history", Lang.tag("numbers", MiniText.of(h.toString().trim()))));
        }
        if (status != null) {
            List<Component> lore = new ArrayList<>(history);
            if (spinNow != null && !game.of(player.getUniqueId()).isEmpty()) lore.add(lang.get(player, "roulette.spin-now"));
            inventory.setItem(SPIN, Slots.named(Material.CLOCK, status.get(), lore));
        } else {
            inventory.setItem(SPIN, Slots.named(seq.busy() ? Material.CLOCK : Material.LIME_CONCRETE,
                    lang.get(player, seq.busy() ? "roulette.spinning" : "roulette.spin"), history));
        }
    }

    private ItemStack cell(Bet bet, boolean ballHere) {
        Lang lang = plugin.lang();
        if (bet.type() == Bet.Type.STRAIGHT) {
            int n = bet.number();
            Material m = ballHere ? Material.WHITE_CONCRETE : n == 0 ? Material.LIME_CONCRETE : Wheel.red(n) ? Material.RED_CONCRETE : Material.BLACK_CONCRETE;
            ItemStack item = Slots.named(m, MiniText.of(Roulette.mini(n)).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false), List.of());
            item.setAmount(Math.max(1, n));
            return item;
        }
        Material m = switch (bet.type()) {
            case RED -> Material.RED_WOOL;
            case BLACK -> Material.BLACK_WOOL;
            case DOZEN_1, DOZEN_2, DOZEN_3 -> Material.LIGHT_BLUE_WOOL;
            case COLUMN_1, COLUMN_2, COLUMN_3 -> Material.YELLOW_WOOL;
            default -> Material.WHITE_WOOL;
        };
        ItemStack item = Slots.named(m, lang.get(player, "roulette.cell", Lang.tag("name", roulette.name(player, bet))), List.of());
        int count = switch (bet.type()) {
            case DOZEN_2, COLUMN_2 -> 2;
            case DOZEN_3, COLUMN_3 -> 3;
            default -> 1;
        };
        item.setAmount(count);
        return item;
    }

    @Override
    public void click(int slot) {
        click(slot, ClickType.LEFT);
    }

    @Override
    public void click(int slot, ClickType type) {
        if (seq.busy()) return;
        Bet bet = betAt(slot);
        if (bet != null) {
            if (type.isRightClick()) game.remove(player, bet);
            else game.place(player, bet);
            return;
        }
        switch (slot) {
            case DOWN, UP -> {
                roulette.changeChip(player, slot == UP ? 1 : -1);
                player.playSound(player, Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
                draw();
            }
            case CLEAR -> {
                if (!game.of(player.getUniqueId()).isEmpty()) game.clear(player);
                else game.repeat(player);
            }
            case SPIN -> {
                if (status == null) spin();
                else if (spinNow != null && !game.of(player.getUniqueId()).isEmpty()) {
                    player.closeInventory();
                    spinNow.run();
                }
            }
            default -> { }
        }
    }

    /** Alone: the ball runs round the layout in wheel order, slowing down, and stops on the result. */
    private void spin() {
        if (game.empty()) {
            plugin.lang().send(player, "roulette.no-bets");
            return;
        }
        int n = roulette.spin();
        game.open(false);
        result = -1;
        int start = java.util.concurrent.ThreadLocalRandom.current().nextInt(37);
        int target = Wheel.pocket(n);
        int steps = 37 * 2 + Math.floorMod(target - start, 37);
        for (int i = 0; i <= steps; i++) {
            int pocket = (start + i) % 37;
            int delay = i < steps - 30 ? 1 : 1 + (i - (steps - 30)) / 6;
            seq.then(delay, () -> {
                ball = Wheel.ORDER.get(pocket);
                player.playSound(player, Sound.BLOCK_NOTE_BLOCK_HAT, 0.3f, 1.8f);
                draw();
            });
        }
        seq.then(10, () -> {
            ball = -1;
            result = n;
            game.settle(n);
            draw();
        });
        draw();
    }

    @Override
    public void close() {
        game.unwatch(redraw);
        if (status != null) return; // the table's game goes on
        seq.flush();
        if (!game.empty()) game.refundAll();
    }
}
