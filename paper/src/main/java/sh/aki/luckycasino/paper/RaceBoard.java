package sh.aki.luckycasino.paper;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import sh.aki.luckycasino.core.race.HorseRace;

/** Horse racing in a chest menu: one row per horse, its bet on the left and its lane running to the finish. */
final class RaceBoard extends SharedBoard<HorseRace.Bet, HorseRace.Result> {
    private static final int LANE = 7;
    /** Where each horse is in its lane, 0 to {@link #LANE}. */
    private final int[] at = new int[HorseRace.HORSES];

    RaceBoard(LuckyCasinoPlugin plugin, Player player, Book<HorseRace.Bet, HorseRace.Result> book, Supplier<Component> status, Runnable ready) {
        super(plugin, plugin.race(), player, book, status, ready);
        if (shown != null) finish(shown);
    }

    @Override
    protected HorseRace.Bet betAt(int slot) {
        return slot % 9 == 0 && slot / 9 < HorseRace.HORSES ? new HorseRace.Bet(slot / 9) : null;
    }

    @Override
    protected ItemStack cell(HorseRace.Bet bet) {
        ItemStack item = Slots.named(RaceGame.PLAIN[bet.horse()], MiniText.of(((RaceGame) game).horse(player, bet.horse()))
                .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false), List.of());
        item.setAmount(bet.horse() + 1);
        return item;
    }

    @Override
    protected void drawDisplay() {
        for (int row = 0; row < HorseRace.HORSES; row++) {
            for (int k = 0; k <= LANE; k++) {
                int slot = row * 9 + 1 + k;
                if (k == at[row]) {
                    ItemStack horse = Slots.named(Material.SADDLE, MiniText.of(((RaceGame) game).horse(player, row)), List.of());
                    inventory.setItem(slot, horse);
                } else {
                    inventory.setItem(slot, Slots.filler(k == LANE ? Material.WHITE_STAINED_GLASS_PANE : Material.BROWN_STAINED_GLASS_PANE));
                }
            }
        }
    }

    @Override
    protected void animate(HorseRace.Result r, Runnable done) {
        long seed = ThreadLocalRandom.current().nextLong();
        java.util.Arrays.fill(at, 0);
        int steps = 40;
        for (int s = 1; s <= steps; s++) {
            float t = (float) s / steps;
            seq.then(3, () -> {
                for (int h = 0; h < HorseRace.HORSES; h++) at[h] = Math.min(LANE, Math.round(RaceGame.progress(r, h, t, seed) * LANE));
                player.playSound(player, Sound.ENTITY_HORSE_GALLOP, 0.25f, 1.2f);
                draw();
            });
        }
        seq.then(4, () -> {
            finish(r);
            player.playSound(player, Sound.BLOCK_BELL_USE, 0.7f, 1.2f);
            draw();
        });
        seq.then(12, done);
    }

    private void finish(HorseRace.Result r) {
        for (int h = 0; h < HorseRace.HORSES; h++) at[h] = Math.max(0, LANE - r.place(h));
    }

    @Override
    void showResult(HorseRace.Result r) {
        finish(r);
        super.showResult(r);
    }
}
