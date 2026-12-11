package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * The amount to bet, the same at every game: sneak and right-click anywhere at a table (or /casino bet). The chips are quick
 * picks; the buttons under them move the amount by one step (100 by default), ten steps or a hundred. A table can
 * add its own buttons at the bottom (the betting board, keno in a menu).
 */
final class ChipMenu implements Menu {
    /** A button at the bottom: its item and what it does (the menu closes first). */
    record Extra(ItemStack item, Runnable action) {}

    private static final int SIZE = 36, ROW = 9, AMOUNT = 22, EXTRAS = 29;
    /** The steps the buttons move by, and where they sit: down to the left of the amount, up to the right. */
    private static final int[] TIMES = {100, 10, 1};
    private static final int[] DOWN = {19, 20, 21}, UP = {25, 24, 23};

    private final LuckyCasinoPlugin plugin;
    private final Player player;
    private final Runnable picked;
    private final List<Extra> extras;
    private final Inventory inventory;
    private final List<Integer> chipSlots = new ArrayList<>();
    private final long before;
    private boolean done;

    ChipMenu(LuckyCasinoPlugin plugin, Player player, Runnable picked, List<Extra> extras) {
        this.plugin = plugin;
        this.player = player;
        this.picked = picked;
        this.extras = extras;
        this.before = plugin.chips().get(player);
        this.inventory = Bukkit.createInventory(this, SIZE, title());
        draw();
    }

    ChipMenu(LuckyCasinoPlugin plugin, Player player) {
        this(plugin, player, () -> {}, List.of());
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    void open() {
        player.openInventory(inventory);
        player.playSound(player, Sound.BLOCK_WOODEN_BUTTON_CLICK_ON, 0.6f, 1.3f);
    }

    /** The title shows the amount, so it is seen without pointing at anything. */
    private Component title() {
        return plugin.lang().get(player, "chips.title", Lang.tag("amount", money(plugin.chips().get(player))));
    }

    private String money(double amount) {
        return plugin.money().format(amount);
    }

    private void draw() {
        Lang lang = plugin.lang();
        Chips chips = plugin.chips();
        for (int i = 0; i < SIZE; i++) inventory.setItem(i, Slots.filler(Material.GREEN_STAINED_GLASS_PANE));
        List<Long> values = chips.values();
        long mine = chips.get(player);
        int first = ROW + (ROW - values.size()) / 2;
        chipSlots.clear();
        for (int i = 0; i < values.size(); i++) {
            long v = values.get(i);
            boolean chosen = v == mine;
            ItemStack chip = Blackjack.picture(plugin.settings().blackjack().chipItem(), Settings.chipModel(i),
                    lang.get(player, chosen ? "chips.chosen" : "chips.chip", Lang.tag("amount", money(v))));
            var meta = chip.getItemMeta();
            meta.lore(List.of(lang.get(player, chosen ? "chips.chosen.lore" : "chips.chip.lore")));
            meta.setEnchantmentGlintOverride(chosen);
            chip.setItemMeta(meta);
            inventory.setItem(first + i, chip);
            chipSlots.add(first + i);
        }
        inventory.setItem(4, Slots.named(Material.SUNFLOWER, lang.get(player, "menu.balance",
                Lang.tag("amount", money(plugin.money().balance(player)))), List.of(lang.get(player, "chips.hint"))));
        // The amount, and the buttons around it.
        inventory.setItem(AMOUNT, Slots.named(Material.GOLD_INGOT, lang.get(player, "chips.amount", Lang.tag("amount", money(mine))),
                List.of(lang.get(player, "chips.amount.lore"))));
        for (int i = 0; i < TIMES.length; i++) {
            long by = chips.step() * TIMES[i];
            inventory.setItem(DOWN[i], Slots.named(Material.RED_CONCRETE,
                    lang.get(player, "chips.down", Lang.tag("amount", money(by))), List.of()));
            inventory.setItem(UP[i], Slots.named(Material.LIME_CONCRETE,
                    lang.get(player, "chips.up", Lang.tag("amount", money(by))), List.of()));
        }
        int start = EXTRAS + (extras.size() == 1 ? 2 : 0);
        for (int i = 0; i < extras.size() && i < 3; i++) inventory.setItem(start + i * 2, extras.get(i).item());
    }

    @Override
    public void click(int slot) {
        Chips chips = plugin.chips();
        int chip = chipSlots.indexOf(slot);
        if (chip >= 0) {
            chips.set(player, chips.values().get(chip));
            player.playSound(player, Sound.BLOCK_AMETHYST_BLOCK_HIT, 0.8f, 1.6f);
            later(() -> {});
            return;
        }
        for (int i = 0; i < TIMES.length; i++) {
            if (slot == DOWN[i] || slot == UP[i]) {
                long by = chips.step() * TIMES[i];
                chips.add(player, slot == UP[i] ? by : -by);
                player.playSound(player, Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, slot == UP[i] ? 1.6f : 1.0f);
                draw();
                retitle();
                return;
            }
        }
        if (slot == AMOUNT) {
            later(() -> {});
            return;
        }
        int start = EXTRAS + (extras.size() == 1 ? 2 : 0);
        for (int i = 0; i < extras.size() && i < 3; i++) {
            if (slot == start + i * 2) {
                later(extras.get(i).action());
                return;
            }
        }
    }

    /**
     * The new amount on top, the menu staying open. The only way to change an open menu's title takes legacy
     * text, and Paper marks it deprecated; reopening instead would flicker and lose the cursor.
     */
    @SuppressWarnings("deprecation")
    private void retitle() {
        if (player.getOpenInventory().getTopInventory() != inventory) return;
        player.getOpenInventory().setTitle(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().serialize(title()));
    }

    /** Closes the menu and then acts, on the next tick: not inside the click itself. */
    private void later(Runnable action) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            player.closeInventory();
            action.run();
        });
    }

    /** However the menu closes: a new amount is told once, and the table hears of it. */
    @Override
    public void close() {
        if (done) return;
        done = true;
        long now = plugin.chips().get(player);
        if (now == before || !player.isOnline()) return;
        plugin.lang().send(player, "chips.set", Lang.tag("amount", money(now)));
        picked.run();
    }

    static Extra extra(Material m, Component name, Runnable action) {
        return new Extra(Slots.named(m, name, List.of()), action);
    }
}
