package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.joml.Vector3f;
import sh.aki.luckycasino.core.blackjack.Card;
import sh.aki.luckycasino.core.blackjack.Shoe;
import sh.aki.luckycasino.core.holdem.CasinoHoldem;
import sh.aki.luckycasino.core.holdem.PokerHand;

/**
 * A casino hold'em table, one player against the dealer. Right-click the ante box to put the ante down
 * and deal; left-click it to change the ante. After the flop, right-click the call box to call (twice the
 * ante) or the ante box to fold. Walking away or waiting too long folds. Same numbers as tools/draw-tables.py.
 */
final class HoldemTable extends Table {
    private static final float TOP = 0.955f;
    private static final float HALF_X = 1.2f, Z0 = -0.7f, Z1 = 0.7f, RAIL = 0.14f;
    private static final float CARD = 0.3f;
    private static final float DEALER_Z = -0.38f, BOARD_Z = -0.02f, HOLE_Z = 0.33f, BOARD_STEP = 0.23f;
    private static final Vector3f ANTE = new Vector3f(-0.62f, TOP, 0.33f), CALL = new Vector3f(0.62f, TOP, 0.33f);
    private static final float BOX = 0.34f;

    /** BETTING: chips going on the ante, until the player presses DEAL or the time runs out. */
    private enum Phase { IDLE, BETTING, DEALING, DECIDING, SHOWDOWN, RESULT }
    /** The DEAL button, at the dealer's right. */
    private static final Vector3f DEAL = new Vector3f(0.85f, TOP, -0.42f);

    private LuckyCasinoPlugin plugin;
    private Sequence seq;
    private Phase phase = Phase.IDLE;
    private OfflinePlayer player;
    private long ante;
    private boolean called;
    private final List<Card> hole = new ArrayList<>(), dealerHole = new ArrayList<>(), board = new ArrayList<>();
    private String result = "";
    private BukkitTask timer;
    private int countdown;

    private Interaction anteHit, callHit, dealHit;
    private TextDisplay label;
    private Dealer dealer;
    /** Cards and chips on the table this hand. */
    private final List<Entity> shown = new ArrayList<>();
    private final List<ItemDisplay> dealerCards = new ArrayList<>(), holeCards = new ArrayList<>();
    private final List<ItemDisplay> anteChips = new ArrayList<>(), callChips = new ArrayList<>();

    HoldemTable(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return "holdem";
    }

    @Override
    boolean spawned() {
        return label != null && label.isValid();
    }

    private Holdem holdem() {
        return plugin.holdem();
    }

    // --- Building ---

    @Override
    protected void build(LuckyCasinoPlugin plugin, World w, Location at) {
        this.plugin = plugin;
        if (seq == null) seq = new Sequence(plugin);
        model(plugin, at, Settings.HOLDEM_TABLE, new Vector3f(0, 0, 0), 2f, 0);
        float width = 2 * HALF_X, depth = Z1 - Z0;
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(0, 0.45f, 0), new Vector3f(width - 0.24f, 0.9f, depth - 0.24f));
        plainBlock(plugin, at, Material.GREEN_WOOL, new Vector3f(0, TOP - 0.05f, 0), new Vector3f(width, 0.1f, depth));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(0, TOP, Z1 - RAIL / 2), new Vector3f(width, 0.11f, RAIL));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(-HALF_X + RAIL / 2, TOP, 0), new Vector3f(RAIL, 0.11f, depth));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(HALF_X - RAIL / 2, TOP, 0), new Vector3f(RAIL, 0.11f, depth));
        plainBlock(plugin, at, Material.YELLOW_CONCRETE, new Vector3f(ANTE.x, TOP + 0.002f, ANTE.z), new Vector3f(BOX, 0.002f, BOX));
        plainBlock(plugin, at, Material.LIME_CONCRETE, new Vector3f(CALL.x, TOP + 0.002f, CALL.z), new Vector3f(BOX, 0.002f, BOX));
        plainBlock(plugin, at, Material.LIGHT_GRAY_CARPET, new Vector3f(0, TOP + 0.002f, BOARD_Z), new Vector3f(5 * BOARD_STEP + 0.04f, 0.002f, 0.3f));
        plainLabel(plugin, at, ANTE, "<black><b>ANTE");
        plainLabel(plugin, at, CALL, "<black><b>CALL");
        anteHit = clickable(plugin, at(w, ANTE.x, TOP - 0.02f, ANTE.z), BOX, 0.075f);
        // The DEAL button: a red cap on a black base, with its word over it for everyone (pack or not).
        block(plugin, at, Material.POLISHED_BLACKSTONE, new Vector3f(DEAL.x, TOP + 0.02f, DEAL.z), new Vector3f(0.24f, 0.04f, 0.24f));
        block(plugin, at, Material.RED_CONCRETE, new Vector3f(DEAL.x, TOP + 0.055f, DEAL.z), new Vector3f(0.2f, 0.03f, 0.2f));
        text(plugin, at(w, DEAL.x, TOP + 0.12f, DEAL.z), 0.3f).text(MiniText.of("<red><b>" + sign(plugin, "sign.holdem.deal")));
        dealHit = clickable(plugin, at(w, DEAL.x, TOP, DEAL.z), 0.26f, 0.1f);
        callHit = clickable(plugin, at(w, CALL.x, TOP - 0.02f, CALL.z), BOX, 0.075f);
        dealer = new Dealer(plugin, this, at, new Vector3f(0, 0, -1.15f));
        label = text(plugin, at(w, 0, TOP + 1.05f, Z0 - 0.1f), 0.4f);
        // A hand cut short when the chunk unloaded has been settled already: start clean.
        clearShown();
        labels();
    }

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-HALF_X, Z0, HALF_X, Z1, 0, 1));
    }

    @Override
    protected void cleared() {
        anteHit = callHit = dealHit = null;
        label = null;
        dealer = null;
        shown.clear();
        dealerCards.clear();
        holeCards.clear();
    }

    /** Words lying on a box, seen without the pack (the felt has them printed). */
    private void plainLabel(LuckyCasinoPlugin plugin, Location at, Vector3f c, String words) {
        TextDisplay t = text(plugin, at, 1f);
        t.setBillboard(org.bukkit.entity.Display.Billboard.FIXED);
        t.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
        t.text(MiniText.of(words));
        Vector3f pos = new Vector3f(c.x, TOP + 0.006f, c.z + 0.04f).rotate(turn());
        t.setTransformation(new org.bukkit.util.Transformation(pos, new org.joml.Quaternionf(turn()).rotateX((float) -Math.PI / 2),
                new Vector3f(0.3f), new org.joml.Quaternionf()));
        plugin.looks().plainOnly(t);
    }

    // --- Clicks ---

    private boolean mine(Player p) {
        return player != null && player.getUniqueId().equals(p.getUniqueId());
    }

    /**
     * As at every table: right-click the ante box to put a chip on it (again for more), left-click it to take the
     * ante back, right-click DEAL to start (or wait out the time). In the hand, CALL calls and ANTE folds.
     */
    @Override
    void use(LuckyCasinoPlugin plugin, Player p, Entity part) {
        this.plugin = plugin;
        if (part != anteHit && part != callHit && part != dealHit) return;
        if (phase == Phase.RESULT) {
            cancelTimer();
            newHand();
        }
        if (phase == Phase.IDLE) {
            if (part == anteHit) addAnte(p);
            else plugin.lang().send(p, "holdem.table.ante-first");
            return;
        }
        if (!mine(p)) {
            plugin.lang().send(p, "holdem.table.taken");
            return;
        }
        if (phase == Phase.BETTING) {
            if (part == anteHit) addAnte(p);
            else if (part == dealHit) deal();
            else plugin.lang().send(p, "holdem.table.deal-first");
            return;
        }
        if (phase == Phase.DECIDING && part != dealHit) decide(p, part == callHit);
    }

    @Override
    void hit(LuckyCasinoPlugin plugin, Player p, Entity part) {
        this.plugin = plugin;
        if (part == anteHit && phase == Phase.BETTING && mine(p)) {
            takeBack(p);
            return;
        }
        if (part != dealHit && part != anteHit) return;
        if (phase != Phase.IDLE && phase != Phase.RESULT && !(phase == Phase.BETTING && mine(p))) return;
        long a = holdem().changeAnte(p, 1);
        p.sendActionBar(plugin.lang().get(p, "holdem.table.ante-status", Lang.tag("bet", holdem().money(a)),
                Lang.tag("amount", holdem().money(plugin.money().balance(p)))));
        p.playSound(p, Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
    }

    // --- Betting ---

    /** One chip more on the ante; the first starts the time to deal. */
    private void addAnte(Player p) {
        long chip = holdem().ante(p);
        if (!plugin.stake(p, chip)) {
            if (!plugin.limits().justRefused(p)) plugin.lang().send(p, "no-money", Lang.tag("bet", holdem().money(chip)));
            return;
        }
        boolean first = phase != Phase.BETTING;
        player = p;
        ante += chip;
        if (first) {
            clearShown();
            result = "";
            phase = Phase.BETTING;
            countdown = holdem().settings().turnSeconds();
            startBettingTimer();
            plugin.lang().send(p, "holdem.table.ante-placed", Lang.tag("bet", holdem().money(ante)));
        }
        for (ItemDisplay d : anteChips) d.remove();
        anteChips.clear();
        anteChips.addAll(chip(ANTE, ante));
        p.sendActionBar(plugin.lang().get(p, "holdem.table.ante-status", Lang.tag("bet", holdem().money(ante)),
                Lang.tag("amount", holdem().money(plugin.money().balance(p)))));
        labels();
    }

    /** The ante back, before the deal. */
    private void takeBack(Player p) {
        cancelTimer();
        long back = ante;
        plugin.refund(p, "holdem", back);
        plugin.lang().send(p, "holdem.table.taken-back", Lang.tag("bet", holdem().money(back)));
        p.playSound(p, Sound.BLOCK_CHAIN_PLACE, 0.6f, 1.0f);
        player = null;
        ante = 0;
        phase = Phase.IDLE;
        clearShown();
        anteChips.clear();
        labels();
    }

    private void startBettingTimer() {
        cancelTimer();
        timer = Tasks.timer(plugin, () -> {
            if (phase != Phase.BETTING) {
                cancelTimer();
                return;
            }
            Player p = player.getPlayer();
            if (p == null || !p.getWorld().getName().equals(world)
                    || p.getLocation().distanceSquared(base(p.getWorld())) > BlackjackTable.AWAY * BlackjackTable.AWAY) {
                cancelTimer();
                plugin.refund(player, "holdem", ante);
                if (p != null) plugin.lang().send(p, "holdem.table.refund", Lang.tag("bet", holdem().money(ante)));
                player = null;
                ante = 0;
                phase = Phase.IDLE;
                clearShown();
                anteChips.clear();
                labels();
                return;
            }
            if (--countdown <= 0) {
                deal();
                return;
            }
            if (countdown <= 5 && spawned()) tickAloud(label.getWorld(), countdown);
            labels();
        }, 20, 20);
    }

    // --- The hand ---

    /** Deals on the ante already down. */
    private void deal() {
        if (phase != Phase.BETTING || player == null) return;
        cancelTimer();
        if (!spawned()) {
            finish(plugin); // the table is out of sight: the ante goes back
            return;
        }
        called = false;
        result = "";
        hole.clear();
        dealerHole.clear();
        board.clear();
        Shoe deck = holdem().deck();
        for (int i = 0; i < 2; i++) {
            hole.add(deck.draw());
            dealerHole.add(deck.draw());
        }
        for (int i = 0; i < 5; i++) board.add(deck.draw());
        phase = Phase.DEALING;
        labels();
        World w = label.getWorld();
        for (int i = 0; i < 2; i++) {
            int k = i;
            seq.then(10, () -> holeCards.add(card(hole.get(k), holeSpot(k), true)));
            seq.then(10, () -> {
                ItemDisplay d = card(dealerHole.get(k), dealerSpot(k), false);
                if (d != null) dealerCards.add(d);
            });
        }
        for (int i = 0; i < 3; i++) {
            int k = i;
            seq.then(10, () -> card(board.get(k), boardSpot(k), true));
        }
        seq.then(4, () -> {
            phase = Phase.DECIDING;
            countdown = holdem().settings().turnSeconds();
            Player online = player.getPlayer();
            if (online != null) {
                plugin.lang().send(online, "holdem.table.decide", Lang.tag("hand", holdem().handName(online, best(hole, 3))),
                        Lang.tag("bet", holdem().money(2 * ante)));
            }
            startTimer();
            labels();
        });
        if (dealer != null) dealer.look(0, BOARD_Z);
        w.playSound(base(w).add(0, 1, 0), Sound.ITEM_BOOK_PAGE_TURN, 0.6f, 1f);
    }

    private void startTimer() {
        cancelTimer();
        timer = Tasks.timer(plugin, () -> {
            if (phase != Phase.DECIDING) {
                cancelTimer();
                return;
            }
            Player p = player.getPlayer();
            if (p == null || !p.getWorld().getName().equals(world)
                    || p.getLocation().distanceSquared(base(p.getWorld())) > BlackjackTable.AWAY * BlackjackTable.AWAY) {
                if (p != null) plugin.lang().send(p, "holdem.table.left");
                decide(null, false);
                return;
            }
            if (--countdown <= 0) {
                plugin.lang().send(p, "holdem.table.timeout");
                decide(p, false);
                return;
            }
            labels();
        }, 20, 20);
    }

    private void cancelTimer() {
        if (timer != null) timer.cancel();
        timer = null;
    }

    private void decide(Player p, boolean call) {
        if (phase != Phase.DECIDING) return;
        if (call && !plugin.stake(p, 2 * ante)) {
            if (!plugin.limits().justRefused(p)) plugin.lang().send(p, "bj.no-money-more", Lang.tag("amount", holdem().money(2 * ante)));
            return;
        }
        cancelTimer();
        called = call;
        phase = Phase.SHOWDOWN;
        labels();
        if (call) {
            callChips.clear();
            callChips.addAll(chip(CALL, 2 * ante));
            seq.then(12, () -> card(board.get(3), boardSpot(3), true));
            seq.then(12, () -> card(board.get(4), boardSpot(4), true));
        } else {
            seq.then(6, this::foldCards);
        }
        seq.then(14, () -> {
            for (int i = 0; i < dealerCards.size(); i++) {
                ItemDisplay d = dealerCards.get(i);
                if (d.isValid()) d.setItemStack(plugin.blackjack().card(dealerHole.get(i)));
            }
            if (dealer != null) dealer.look(0, DEALER_Z);
            sound(Sound.ITEM_BOOK_PAGE_TURN, 1.2f);
        });
        seq.then(16, this::settle);
    }

    private void settle() {
        var settlement = holdem().settle(player, hole, dealerHole, board, ante, called);
        var r = settlement.result();
        result = settlement.deposited() ? r.outcome().name().toLowerCase(Locale.ROOT).replace('_', '-') : "unpaid";
        phase = Phase.RESULT;
        if (dealer != null) dealer.rest();
        if (settlement.deposited() && spawned()) payout(r);
        labels();
        cancelTimer();
        timer = Tasks.later(plugin, () -> {
            timer = null;
            if (phase != Phase.RESULT) return;
            newHand();
            labels();
        }, RESULT_TICKS);
    }

    /** The settled hand is over: its cards go, and its ante with it, or the next one would start with that money on it. */
    private void newHand() {
        clearShown();
        phase = Phase.IDLE;
        player = null;
        ante = 0;
    }

    /** The player's cards turned face down when they fold. */
    private void foldCards() {
        for (ItemDisplay d : holeCards) if (d != null && d.isValid()) d.setItemStack(plugin.blackjack().back());
        sound(Sound.ITEM_BOOK_PAGE_TURN, 0.8f);
    }

    @Override
    void finish(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
        cancelTimer();
        if (seq == null) return;
        if (phase == Phase.BETTING || phase == Phase.DEALING || phase == Phase.DECIDING) {
            // Cut short by the server, not by the player: the ante comes back.
            seq.cancel();
            plugin.refund(player, "holdem", ante);
            Player online = player == null ? null : player.getPlayer();
            if (online != null) plugin.lang().send(online, "holdem.table.refund", Lang.tag("bet", holdem().money(ante)));
        } else if (phase == Phase.SHOWDOWN) {
            seq.flush();
        }
        phase = Phase.IDLE;
        player = null;
        ante = 0;
        clearShown();
        labels();
    }

    // --- On the table ---

    private Vector3f holeSpot(int i) {
        return new Vector3f((i - 0.5f) * 0.22f, TOP + 0.004f + 0.001f * i, HOLE_Z);
    }

    private Vector3f dealerSpot(int i) {
        return new Vector3f((i - 0.5f) * 0.22f, TOP + 0.004f + 0.001f * i, DEALER_Z);
    }

    private Vector3f boardSpot(int i) {
        return new Vector3f((i - 2) * BOARD_STEP, TOP + 0.004f, BOARD_Z);
    }

    private ItemDisplay card(Card c, Vector3f spot, boolean up) {
        if (!spawned()) return null;
        Location at = base(label.getWorld());
        ItemDisplay d = itemDisplay(plugin, at, up ? plugin.blackjack().card(c) : plugin.blackjack().back(), flat(spot, CARD, 0));
        shown.add(d);
        sound(Sound.ITEM_BOOK_PAGE_TURN, 1.2f);
        if (dealer != null) dealer.reach(spot.x, spot.z);
        return d;
    }

    private List<ItemDisplay> chip(Vector3f spot, long amount) {
        if (!spawned()) return List.of();
        List<ItemDisplay> pile = chipPile(plugin, base(label.getWorld()), holdem().settings().antes(),
                new Vector3f(spot.x, TOP + 0.006f, spot.z), amount, 0.12f);
        shown.addAll(pile);
        sound(Sound.BLOCK_STONE_BUTTON_CLICK_ON, 1.6f);
        return pile;
    }

    /**
     * The settling on the table: both hands named, the ante and call taken in or paid out beside the box,
     * the winning boxes lit and the take floating over the table.
     */
    private void payout(CasinoHoldem.Result r) {
        World w = label.getWorld();
        Location at = base(w);
        List<Long> values = holdem().settings().antes();
        Vector3f tray = new Vector3f(0, TOP + 0.006f, DEALER_Z - 0.2f);
        long call = called ? 2 * ante : 0;
        long anteBack, callBack;
        switch (r.outcome()) {
            case WIN -> { anteBack = ante + ante * CasinoHoldem.antePays(r.player().category()); callBack = 2 * call; }
            case NOT_QUALIFIED -> { anteBack = ante + ante * CasinoHoldem.antePays(r.player().category()); callBack = call; }
            case PUSH -> { anteBack = ante; callBack = call; }
            default -> { anteBack = 0; callBack = 0; }
        }
        boolean swept = false, pays = false;
        int order = 0;
        Vector3f lost = null, won = null;
        for (int i = 0; i < 2; i++) {
            long amount = i == 0 ? ante : call, back = i == 0 ? anteBack : callBack;
            if (amount <= 0) continue;
            Vector3f box = i == 0 ? ANTE : CALL;
            List<ItemDisplay> old = i == 0 ? anteChips : callChips;
            old.forEach(Entity::remove);
            old.clear();
            shown.addAll(settleStake(plugin, at, values, new Vector3f(box.x, TOP + 0.006f, box.z), 0.12f, amount, back, tray, order++));
            swept |= back <= 0;
            pays |= back > amount;
            if (back <= 0 && lost == null) lost = box;
            if (back > amount && won == null) won = box;
            if (back > amount) shown.add(winPlate(plugin, at, box.x, TOP, box.z, BOX - 0.02f, BOX - 0.02f));
        }
        chipSounds(plugin, w, swept, pays);
        dealerSettles(plugin, dealer, lost, won);
        if (r.outcome() != CasinoHoldem.Outcome.FOLD) {
            shown.add(popText(plugin, at(w, 0, TOP + 0.22f, HOLE_Z + 0.05f), "<aqua><b>" + handWords(r.player()), 0.3f));
            shown.add(popText(plugin, at(w, 0, TOP + 0.22f, DEALER_Z - 0.05f),
                    (CasinoHoldem.qualifies(r.dealer()) ? "<red><b>" : "<gray>") + handWords(r.dealer()), 0.3f));
        }
        long staked = ante + call, back = anteBack + callBack;
        lamp(plugin, back > staked ? Lamp.WIN : Lamp.IDLE);
        if (back > staked && player != null) {
            String name = player.getName();
            shown.add(winText(plugin, at(w, 0, TOP + 0.75f, -0.3f),
                    List.of("<white>" + MiniText.escape(name == null ? "?" : name) + " <gold><b>+" + holdem().money(back - staked)), 0.45f));
            if (back >= 10 * staked) bigWin(base(w).add(0, 1.4, 0));
        }
    }

    @Override
    void ambient(LuckyCasinoPlugin plugin, int beat) {
        if (!spawned() || phase != Phase.IDLE || dealer == null) return;
        if (beat % 3 == 0) dealer.shuffle();
        else if (beat % 2 == 0) dealer.glance();
    }

    /** The hand's name in the server's language, for words over the table. */
    private String handWords(PokerHand.Value v) {
        return holdem().handName(Bukkit.getConsoleSender(), v);
    }

    private void sound(Sound s, float pitch) {
        if (!spawned()) return;
        World w = label.getWorld();
        w.playSound(base(w).add(0, 1, 0), s, 0.7f, pitch);
    }

    private void clearShown() {
        for (Entity e : shown) e.remove();
        shown.clear();
        dealerCards.clear();
        holeCards.clear();
        anteChips.clear();
        callChips.clear();
        parts.removeIf(e -> !e.isValid());
    }

    private PokerHand.Value best(List<Card> two, int boardCards) {
        List<Card> all = new ArrayList<>(two);
        all.addAll(board.subList(0, boardCards));
        return PokerHand.best(all);
    }

    private void labels() {
        if (!spawned()) return;
        lamp(plugin, switch (phase) {
            case IDLE -> Lamp.IDLE;
            case BETTING -> Lamp.BETTING;
            case DEALING, DECIDING, SHOWDOWN -> Lamp.PLAYING;
            case RESULT -> null;
        });
        StringBuilder s = new StringBuilder("<gold><b>" + sign(plugin, "sign.title.holdem") + "</b>\n");
        String name = player == null ? "" : player.getName();
        switch (phase) {
            case IDLE -> s.append(sign(plugin, "sign.holdem.idle")).append("\n").append(sign(plugin, "sign.chips"));
            case BETTING -> s.append("<white>").append(name).append(" <gray>- ")
                    .append(sign(plugin, "sign.holdem.ante", "amount", MiniText.escape(holdem().money(ante)))).append("\n")
                    .append(sign(plugin, "sign.holdem.betting", "seconds", countdown));
            case DEALING -> s.append("<white>").append(name).append(" <gray>- ").append(sign(plugin, "sign.holdem.ante", "amount", MiniText.escape(holdem().money(ante))));
            case DECIDING -> s.append("<white>").append(name).append(" <gray>- ").append(sign(plugin, "sign.holdem.decide", "seconds", countdown));
            case SHOWDOWN -> s.append(sign(plugin, called ? "sign.holdem.called" : "sign.holdem.folded"));
            case RESULT -> {
                PokerHand.Value p = best(hole, 5), d = best(dealerHole, 5);
                s.append("<white>").append(name).append(": ").append(english(p)).append(" ").append(sign(plugin, "sign.holdem.vs", "hand", english(d))).append('\n')
                        .append(switch (result) {
                            case "unpaid" -> "";
                            case "win" -> "<green><b>" + sign(plugin, "sign.win");
                            case "push" -> "<yellow><b>" + sign(plugin, "sign.push");
                            case "not-qualified" -> sign(plugin, "sign.holdem.not-qualified");
                            case "fold" -> "<gray><b>" + sign(plugin, "sign.holdem.fold");
                            default -> sign(plugin, "sign.holdem.dealer-wins");
                        });
            }
        }
        label.text(MiniText.of(s.toString()));
    }

    private String english(PokerHand.Value v) {
        return handWords(v);
    }
}
