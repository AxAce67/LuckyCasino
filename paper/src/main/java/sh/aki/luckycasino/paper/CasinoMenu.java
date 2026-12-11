package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

/**
 * /casino: every game in a menu, and the player's own things (bet, record, leaderboards, VIP, odds, limits).
 * Each button does what its command does, so permissions and messages stay in one place.
 */
final class CasinoMenu implements Menu {
    private record Button(int slot, Material icon, String name, String lore, String command) {}

    private static final int SIZE = 45;
    private static final List<Button> BUTTONS = List.of(
            new Button(11, Material.GOLD_INGOT, "game.name.slot", "hub.lore.slot", "casino slot"),
            new Button(12, Material.PAPER, "game.name.blackjack", "hub.lore.blackjack", "casino blackjack"),
            new Button(13, Material.CLOCK, "game.name.roulette", "hub.lore.roulette", "casino roulette"),
            new Button(14, Material.BOOK, "game.name.baccarat", "hub.lore.baccarat", "casino baccarat"),
            new Button(15, Material.MAP, "game.name.holdem", "hub.lore.holdem", "casino holdem"),
            new Button(20, Material.BONE_BLOCK, "game.name.sicbo", "hub.lore.sicbo", "casino sicbo"),
            new Button(21, Material.COMPASS, "game.name.bigsix", "hub.lore.bigsix", "casino bigsix"),
            new Button(22, Material.WHITE_CONCRETE, "game.name.craps", "hub.lore.craps", "casino craps"),
            new Button(23, Material.SADDLE, "game.name.race", "hub.lore.race", "casino race"),
            new Button(24, Material.ENDER_EYE, "game.name.keno", "hub.lore.keno", "casino keno"),
            new Button(37, Material.GOLD_NUGGET, "hub.bet", "hub.lore.bet", "casino bet"),
            new Button(38, Material.WRITABLE_BOOK, "hub.stats", "hub.lore.stats", "casino stats"),
            new Button(39, Material.GOLDEN_HELMET, "hub.top", "hub.lore.top", "casino top"),
            new Button(40, Material.DIAMOND, "hub.vip", "hub.lore.vip", "casino vip"),
            new Button(41, Material.SPYGLASS, "hub.odds", "hub.lore.odds", "casino odds"),
            new Button(42, Material.SHIELD, "hub.limit", "hub.lore.limit", "casino limit"));

    private final LuckyCasinoPlugin plugin;
    private final Player player;
    private final Inventory inventory;

    CasinoMenu(LuckyCasinoPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.inventory = Bukkit.createInventory(this, SIZE, plugin.lang().get(player, "hub.title"));
        draw();
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    void open() {
        player.openInventory(inventory);
        player.playSound(player, Sound.BLOCK_ENDER_CHEST_OPEN, 0.4f, 1.4f);
    }

    private void draw() {
        Lang lang = plugin.lang();
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, Slots.filler(i < 9 || i >= 36 ? Material.BLACK_STAINED_GLASS_PANE : Material.GREEN_STAINED_GLASS_PANE));
        }
        // Games on the green, the player's own things along the bottom.
        for (int i = 27; i < 36; i++) inventory.setItem(i, Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
        String balance = plugin.money() == null ? "-" : plugin.money().format(plugin.money().balance(player));
        String bet = plugin.money() == null ? "-" : plugin.money().format(plugin.chips().get(player));
        inventory.setItem(4, Slots.named(Material.SUNFLOWER, lang.get(player, "menu.balance", Lang.tag("amount", balance)),
                List.of(lang.get(player, "hub.lore.balance", Lang.tag("bet", bet)))));
        for (Button b : BUTTONS) {
            List<Component> lore = new ArrayList<>();
            for (String line : lang.raw(player, b.lore()).replace("<bet>", MiniText.escape(bet)).split("\n")) lore.add(MiniText.of(line));
            lore.add(lang.get(player, "hub.click"));
            inventory.setItem(b.slot(), Slots.named(b.icon(), lang.get(player, b.name()).colorIfAbsent(net.kyori.adventure.text.format.NamedTextColor.GOLD), lore));
        }
    }

    @Override
    public void click(int slot) {
        for (Button b : BUTTONS) {
            if (b.slot() != slot) continue;
            player.playSound(player, Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
            // On the next tick, out of the click: the command may open another menu.
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) return;
                player.closeInventory();
                player.performCommand(b.command());
            });
            return;
        }
    }

    @Override
    public void close() {}
}
