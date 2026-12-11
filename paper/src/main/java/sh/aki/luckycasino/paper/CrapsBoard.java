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

    /**
     * Laid out like one end of the table: the place numbers at the top with big 6 and 8 at the sides, come, the
     * field and don't come, the hardways and one-roll bets of the middle, then pass and don't pass at the bottom.
     */
    @Override
    protected CrapsBet betAt(int slot) {
        return switch (slot) {
            case 0 -> new CrapsBet(CrapsBet.Type.BIG, 6);
            case 1 -> new CrapsBet(CrapsBet.Type.PLACE, 4);
            case 2 -> new CrapsBet(CrapsBet.Type.PLACE, 5);
            case 3 -> new CrapsBet(CrapsBet.Type.PLACE, 6);
            case 5 -> new CrapsBet(CrapsBet.Type.PLACE, 8);
            case 6 -> new CrapsBet(CrapsBet.Type.PLACE, 9);
            case 7 -> new CrapsBet(CrapsBet.Type.PLACE, 10);
            case 8 -> new CrapsBet(CrapsBet.Type.BIG, 8);
            case 10 -> CrapsBet.of(CrapsBet.Type.COME);
            case 13 -> CrapsBet.of(CrapsBet.Type.FIELD);
            case 16 -> CrapsBet.of(CrapsBet.Type.DONT_COME);
            case 19 -> new CrapsBet(CrapsBet.Type.HARD, 4);
            case 20 -> new CrapsBet(CrapsBet.Type.HARD, 6);
            case 22 -> CrapsBet.of(CrapsBet.Type.ANY_SEVEN);
            case 24 -> new CrapsBet(CrapsBet.Type.HARD, 8);
            case 25 -> new CrapsBet(CrapsBet.Type.HARD, 10);
            case 28 -> CrapsBet.of(CrapsBet.Type.ACES);
            case 29 -> CrapsBet.of(CrapsBet.Type.ACE_DEUCE);
            case 31 -> CrapsBet.of(CrapsBet.Type.ANY_CRAPS);
            case 33 -> CrapsBet.of(CrapsBet.Type.YO);
            case 34 -> CrapsBet.of(CrapsBet.Type.BOXCARS);
            case 37 -> CrapsBet.of(CrapsBet.Type.PASS);
            case 43 -> CrapsBet.of(CrapsBet.Type.DONT_PASS);
            default -> null;
        };
    }

    /** Come bets moved to a number show on that place number; odds show on their line. */
    @Override
    protected void moreLore(CrapsBet bet, java.util.Map<CrapsBet, Long> mine, List<Component> lore) {
        Lang lang = plugin.lang();
        java.util.List<CrapsBet> extra = new java.util.ArrayList<>();
        switch (bet.type()) {
            case PLACE -> {
                extra.add(new CrapsBet(CrapsBet.Type.COME, bet.number()));
                extra.add(new CrapsBet(CrapsBet.Type.DONT_COME, bet.number()));
            }
            case PASS -> mine.keySet().stream().filter(b -> b.type() == CrapsBet.Type.PASS_ODDS).forEach(extra::add);
            case DONT_PASS -> mine.keySet().stream().filter(b -> b.type() == CrapsBet.Type.DONT_PASS_ODDS).forEach(extra::add);
            default -> { }
        }
        for (CrapsBet b : extra) {
            Long amount = mine.get(b);
            if (amount != null) lore.add(lang.get(player, "craps.riding", Lang.tag("name", game.name(player, b)), Lang.tag("bet", game.money(amount))));
        }
        if ((bet.type() == CrapsBet.Type.PASS || bet.type() == CrapsBet.Type.DONT_PASS) && mine.containsKey(bet) && ((CrapsGame) game).point(book) != 0) {
            lore.add(lang.get(player, "craps.odds-hint"));
        }
    }

    static Material material(CrapsBet bet) {
        return switch (bet.type()) {
            case PASS, COME, PASS_ODDS -> Material.WHITE_CONCRETE;
            case DONT_PASS, DONT_COME, DONT_PASS_ODDS -> Material.BLACK_CONCRETE;
            case BIG -> Material.RED_TERRACOTTA;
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
