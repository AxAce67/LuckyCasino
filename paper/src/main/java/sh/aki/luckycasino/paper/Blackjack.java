package sh.aki.luckycasino.paper;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import sh.aki.luckycasino.core.blackjack.BasicStrategy;
import sh.aki.luckycasino.core.blackjack.BlackjackRound;
import sh.aki.luckycasino.core.blackjack.BlackjackRound.Action;
import sh.aki.luckycasino.core.blackjack.BlackjackRound.Outcome;
import sh.aki.luckycasino.core.blackjack.BlackjackRules;
import sh.aki.luckycasino.core.blackjack.Card;
import sh.aki.luckycasino.core.blackjack.Hand;
import sh.aki.luckycasino.core.blackjack.Shoe;

/** Blackjack shared by the menu and the tables: bets, cards, paying out and the move buttons. */
final class Blackjack {
    /** A game a player is in, menu or table, that takes their moves. */
    interface Game {
        void act(Player p, Action a);
    }

    private final LuckyCasinoPlugin plugin;
    private final SecureRandom random = new SecureRandom();
    private final Map<UUID, Integer> betIndex = new HashMap<>();
    private final Map<UUID, Game> seated = new HashMap<>();
    private volatile double edge = Double.NaN;
    private BlackjackRules edgeFor;

    Blackjack(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
    }

    Settings.BlackjackSettings settings() {
        return plugin.settings().blackjack();
    }

    long bet(Player p) {
        return settings().bet(betIndex.getOrDefault(p.getUniqueId(), 0));
    }

    long changeBet(Player p, int by) {
        int i = Math.floorMod(betIndex.getOrDefault(p.getUniqueId(), 0) + by, settings().bets().size());
        betIndex.put(p.getUniqueId(), i);
        return settings().bet(i);
    }

    String money(double amount) {
        return plugin.money().format(amount);
    }

    Shoe shoe() {
        BlackjackRules r = settings().rules();
        return new Shoe(r.decks(), r.penetration(), random);
    }

    /** Marks the player as playing {@code g}; false if they already play another game. */
    boolean sit(Player p, Game g) {
        Game now = seated.putIfAbsent(p.getUniqueId(), g);
        if (now == null || now == g) return true;
        plugin.lang().send(p, "bj.elsewhere");
        return false;
    }

    void leave(OfflinePlayer p, Game g) {
        seated.remove(p.getUniqueId(), g);
    }

    Game gameOf(Player p) {
        return seated.get(p.getUniqueId());
    }

    void forget(Player p) {
        betIndex.remove(p.getUniqueId());
    }

    /** Takes {@code amount} for a double or split, or says why not. */
    boolean takeMore(Player p, long amount) {
        if (plugin.stake(p, amount)) return true;
        if (!plugin.limits().justRefused(p)) plugin.lang().send(p, "bj.no-money-more", Lang.tag("amount", money(amount)));
        return false;
    }

    // --- Items ---

    ItemStack card(Card c) {
        Component name = Component.text(c.toString(), c.suit().red() ? NamedTextColor.RED : NamedTextColor.WHITE)
                .decoration(TextDecoration.ITALIC, false);
        return picture(settings().cardItem(), Settings.cardModel(c), name);
    }

    ItemStack back() {
        return picture(settings().cardItem(), Settings.CARD_BACK, Component.text("?").decoration(TextDecoration.ITALIC, false));
    }

    ItemStack chip() {
        return picture(settings().chipItem(), Settings.CHIP, Component.text("chip"));
    }

    static ItemStack picture(Material m, String model, Component name) {
        ItemStack item = new ItemStack(m);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name);
        CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
        cmd.setStrings(List.of(model));
        meta.setCustomModelDataComponent(cmd);
        item.setItemMeta(meta);
        return item;
    }

    // --- Moves ---

    /** The player's turn: their total, the dealer's card, and buttons for each move they can make. */
    void prompt(Player p, Hand hand, Card up, Set<Action> allowed, long cost) {
        Lang lang = plugin.lang();
        p.sendActionBar(lang.get(p, "bj.turn", Lang.tag("total", total(hand)), Lang.tag("up", up.points() == 1 ? "A" : Integer.toString(up.points()))));
        Component line = lang.get(p, "bj.your-move");
        for (Action a : List.of(Action.HIT, Action.STAND, Action.DOUBLE, Action.SPLIT)) {
            if (!allowed.contains(a)) continue;
            String key = "bj.button." + a.name().toLowerCase(java.util.Locale.ROOT);
            Component button = lang.get(p, key)
                    .clickEvent(ClickEvent.runCommand("/casino bj " + a.name().toLowerCase(java.util.Locale.ROOT)));
            if (a == Action.DOUBLE || a == Action.SPLIT) {
                button = button.hoverEvent(lang.get(p, "bj.costs", Lang.tag("amount", money(cost))));
            }
            line = line.append(Component.space()).append(button);
        }
        p.sendMessage(line);
        p.playSound(p, Sound.BLOCK_NOTE_BLOCK_PLING, 0.5f, 1.4f);
    }

    static String total(Hand h) {
        int t = h.total();
        return h.soft() && t < 21 ? (t - 10) + "/" + t : Integer.toString(t);
    }

    /**
     * Pays one player for their hands and tells them how each went. Works when they have gone offline.
     * Returns what was paid.
     */
    long settle(OfflinePlayer p, BlackjackRound round, int seat) {
        List<Outcome> mine = round.outcomes().stream().filter(o -> o.seat() == seat).toList();
        long staked = 0, paid = 0;
        for (Outcome o : mine) {
            staked += o.bet();
            paid += o.payout();
        }
        plugin.stats().add(p, "blackjack", staked, paid);
        if (paid > 0 && !plugin.money().give(p, paid)) {
            plugin.getLogger().severe("Could not pay " + p.getName() + " " + paid + " for blackjack");
        }
        Player online = p.getPlayer();
        if (online == null) return paid;
        Lang lang = plugin.lang();
        int dealer = round.dealer().total();
        List<Hand> hands = round.hands(seat);
        for (Outcome o : mine) {
            Hand h = hands.get(o.hand());
            String key = switch (o.result()) {
                case WIN -> "bj.result.win";
                case BLACKJACK -> "bj.result.blackjack";
                case PUSH -> "bj.result.push";
                case LOSE -> h.bust() ? "bj.result.bust" : "bj.result.lose";
            };
            lang.send(online, key, Lang.tag("amount", money(o.payout() - (o.result() == BlackjackRound.Result.PUSH ? 0 : o.bet()))),
                    Lang.tag("bet", money(o.bet())), Lang.tag("total", h.total()),
                    Lang.tag("dealer", dealer > 21 ? lang.raw(online, "bj.dealer-bust") : Integer.toString(dealer)));
        }
        long net = paid - staked;
        online.playSound(online, net > 0 ? Sound.ENTITY_PLAYER_LEVELUP : net == 0 ? Sound.BLOCK_NOTE_BLOCK_CHIME : Sound.BLOCK_NOTE_BLOCK_BASS,
                0.7f, net > 0 ? 1.4f : 0.8f);
        return paid;
    }

    // --- Odds ---

    /** House edge with basic strategy for the current rules, measured in the background; NaN until known. */
    double edge() {
        BlackjackRules rules = settings().rules();
        if (!rules.equals(edgeFor)) {
            edgeFor = rules;
            edge = Double.NaN;
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                double e = BasicStrategy.houseEdge(rules, 3_000_000, new java.util.SplittableRandom());
                if (rules.equals(edgeFor)) edge = e;
            });
        }
        return edge;
    }
}
