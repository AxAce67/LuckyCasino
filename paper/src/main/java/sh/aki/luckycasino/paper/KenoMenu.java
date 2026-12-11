package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import sh.aki.luckycasino.core.keno.Keno;

/**
 * Keno in a chest menu: the 80 numbers on two pages of five rows of eight; the right column turns the page and
 * lists the draw, the bottom row holds the bet, quick pick, the pay table and the draw. The drawn numbers light up
 * one by one; closing the menu settles at once. Opened from a keno machine, the machine's screen shows the draw too.
 */
final class KenoMenu implements Menu {
    static final int BALANCE = 8, PAGE = 17, DRAWN = 26, QUICK = 45, CLEAR = 46, DOWN = 48, BET = 49, UP = 50, PAYS = 52, PLAY = 53;
    static final int STEP = 4;

    private final LuckyCasinoPlugin plugin;
    private final KenoGame keno;
    private final Player player;
    private final Inventory inventory;
    private KenoGame.Play play;
    /** The draw shown on the board, and how much of it is out so far. */
    private int[] shown = new int[0];
    private int out;
    private BukkitTask task;
    /** 0: numbers 1 to 40; 1: 41 to 80. */
    private int page;
    private final KenoMachine machine;

    KenoMenu(LuckyCasinoPlugin plugin, Player player) {
        this(plugin, player, null);
    }

    KenoMenu(LuckyCasinoPlugin plugin, Player player, KenoMachine machine) {
        this.machine = machine;
        this.plugin = plugin;
        this.keno = plugin.keno();
        this.player = player;
        this.inventory = Bukkit.createInventory(this, 54, plugin.lang().get(player, "keno.menu.title"));
        draw();
    }

    /** The slot of a number on its page. */
    static int slot(int number) {
        int i = (number - 1) % 40;
        return i / 8 * 9 + i % 8;
    }

    static int pageOf(int number) {
        return (number - 1) / 40;
    }

    private int number(int slot) {
        return slot % 9 < 8 && slot / 9 < 5 ? page * 40 + slot / 9 * 8 + slot % 9 + 1 : 0;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    void open() {
        player.openInventory(inventory);
    }

    private boolean drawn(int n) {
        for (int i = 0; i < out; i++) if (shown[i] == n) return true;
        return false;
    }

    private void draw() {
        Lang lang = plugin.lang();
        var marks = play != null ? play.marks : keno.picks(player);
        for (int n = page * 40 + 1; n <= page * 40 + 40; n++) {
            boolean mark = marks.contains(n), hit = drawn(n);
            Material m = mark && hit ? Material.GOLD_BLOCK : hit ? Material.LIGHT_BLUE_CONCRETE : mark ? Material.LIME_CONCRETE : Material.PAPER;
            String key = mark && hit ? "keno.number.hit" : hit ? "keno.number.drawn" : mark ? "keno.number.marked" : "keno.number";
            ItemStack item = Slots.named(m, lang.get(player, key, Lang.tag("n", n)), List.of());
            // Stacks go to 99 with a larger limit, so 65 to 80 show their number too.
            item.editMeta(meta -> meta.setMaxStackSize(99));
            item.setAmount(n);
            inventory.setItem(slot(n), item);
        }
        for (int row = 0; row < 5; row++) inventory.setItem(row * 9 + 8, Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
        for (int s = 45; s < 54; s++) inventory.setItem(s, Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
        String money = plugin.money().format(plugin.money().balance(player));
        inventory.setItem(BALANCE, Slots.named(Material.SUNFLOWER, lang.get(player, "menu.balance", Lang.tag("amount", money)), List.of()));
        int other = 0;
        for (int n : marks) if (pageOf(n) != page) other++;
        inventory.setItem(PAGE, Slots.named(Material.MAP, lang.get(player, "keno.page", Lang.tag("from", page * 40 + 1), Lang.tag("to", page * 40 + 40)),
                List.of(lang.get(player, "keno.page.lore", Lang.tag("marked", other)))));
        List<Component> drawnLore = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < out; i++) {
            int n = shown[i];
            line.append(marks.contains(n) ? "<gold><b>" + n + "</b></gold>" : "<aqua>" + n + "</aqua>").append(' ');
            if (i % 10 == 9) {
                drawnLore.add(MiniText.of(line.toString().trim()));
                line.setLength(0);
            }
        }
        if (!line.isEmpty()) drawnLore.add(MiniText.of(line.toString().trim()));
        int hits = 0;
        for (int i = 0; i < out; i++) if (marks.contains(shown[i])) hits++;
        inventory.setItem(DRAWN, Slots.named(Material.SNOWBALL, lang.get(player, "keno.drawn", Lang.tag("n", out), Lang.tag("hits", hits)), drawnLore));
        inventory.setItem(QUICK, Slots.named(Material.ENDER_EYE, lang.get(player, "keno.quick"), List.of(lang.get(player, "keno.quick.lore"))));
        inventory.setItem(CLEAR, Slots.named(Material.BARRIER, lang.get(player, "keno.clear"), List.of()));
        String bet = plugin.money().format(keno.bet(player));
        inventory.setItem(DOWN, Slots.named(Material.RED_STAINED_GLASS_PANE, lang.get(player, "menu.bet-down"), List.of()));
        inventory.setItem(BET, Slots.named(Material.GOLD_NUGGET, lang.get(player, "menu.bet", Lang.tag("bet", bet)), List.of()));
        inventory.setItem(UP, Slots.named(Material.LIME_STAINED_GLASS_PANE, lang.get(player, "menu.bet-up"), List.of()));
        inventory.setItem(PAYS, Slots.named(Material.BOOK, lang.get(player, "keno.pays", Lang.tag("picks", marks.size())), pays(marks.size())));
        Component go = play != null ? lang.get(player, "keno.drawing")
                : lang.get(player, "keno.play", Lang.tag("picks", marks.size()));
        inventory.setItem(PLAY, Slots.named(play != null ? Material.CLOCK : Material.LEVER, go, List.of(lang.get(player, "menu.spin.lore",
                Lang.tag("bet", bet)))));
    }

    private List<Component> pays(int picks) {
        List<Component> out = new ArrayList<>();
        if (picks == 0) {
            out.add(plugin.lang().get(player, "keno.pays.none"));
            return out;
        }
        for (int h = picks; h >= 0; h--) {
            long t = Keno.tenths(picks, h);
            if (t == 0) continue;
            String x = t % 10 == 0 ? Long.toString(t / 10) : (t / 10) + "." + (t % 10);
            out.add(plugin.lang().get(player, "keno.pays.line", Lang.tag("hits", h), Lang.tag("x", x)));
        }
        out.add(plugin.lang().get(player, "keno.pays.return", Lang.tag("return", Settings.percent(Keno.returned(picks)))));
        return out;
    }

    @Override
    public void click(int slot) {
        click(slot, ClickType.LEFT);
    }

    @Override
    public void click(int slot, ClickType type) {
        if (slot == PAGE) {
            page = 1 - page;
            player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, 0.6f, 1.2f);
            draw();
            return;
        }
        if (play != null) return;
        int n = number(slot);
        if (n > 0) {
            if (out > 0) clearBoard();
            if (!keno.toggle(player, n)) {
                plugin.lang().send(player, "keno.full", Lang.tag("max", Keno.MAX_PICKS));
                player.playSound(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.8f);
                return;
            }
            player.playSound(player, Sound.UI_BUTTON_CLICK, 0.5f, 1.4f);
            draw();
            return;
        }
        switch (slot) {
            case QUICK -> {
                int count = keno.picks(player).isEmpty() ? 5 : keno.picks(player).size();
                if (type.isRightClick()) count = Math.min(Keno.MAX_PICKS, count % Keno.MAX_PICKS + 1);
                clearBoard();
                keno.quickPick(player, count);
                player.playSound(player, Sound.ENTITY_ITEM_PICKUP, 0.5f, 1.2f);
            }
            case CLEAR -> {
                clearBoard();
                keno.picks(player).clear();
            }
            case DOWN, UP -> {
                keno.changeBet(player, slot == UP ? 1 : -1);
                player.playSound(player, Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
            }
            case PLAY -> start();
            default -> { return; }
        }
        draw();
    }

    private void clearBoard() {
        shown = new int[0];
        out = 0;
    }

    private void start() {
        clearBoard();
        play = keno.start(player);
        if (play == null) return;
        shown = play.drawn;
        player.playSound(player, Sound.BLOCK_LEVER_CLICK, 1f, 1f);
        if (machine != null) machine.show(play, STEP);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, STEP, STEP);
    }

    private void tick() {
        out++;
        boolean hit = play.marks.contains(shown[out - 1]);
        player.playSound(player, hit ? Sound.BLOCK_NOTE_BLOCK_BELL : Sound.BLOCK_NOTE_BLOCK_HAT, hit ? 0.8f : 0.4f, hit ? 1.6f : 1.2f);
        if (out >= shown.length) end();
        else draw();
    }

    private void end() {
        if (task != null) task.cancel();
        task = null;
        out = shown.length;
        KenoGame.Play p = play;
        play = null;
        p.settle();
        draw();
    }

    @Override
    public void close() {
        if (play != null) end();
    }
}
