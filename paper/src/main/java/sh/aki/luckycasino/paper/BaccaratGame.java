package sh.aki.luckycasino.paper;

import org.bukkit.entity.Player;
import sh.aki.luckycasino.core.baccarat.Baccarat;
import sh.aki.luckycasino.core.baccarat.BaccaratBet;
import sh.aki.luckycasino.core.blackjack.Shoe;

/** Baccarat (punto banco) from an eight-deck shoe. */
final class BaccaratGame extends SharedGame<BaccaratBet, Baccarat.Coup> {
    private Shoe shoe;

    BaccaratGame(LuckyCasinoPlugin plugin) {
        super(plugin);
    }

    @Override
    String id() {
        return "baccarat";
    }

    @Override
    Settings.TableGameSettings settings() {
        return plugin.settings().baccarat();
    }

    @Override
    Baccarat.Coup draw() {
        if (shoe == null) shoe = new Shoe(8, 0.9, random);
        if (shoe.due()) shoe.shuffle();
        return Baccarat.deal(shoe);
    }

    @Override
    String describe(Player p, Baccarat.Coup c) {
        String winner = plugin.lang().raw(p, "baccarat.wins." + c.winner().name().toLowerCase(java.util.Locale.ROOT));
        return "<aqua>" + plugin.lang().raw(p, "baccarat.bet.player") + " " + c.playerPoints() + "</aqua> <gray>-</gray> <red>"
                + plugin.lang().raw(p, "baccarat.bet.banker") + " " + c.bankerPoints() + "</red> <white>" + winner;
    }

    @Override
    String pays(BaccaratBet bet) {
        return switch (bet) {
            case PLAYER -> "1:1";
            case BANKER -> "0.95:1";
            case TIE -> "8:1";
            case PLAYER_PAIR, BANKER_PAIR -> "11:1";
        };
    }
}
