package sh.aki.luckycasino.paper;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import sh.aki.luckycasino.core.bigsix.BigSix;

/** The big six wheel in a chest menu: a strip of the wheel runs under the pointer; the seven bets below. */
final class BigSixBoard extends SharedBoard<BigSix.Segment, BigSix.Segment> {
    private static final int POINTER = 4, STRIP = 9, BETS = 28;
    /** The wheel position under the pointer. */
    private int at;

    BigSixBoard(LuckyCasinoPlugin plugin, Player player, Book<BigSix.Segment, BigSix.Segment> book, Supplier<Component> status, Runnable ready) {
        super(plugin, plugin.bigsix(), player, book, status, ready);
        at = book.history().isEmpty() ? 0 : place(book.history().getFirst());
    }

    /**
     * Where on the wheel to show {@code s}: the last spin's place if that is what it drew, else the first place with
     * that segment (another table or menu may have spun since, and the last place belongs to it).
     */
    private int place(BigSix.Segment s) {
        int last = ((BigSixGame) game).lastIndex;
        return BigSix.WHEEL.get(last) == s ? last : BigSix.WHEEL.indexOf(s);
    }

    @Override
    protected BigSix.Segment betAt(int slot) {
        int i = slot - BETS;
        return i >= 0 && i < 7 ? BigSix.Segment.values()[i] : null;
    }

    static Material material(BigSix.Segment s) {
        return switch (s) {
            case ONE -> Material.YELLOW_CONCRETE;
            case TWO -> Material.LIGHT_BLUE_CONCRETE;
            case FIVE -> Material.MAGENTA_CONCRETE;
            case TEN -> Material.LIME_CONCRETE;
            case TWENTY -> Material.ORANGE_CONCRETE;
            case JOKER -> Material.CARVED_PUMPKIN;
            case LOGO -> Material.NETHER_STAR;
        };
    }

    private ItemStack segment(BigSix.Segment s) {
        ItemStack item = Slots.named(material(s), MiniText.of(BigSixGame.colour(s) + plugin.lang().raw(player, "bigsix.bet." + s.id()))
                .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false), List.of());
        item.setAmount(Math.min(s.pays, 64));
        return item;
    }

    @Override
    protected ItemStack cell(BigSix.Segment bet) {
        return segment(bet);
    }

    @Override
    protected void drawDisplay() {
        for (int i = 0; i < 45; i++) if (betAt(i) == null) inventory.setItem(i, Slots.filler(Material.GREEN_STAINED_GLASS_PANE));
        inventory.setItem(POINTER, Slots.named(Material.POINTED_DRIPSTONE, plugin.lang().get(player, "bigsix.pointer"), List.of()));
        for (int k = 0; k < 9; k++) {
            int i = Math.floorMod(at + k - 4, BigSix.WHEEL.size());
            inventory.setItem(STRIP + k, segment(BigSix.WHEEL.get(i)));
        }
        for (int i = EXTRA; i < DOWN; i++) inventory.setItem(i, Slots.filler(Material.BLACK_STAINED_GLASS_PANE));
    }

    @Override
    protected void animate(BigSix.Segment s, Runnable done) {
        int target = ((BigSixGame) game).lastIndex;
        int start = ThreadLocalRandom.current().nextInt(BigSix.WHEEL.size());
        at = start;
        int steps = 54 * 2 + Math.floorMod(target - start, 54);
        for (int i = 1; i <= steps; i++) {
            int left = steps - i;
            seq.then(left > 30 ? 1 : 1 + (30 - left) / 6, () -> {
                at = Math.floorMod(at + 1, 54);
                player.playSound(player, Sound.BLOCK_NOTE_BLOCK_HAT, 0.3f, 1.4f);
                draw();
            });
        }
        seq.then(12, done);
    }

    @Override
    void showResult(BigSix.Segment s) {
        at = place(s);
        super.showResult(s);
    }
}
