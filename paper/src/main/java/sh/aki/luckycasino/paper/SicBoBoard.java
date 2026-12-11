package sh.aki.luckycasino.paper;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import sh.aki.luckycasino.core.sicbo.Dice;
import sh.aki.luckycasino.core.sicbo.SicBoBet;

/**
 * Sic bo in a chest menu, on two pages: the main bets (small, big, odd, even, doubles, triples,
 * totals), then the combinations and single numbers. The three dice sit in the bottom row.
 */
final class SicBoBoard extends SharedBoard<SicBoBet, Dice> {
    private static final int PAGE = 48;
    private static final int[] DICE = {45, 46, 47};
    private int page;
    /** The faces showing: the result, or tumbling while it plays out. */
    private int[] faces;

    SicBoBoard(LuckyCasinoPlugin plugin, Player player, Book<SicBoBet, Dice> book, Supplier<Component> status, Runnable ready) {
        super(plugin, plugin.sicbo(), player, book, status, ready);
        if (shown != null) faces = shown.values();
    }

    @Override
    protected SicBoBet betAt(int slot) {
        if (page == 0) {
            switch (slot) {
                case 0: return SicBoBet.of(SicBoBet.Type.SMALL);
                case 1: return SicBoBet.of(SicBoBet.Type.ODD);
                case 4: return SicBoBet.of(SicBoBet.Type.ANY_TRIPLE);
                case 7: return SicBoBet.of(SicBoBet.Type.EVEN);
                case 8: return SicBoBet.of(SicBoBet.Type.BIG);
                default: break;
            }
            if (slot >= 10 && slot <= 15) return SicBoBet.of(SicBoBet.Type.DOUBLE, slot - 9);
            if (slot >= 19 && slot <= 24) return SicBoBet.of(SicBoBet.Type.TRIPLE, slot - 18);
            if (slot >= 27 && slot <= 35) return SicBoBet.of(SicBoBet.Type.TOTAL, slot - 23);
            if (slot >= 38 && slot <= 42) return SicBoBet.of(SicBoBet.Type.TOTAL, slot - 25);
            return null;
        }
        // Combinations in two rows (1-2 ... 1-6, 2-3 ... 2-6 / 3-4 ... 5-6), the singles below.
        if (slot < 18) {
            int i = slot;
            int k = 0;
            for (int a = 1; a <= 6; a++) {
                for (int b = a + 1; b <= 6; b++) {
                    if (k == i) return SicBoBet.combination(a, b);
                    k++;
                }
            }
            return null;
        }
        if (slot >= 28 && slot <= 33) return SicBoBet.of(SicBoBet.Type.SINGLE, slot - 27);
        return null;
    }

    @Override
    protected ItemStack cell(SicBoBet bet) {
        Material m = switch (bet.type()) {
            case SMALL, BIG -> Material.ORANGE_CONCRETE;
            case ODD, EVEN -> Material.YELLOW_CONCRETE;
            case ANY_TRIPLE -> Material.GOLD_BLOCK;
            case TRIPLE -> Material.PURPLE_CONCRETE;
            case DOUBLE -> Material.MAGENTA_CONCRETE;
            case TOTAL -> Material.CYAN_CONCRETE;
            case COMBINATION -> Material.LIGHT_BLUE_CONCRETE;
            case SINGLE -> Material.WHITE_CONCRETE;
        };
        ItemStack item = Slots.named(m, plugin.lang().get(player, "roulette.cell", Lang.tag("name", game.name(player, bet))), List.of());
        int count = switch (bet.type()) {
            case TOTAL, TRIPLE, DOUBLE, SINGLE -> bet.a();
            default -> 1;
        };
        item.setAmount(count);
        return item;
    }

    @Override
    protected void drawDisplay() {
        for (int i = 0; i < 45; i++) if (betAt(i) == null) inventory.setItem(i, Slots.filler(Material.GREEN_STAINED_GLASS_PANE));
        for (int i = 0; i < 3; i++) {
            inventory.setItem(DICE[i], faces == null ? Slots.filler(Material.BLACK_STAINED_GLASS_PANE) : die(faces[i]));
        }
        inventory.setItem(PAGE, Slots.named(Material.BOOK, plugin.lang().get(player, page == 0 ? "sicbo.page.more" : "sicbo.page.main"), List.of()));
    }

    /** A die in the menu: the pack's picture, and the count shows the number without it. */
    ItemStack die(int n) {
        ItemStack item = Blackjack.picture(plugin.settings().blackjack().cardItem(), Settings.dieModel(n),
                MiniText.of("<white>" + SicBoGame.FACES[n] + " " + n).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        item.setAmount(n);
        return item;
    }

    @Override
    protected void clickOther(int slot, ClickType type) {
        if (slot == PAGE) {
            page = 1 - page;
            player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, 0.6f, 1.2f);
            draw();
        }
    }

    @Override
    protected void animate(Dice d, Runnable done) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < 24; i++) {
            seq.then(i < 16 ? 2 : 3 + (i - 16), () -> {
                faces = new int[] {r.nextInt(6) + 1, r.nextInt(6) + 1, r.nextInt(6) + 1};
                player.playSound(player, Sound.BLOCK_BAMBOO_HIT, 0.4f, 1.6f);
                draw();
            });
        }
        seq.then(6, () -> {
            faces = d.values();
            player.playSound(player, Sound.BLOCK_WOOD_PLACE, 0.8f, 1.0f);
            draw();
        });
        seq.then(14, done);
    }

    @Override
    void showResult(Dice d) {
        faces = d.values();
        super.showResult(d);
    }
}
