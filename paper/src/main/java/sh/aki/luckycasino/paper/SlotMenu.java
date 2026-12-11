package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.scheduler.BukkitTask;
import sh.aki.luckycasino.core.SlotRules;

/**
 * Slots in a chest menu. The 3×3 window sits at the top; the middle row is the line.
 * Closing the menu mid-spin pays out at once.
 */
final class SlotMenu implements Menu {
    private static final int[] COLUMNS = {3, 4, 5};
    private static final int JACKPOT = 27, SPIN = 31, BALANCE = 36, DOWN = 38, BET = 40, UP = 42, PAYS = 44;

    private final LuckyCasinoPlugin plugin;
    private final Slots slots;
    private final Player player;
    private final Inventory inventory;
    private Slots.Play play;
    private Reels reels;
    private BukkitTask task;
    private int[] shown;

    SlotMenu(LuckyCasinoPlugin plugin, Player player) {
        this.plugin = plugin;
        this.slots = plugin.slots();
        this.player = player;
        this.inventory = Bukkit.createInventory(this, 45, plugin.lang().get(player, "menu.title"));
        SlotRules rules = slots.settings().rules();
        shown = new int[rules.reels().size()];
        for (int i = 0; i < shown.length; i++) shown[i] = random(rules.reels().get(i).size());
        draw();
    }

    private static int random(int n) {
        return java.util.concurrent.ThreadLocalRandom.current().nextInt(n);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    void open() {
        player.openInventory(inventory);
    }

    private void draw() {
        for (int i = 0; i < 45; i++) inventory.setItem(i, Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
        inventory.setItem(11, Slots.filler(Material.RED_STAINED_GLASS_PANE));
        inventory.setItem(15, Slots.filler(Material.RED_STAINED_GLASS_PANE));
        drawReels();
        drawControls();
    }

    private void drawReels() {
        SlotRules rules = slots.settings().rules();
        int count = Math.min(COLUMNS.length, rules.reels().size());
        for (int reel = 0; reel < count; reel++) {
            for (int row = -1; row <= 1; row++) {
                String id = reels != null ? reels.symbol(reel, row) : rules.symbolAt(reel, shown[reel], row);
                inventory.setItem((row + 1) * 9 + COLUMNS[reel], slots.symbol(id));
            }
        }
    }

    private void drawControls() {
        Lang lang = plugin.lang();
        String bet = slots.money(slots.bet(player));
        inventory.setItem(SPIN, Slots.named(Material.LEVER, lang.get(player, "menu.spin"),
                List.of(lang.get(player, "menu.spin.lore", Lang.tag("bet", bet)))));
        inventory.setItem(BALANCE, Slots.named(Material.SUNFLOWER,
                lang.get(player, "menu.balance", Lang.tag("amount", slots.money(plugin.money().balance(player)))), List.of()));
        inventory.setItem(DOWN, Slots.named(Material.RED_STAINED_GLASS_PANE, lang.get(player, "menu.bet-down"), List.of()));
        inventory.setItem(BET, Slots.named(Material.GOLD_NUGGET, lang.get(player, "menu.bet", Lang.tag("bet", bet)),
                List.of(lang.get(player, "menu.bet.lore"))));
        inventory.setItem(UP, Slots.named(Material.LIME_STAINED_GLASS_PANE, lang.get(player, "menu.bet-up"), List.of()));
        List<Component> pays = new ArrayList<>();
        for (SlotRules.Pay pay : slots.settings().rules().pays()) {
            pays.add(Component.text(slots.line(player, pay.pattern()) + "  x" + pay.multiplier())
                    .color(net.kyori.adventure.text.format.NamedTextColor.GRAY)
                    .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        }
        inventory.setItem(PAYS, Slots.named(Material.BOOK, lang.get(player, "menu.pays"), pays));
        Jackpot jackpot = plugin.jackpot();
        if (jackpot.enabled()) {
            inventory.setItem(JACKPOT, Slots.named(Material.GOLD_BLOCK, lang.get(player, "jackpot.menu",
                    Lang.tag("amount", slots.money(jackpot.pool()))), List.of(lang.get(player, "jackpot.menu.lore"))));
        }
    }

    @Override
    public void click(int slot) {
        if (play != null) return;
        switch (slot) {
            case SPIN -> spin();
            case DOWN, UP -> {
                slots.changeBet(player, slot == UP ? 1 : -1);
                player.playSound(player, Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
                drawControls();
            }
            default -> { }
        }
    }

    private void spin() {
        play = slots.start(player);
        if (play == null) return;
        player.playSound(player, Sound.BLOCK_LEVER_CLICK, 1f, 1f);
        reels = new Reels(play.rules, play.spin.stops());
        drawControls();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    private void tick() {
        int stopped = reels.tick();
        drawReels();
        for (int i = 0; i < reels.count(); i++) {
            if ((stopped & 1 << i) != 0) Slots.reelStop(player, i);
        }
        if (stopped == 0) player.playSound(player, Sound.BLOCK_NOTE_BLOCK_HAT, 0.25f, 1.6f);
        if (reels.done()) end();
    }

    private void end() {
        if (task != null) task.cancel();
        task = null;
        play.settle();
        for (int i = 0; i < shown.length; i++) shown[i] = play.spin.stops()[i];
        play = null;
        reels = null;
        drawControls();
    }

    @Override
    public void close() {
        if (play == null) return;
        reels.finish();
        end();
    }
}
