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
 * The chips to bet with, the same at every game: sneak and right-click a table (or /casino bet) and pick one.
 * A table can add its own buttons under the chips (the betting board, playing again with the new amount).
 */
final class ChipMenu implements Menu {
    /** A button under the chips: its item and what it does (the menu closes first). */
    record Extra(ItemStack item, Runnable action) {}

    private static final int SIZE = 36, ROW = 9, EXTRAS = 29;

    private final LuckyCasinoPlugin plugin;
    private final Player player;
    private final Runnable picked;
    private final List<Extra> extras;
    private final Inventory inventory;
    private final List<Integer> chipSlots = new ArrayList<>();

    ChipMenu(LuckyCasinoPlugin plugin, Player player, Runnable picked, List<Extra> extras) {
        this.plugin = plugin;
        this.player = player;
        this.picked = picked;
        this.extras = extras;
        this.inventory = Bukkit.createInventory(this, SIZE, plugin.lang().get(player, "chips.title"));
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

    private void draw() {
        Lang lang = plugin.lang();
        for (int i = 0; i < SIZE; i++) inventory.setItem(i, Slots.filler(Material.GREEN_STAINED_GLASS_PANE));
        List<Long> values = plugin.chips().values();
        long mine = plugin.chips().get(player);
        int first = ROW + (ROW - values.size()) / 2;
        chipSlots.clear();
        for (int i = 0; i < values.size(); i++) {
            long v = values.get(i);
            boolean chosen = v == mine;
            ItemStack chip = Blackjack.picture(plugin.settings().blackjack().chipItem(), Settings.chipModel(i),
                    lang.get(player, chosen ? "chips.chosen" : "chips.chip", Lang.tag("amount", plugin.money().format(v))));
            var meta = chip.getItemMeta();
            meta.lore(List.of(lang.get(player, chosen ? "chips.chosen.lore" : "chips.chip.lore")));
            meta.setEnchantmentGlintOverride(chosen);
            chip.setItemMeta(meta);
            chip.setAmount(Math.min(64, i + 1));
            inventory.setItem(first + i, chip);
            chipSlots.add(first + i);
        }
        inventory.setItem(4, Slots.named(Material.SUNFLOWER, lang.get(player, "menu.balance",
                Lang.tag("amount", plugin.money().format(plugin.money().balance(player)))), List.of(lang.get(player, "chips.hint"))));
        int start = EXTRAS + (extras.size() == 1 ? 2 : 0);
        for (int i = 0; i < extras.size() && i < 3; i++) inventory.setItem(start + i * 2, extras.get(i).item());
    }

    @Override
    public void click(int slot) {
        int chip = chipSlots.indexOf(slot);
        if (chip >= 0) {
            long v = plugin.chips().set(player, plugin.chips().values().get(chip));
            player.playSound(player, Sound.BLOCK_AMETHYST_BLOCK_HIT, 0.8f, 1.6f);
            plugin.lang().send(player, "chips.set", Lang.tag("amount", plugin.money().format(v)));
            later(picked);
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

    /** Closes the menu and then acts, on the next tick: not inside the click itself. */
    private void later(Runnable action) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            player.closeInventory();
            action.run();
        });
    }

    @Override
    public void close() {}

    static Extra extra(Material m, Component name, Runnable action) {
        return new Extra(Slots.named(m, name, List.of()), action);
    }
}
