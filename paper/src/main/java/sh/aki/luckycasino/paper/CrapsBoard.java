package sh.aki.luckycasino.paper;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import sh.aki.luckycasino.core.craps.Craps;
import sh.aki.luckycasino.core.craps.CrapsBet;

/**
 * Craps in a chest menu: the line bets and the field on top, the place bets, the hardways, the one-roll bets;
 * the two dice and the point in the bottom row.
 */
final class CrapsBoard extends SharedBoard<CrapsBet, Craps.Roll> {
    private static final int[] DICE = {45, 46};
    private static final int PUCK = 47;
    private int[] faces;

    CrapsBoard(LuckyCasinoPlugin plugin, Player player, Book<CrapsBet, Craps.Roll> book, Supplier<Component> status, Runnable ready) {
        super(plugin, plugin.craps(), player, book, status, ready);
        if (shown != null) faces = new int[] {shown.a(), shown.b()};
    }

    @Override
    protected CrapsBet betAt(int slot) {
        return switch (slot) {
            case 1 -> CrapsBet.of(CrapsBet.Type.PASS);
            case 4 -> CrapsBet.of(CrapsBet.Type.FIELD);
            case 7 -> CrapsBet.of(CrapsBet.Type.DONT_PASS);
            case 10 -> new CrapsBet(CrapsBet.Type.PLACE, 4);
            case 11 -> new CrapsBet(CrapsBet.Type.PLACE, 5);
            case 12 -> new CrapsBet(CrapsBet.Type.PLACE, 6);
            case 14 -> new CrapsBet(CrapsBet.Type.PLACE, 8);
            case 15 -> new CrapsBet(CrapsBet.Type.PLACE, 9);
            case 16 -> new CrapsBet(CrapsBet.Type.PLACE, 10);
            case 20 -> new CrapsBet(CrapsBet.Type.HARD, 4);
            case 21 -> new CrapsBet(CrapsBet.Type.HARD, 6);
            case 23 -> new CrapsBet(CrapsBet.Type.HARD, 8);
            case 24 -> new CrapsBet(CrapsBet.Type.HARD, 10);
            case 28 -> CrapsBet.of(CrapsBet.Type.ANY_SEVEN);
            case 29 -> CrapsBet.of(CrapsBet.Type.ANY_CRAPS);
            case 30 -> CrapsBet.of(CrapsBet.Type.YO);
            case 32 -> CrapsBet.of(CrapsBet.Type.ACES);
            case 33 -> CrapsBet.of(CrapsBet.Type.ACE_DEUCE);
            case 34 -> CrapsBet.of(CrapsBet.Type.BOXCARS);
            default -> null;
        };
    }

    static Material material(CrapsBet bet) {
        return switch (bet.type()) {
            case PASS -> Material.WHITE_CONCRETE;
            case DONT_PASS -> Material.BLACK_CONCRETE;
            case FIELD -> Material.YELLOW_CONCRETE;
            case PLACE -> Material.LIGHT_BLUE_CONCRETE;
            case HARD -> Material.MAGENTA_CONCRETE;
            case ANY_SEVEN, ANY_CRAPS -> Material.RED_CONCRETE;
            default -> Material.ORANGE_CONCRETE;
        };
    }

    @Override
    protected ItemStack cell(CrapsBet bet) {
        ItemStack item = Slots.named(material(bet), plugin.lang().get(player, "roulette.cell", Lang.tag("name", game.name(player, bet))), List.of());
        if (bet.number() > 0) item.setAmount(bet.number());
        return item;
    }

    @Override
    protected void drawDisplay() {
        for (int i = 0; i < 45; i++) if (betAt(i) == null) inventory.setItem(i, Slots.filler(Material.GREEN_STAINED_GLASS_PANE));
        for (int i = 0; i < 2; i++) {
            inventory.setItem(DICE[i], faces == null ? Slots.filler(Material.BLACK_STAINED_GLASS_PANE) : die(faces[i]));
        }
        int point = ((CrapsGame) game).point(book);
        ItemStack puck = point == 0 ? Slots.named(Material.BLACK_CONCRETE, plugin.lang().get(player, "craps.puck.off"), List.of())
                : Slots.named(Material.WHITE_CONCRETE, plugin.lang().get(player, "craps.puck.on", Lang.tag("n", point)), List.of());
        if (point > 0) puck.setAmount(point);
        inventory.setItem(PUCK, puck);
    }

    private ItemStack die(int n) {
        ItemStack item = Blackjack.picture(plugin.settings().blackjack().cardItem(), Settings.dieModel(n),
                MiniText.of("<white>" + SicBoGame.FACES[n] + " " + n).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        item.setAmount(n);
        return item;
    }

    @Override
    protected void animate(Craps.Roll r, Runnable done) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < 16; i++) {
            seq.then(i < 10 ? 2 : 3 + (i - 10), () -> {
                faces = new int[] {rnd.nextInt(6) + 1, rnd.nextInt(6) + 1};
                player.playSound(player, Sound.BLOCK_BAMBOO_HIT, 0.4f, 1.4f);
                draw();
            });
        }
        seq.then(5, () -> {
            faces = new int[] {r.a(), r.b()};
            player.playSound(player, Sound.BLOCK_WOOD_PLACE, 0.8f, 1.0f);
            draw();
        });
        seq.then(12, done);
    }

    @Override
    void showResult(Craps.Roll r) {
        faces = new int[] {r.a(), r.b()};
        super.showResult(r);
    }
}
