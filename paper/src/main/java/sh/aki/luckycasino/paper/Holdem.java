package sh.aki.luckycasino.paper;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import sh.aki.luckycasino.core.blackjack.Card;
import sh.aki.luckycasino.core.blackjack.Shoe;
import sh.aki.luckycasino.core.holdem.CasinoHoldem;
import sh.aki.luckycasino.core.holdem.PokerHand;

/** Casino hold'em shared by the menu and the tables: antes, a fresh deck each hand, paying out. */
final class Holdem {
    private final LuckyCasinoPlugin plugin;
    private final SecureRandom random = new SecureRandom();

    Holdem(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
    }

    Settings.HoldemSettings settings() {
        return plugin.settings().holdem();
    }

    long ante(Player p) {
        return plugin.chips().get(p);
    }

    long changeAnte(Player p, int by) {
        return plugin.chips().step(p, by);
    }

    void forget(Player p) {
    }

    String money(double amount) {
        return plugin.money().format(amount);
    }

    /** One deck, shuffled: every hand starts from a full deck. */
    Shoe deck() {
        return new Shoe(1, 0.5, random);
    }

    String handName(net.kyori.adventure.audience.Audience p, PokerHand.Value v) {
        return plugin.lang().raw(p, "holdem.hand." + v.category().name().toLowerCase(Locale.ROOT).replace('_', '-'));
    }

    /**
     * Settles one player's hand: pays what comes back, counts it, and tells them. The ante (and the
     * call, if they called) were taken already.
     */
    record Settlement(CasinoHoldem.Result result, boolean deposited) {}

    Settlement settle(OfflinePlayer p, List<Card> hole, List<Card> dealer, List<Card> board, long ante, boolean called) {
        CasinoHoldem.Result r = CasinoHoldem.settle(hole, dealer, board, ante, called);
        long staked = called ? 3 * ante : ante;
        if (!plugin.payout(p, "holdem", staked, r.back())) return new Settlement(r, false);
        Player online = p.getPlayer();
        if (online != null) {
            Lang lang = plugin.lang();
            String key = "holdem.result." + r.outcome().name().toLowerCase(Locale.ROOT).replace('_', '-');
            lang.send(online, key, Lang.tag("hand", handName(online, r.player())), Lang.tag("dealer", handName(online, r.dealer())),
                    Lang.tag("amount", money(r.back())), Lang.tag("net", money(Math.abs(r.back() - staked))),
                    Lang.tag("sign", r.back() >= staked ? "+" : "-"), Lang.tag("bet", money(staked)),
                    lang.money(online, staked, r.back(), this::money));
            boolean good = r.back() > staked;
            online.playSound(online, good ? Sound.ENTITY_PLAYER_LEVELUP : Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, good ? 1.3f : 0.8f);
        }
        return new Settlement(r, true);
    }
}
