package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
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
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Vector3f;
import sh.aki.luckycasino.core.blackjack.BlackjackRound;
import sh.aki.luckycasino.core.blackjack.SeatResult;
import sh.aki.luckycasino.core.blackjack.BlackjackRound.Action;
import sh.aki.luckycasino.core.blackjack.Card;
import sh.aki.luckycasino.core.blackjack.Hand;
import sh.aki.luckycasino.core.blackjack.Shoe;

/**
 * A blackjack table with three seats. Right-click a seat to sit with your bet; the round starts when the
 * betting time runs out or everyone seated right-clicks again. On your turn right-click is hit, left-click
 * is stand, and the chat has buttons for every move.
 */
final class BlackjackTable extends Table implements Blackjack.Game {
    private static final float TOP = 0.955f;
    // Dealt from the players' right, as at a real table.
    // The table is round on the players' side: its edges face every 22.5 degrees round (0, CZ), APOTHEM away,
    // and the dealer's edge is straight at z = -DEPTH. Same numbers as tools/draw-blackjack.py.
    /** Walk this far from a table before the deal or spin and your bet comes back. */
    static final double AWAY = 5;
    private static final float CZ = -0.65f, APOTHEM = 1.45f, DEPTH = 0.8f, RAIL = 0.15f;
    /** Seats round the curve, as angles from +z towards +x; dealt from the players' right, as at a real table. */
    private static final float[] SEAT_ANGLE = {(float) Math.toRadians(45), 0f, (float) Math.toRadians(-45)};
    private static final float SPOT_R = 1.05f, CARD_R = 0.78f;
    private static final float CARD = 0.3f;
    private static final Vector3f SHOE = new Vector3f(1.08f, TOP + 0.1f, -0.5f);

    private enum Phase { IDLE, BETTING, PLAYING, RESULTS }

    // Entities
    private final Interaction[] seatHit = new Interaction[3];
    /** Right-click the shoe to have the cards dealt (once everyone seated has), left-click it to change your chip. */
    private Interaction shoeHit;
    private final TextDisplay[] seatLabel = new TextDisplay[3];
    /** Each seat's bet: a stack of chips on its circle. */
    private final List<List<ItemDisplay>> chips = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    private TextDisplay dealerLabel;
    private TextDisplay shoeLabel;
    private Dealer dealer;
    private final List<ItemDisplay> dealerCards = new ArrayList<>();
    private final List<List<List<ItemDisplay>>> seatCards = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());

    // What is on the table, which runs behind the round while cards are dealt.
    private final List<Card> dealerShown = new ArrayList<>();
    private boolean holeHidden;
    private final List<List<List<Card>>> seatShown = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    private final String[] seatResult = new String[3];
    /** What the settling put on the table: chips moving, words over the seats; gone with the round. */
    private final List<Entity> effects = new ArrayList<>();

    // Game
    private LuckyCasinoPlugin plugin;
    private Phase phase = Phase.IDLE;
    private final OfflinePlayer[] players = new OfflinePlayer[3];
    private final long[] bets = new long[3];
    private final boolean[] ready = new boolean[3];
    private Shoe shoe;
    private BlackjackRound round;
    private int[] roundSeats = new int[0];
    private Sequence seq;
    private BukkitTask timer;
    private int countdown;
    private boolean awaiting;

    BlackjackTable(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return "blackjack";
    }

    @Override
    boolean spawned() {
        return dealerLabel != null && dealerLabel.isValid();
    }

    @Override
    protected void build(LuckyCasinoPlugin plugin, World w, Location at) {
        this.plugin = plugin;
        if (seq == null) seq = new Sequence(plugin);
        model(plugin, at, Settings.BJ_TABLE, new Vector3f(0, 0, 0), 1f, 0);
        plainTable(plugin, at);
        dealer = new Dealer(plugin, this, at, new Vector3f(0, 0, -1.3f));
        plainBlock(plugin, at, Material.BLACK_CONCRETE, new Vector3f(SHOE.x, TOP + 0.065f, SHOE.z), new Vector3f(0.22f, 0.13f, 0.32f));
        shoeHit = clickable(plugin, at(w, SHOE.x, TOP - 0.02f, SHOE.z), 0.36f, 0.2f);
        shoeLabel = text(plugin, at(w, SHOE.x, TOP + 0.3f, SHOE.z), 0.25f);
        for (int s = 0; s < 3; s++) {
            Vector3f spot = spot(s, SPOT_R);
            float a = SEAT_ANGLE[s];
            plainTurned(plugin, at, Material.WHITE_CONCRETE, new Vector3f(spot.x, TOP + 0.001f, spot.z), new Vector3f(0.26f, 0.002f, 0.26f), a);
            plainTurned(plugin, at, Material.GREEN_WOOL, new Vector3f(spot.x, TOP + 0.002f, spot.z), new Vector3f(0.22f, 0.002f, 0.22f), a);
            // Click the betting circle: a click box where players stand would hold them inside it, and a box
            // you are inside cannot be clicked.
            seatHit[s] = clickable(plugin, at(w, spot.x, TOP - 0.06f, spot.z), 0.42f, 0.12f);
            seatLabel[s] = text(plugin, at(w, spot.x, TOP + 0.32f, spot.z), 0.25f);
        }
        dealerLabel = text(plugin, at(w, 0, TOP + 1.15f, -1.3f), 0.4f);
        // A table that was mid-round when its chunk unloaded has been settled; start clean.
        clearCards();
        labels();
    }

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-APOTHEM, -DEPTH, APOTHEM, 0.3f, 0, 1));
    }

    @Override
    protected void cleared() {
        dealerLabel = null;
        shoeLabel = null;
        dealer = null;
        dealerCards.clear();
        for (List<List<ItemDisplay>> c : seatCards) c.clear();
        for (int s = 0; s < 3; s++) {
            seatHit[s] = null;
            seatLabel[s] = null;
            shoeHit = null;
            chips.get(s).clear();
        }
    }

    private int seatOf(Entity part) {
        for (int s = 0; s < 3; s++) if (seatHit[s] == part) return s;
        return -1;
    }

    private int seatOfPlayer(OfflinePlayer p) {
        for (int s = 0; s < 3; s++) if (players[s] != null && players[s].getUniqueId().equals(p.getUniqueId())) return s;
        return -1;
    }

    private Blackjack bj() {
        return plugin.blackjack();
    }

    // --- Clicks ---

    @Override
    void use(LuckyCasinoPlugin plugin, Player p, Entity part) {
        this.plugin = plugin;
        if (part == shoeHit) {
            if (phase == Phase.RESULTS) reset();
            int mine = seatOfPlayer(p);
            if (phase == Phase.PLAYING) return;
            if (mine < 0) {
                plugin.lang().send(p, "bj.sit-first");
                return;
            }
            ready(p, mine);
            return;
        }
        int s = seatOf(part);
        if (s < 0) return;
        if (phase == Phase.PLAYING) {
            if (awaiting && isTurn(p)) act(p, Action.HIT);
            else if (seatOfPlayer(p) < 0) plugin.lang().send(p, "bj.in-play");
            return;
        }
        if (phase == Phase.RESULTS) reset();
        if (players[s] == null) {
            sit(p, s);
        } else if (players[s].getUniqueId().equals(p.getUniqueId())) {
            addChip(p, s);
        } else {
            plugin.lang().send(p, "bj.taken");
        }
    }

    @Override
    void hit(LuckyCasinoPlugin plugin, Player p, Entity part) {
        this.plugin = plugin;
        if (part == shoeHit) {
            if (phase == Phase.PLAYING) return;
            bj().changeBet(p, 1);
            super.chipChanged(plugin, p);
            p.playSound(p, Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
            return;
        }
        int s = seatOf(part);
        if (s < 0) return;
        if (phase == Phase.PLAYING) {
            if (awaiting && isTurn(p)) act(p, Action.STAND);
            return;
        }
        if (phase == Phase.RESULTS) {
            reset();
            return;
        }
        if (players[s] != null && players[s].getUniqueId().equals(p.getUniqueId())) {
            stand(s, true);
            return;
        }
    }

    /** Ready to be dealt; the cards come once everyone seated is. */
    private void ready(Player p, int s) {
        ready[s] = true;
        p.playSound(p, Sound.UI_BUTTON_CLICK, 0.6f, 1.4f);
        plugin.lang().send(p, "game.ready");
        boolean all = true;
        for (int i = 0; i < 3; i++) if (players[i] != null && !ready[i]) all = false;
        if (all) startRound();
        else labels();
    }

    private void sit(Player p, int s) {
        Lang lang = plugin.lang();
        if (seatOfPlayer(p) >= 0) {
            lang.send(p, "bj.one-seat");
            return;
        }
        if (!bj().sit(p, this)) return;
        long bet = bj().bet(p);
        if (!plugin.stake(p, bet)) {
            bj().leave(p, this);
            if (!plugin.limits().justRefused(p)) lang.send(p, "no-money", Lang.tag("bet", bj().money(bet)));
            return;
        }
        players[s] = p;
        bets[s] = bet;
        ready[s] = false;
        seatResult[s] = null;
        drawChips(s);
        lang.send(p, "bj.seated", Lang.tag("bet", bj().money(bet)));
        p.playSound(p, Sound.BLOCK_CHAIN_PLACE, 0.8f, 1.5f);
        if (phase == Phase.IDLE) startBetting();
        labels();
    }

    @Override
    void ambient(LuckyCasinoPlugin plugin, int beat) {
        if (!spawned()) return;
        if (phase == Phase.IDLE && dealer != null) {
            if (beat % 3 == 0) dealer.shuffle();
            else if (beat % 2 == 0) dealer.glance();
        } else if (phase == Phase.BETTING || phase == Phase.PLAYING) {
            clatter(dealerLabel.getWorld());
        }
    }

    private void drawChips(int s) {
        removeChips(s);
        if (!spawned()) return;
        Vector3f c = spot(s, SPOT_R);
        chips.get(s).addAll(chipPile(plugin, base(dealerLabel.getWorld()), plugin.roulette().settings().chips(),
                new Vector3f(c.x, TOP + 0.004f, c.z), bets[s], 0.2f));
    }

    private void removeChips(int s) {
        for (ItemDisplay d : chips.get(s)) d.remove();
        chips.get(s).clear();
    }

    /** One chip more on your circle before the deal. */
    private void addChip(Player p, int s) {
        long chip = bj().bet(p);
        if (!plugin.stake(p, chip)) {
            if (!plugin.limits().justRefused(p)) plugin.lang().send(p, "no-money", Lang.tag("bet", bj().money(chip)));
            return;
        }
        bets[s] += chip;
        ready[s] = false;
        drawChips(s);
        p.sendActionBar(plugin.lang().get(p, "status",
                Lang.tag("amount", bj().money(plugin.money().balance(p))), Lang.tag("bet", bj().money(bets[s]))));
        p.playSound(p, Sound.BLOCK_CHAIN_PLACE, 0.6f, 1.8f);
        labels();
    }

    /** Off line, or more than {@link #AWAY} blocks from the table. */
    private boolean away(OfflinePlayer o) {
        Player p = o.getPlayer();
        if (p == null) return true;
        Location at = base(seatHit[0] == null ? p.getWorld() : seatHit[0].getWorld());
        return p.getWorld() != at.getWorld() || p.getLocation().distanceSquared(at) > AWAY * AWAY;
    }

    /** Leaves a seat before the round, with the bet back. */
    private void stand(int s, boolean tell) {
        OfflinePlayer p = players[s];
        if (p == null) return;
        long bet = bets[s];
        plugin.refund(p, "blackjack", bet);
        bj().leave(p, this);
        players[s] = null;
        bets[s] = 0;
        ready[s] = false;
        removeChips(s);
        if (tell && p.getPlayer() != null) plugin.lang().send(p.getPlayer(), "bj.left", Lang.tag("bet", bj().money(bet)));
        boolean anyone = false;
        for (OfflinePlayer o : players) if (o != null) anyone = true;
        if (!anyone && phase == Phase.BETTING) {
            cancelTimer();
            phase = Phase.IDLE;
        }
        labels();
    }

    private boolean isTurn(Player p) {
        if (round == null || round.playersDone()) return false;
        OfflinePlayer o = players[roundSeats[round.seat()]];
        return o != null && o.getUniqueId().equals(p.getUniqueId());
    }

    // --- Round ---

    private void startBetting() {
        phase = Phase.BETTING;
        countdown = bj().settings().bettingSeconds();
        cancelTimer();
        timer = Tasks.timer(plugin, () -> {
            for (int s = 0; s < 3; s++) if (players[s] != null && away(players[s])) stand(s, true);
            if (phase != Phase.BETTING) return;
            if (--countdown <= 0) {
                if (spawned()) closeBell(dealerLabel.getWorld());
                startRound();
            } else {
                if (spawned()) tickAloud(dealerLabel.getWorld(), countdown);
                labels();
            }
        }, 20, 20);
    }

    private void startRound() {
        cancelTimer();
        List<Long> stakes = new ArrayList<>();
        List<Integer> seats = new ArrayList<>();
        for (int s = 0; s < 3; s++) {
            if (players[s] != null) {
                seats.add(s);
                stakes.add(bets[s]);
            }
        }
        if (seats.isEmpty()) {
            phase = Phase.IDLE;
            labels();
            return;
        }
        if (shoe == null) shoe = bj().shoe();
        if (shoe.due()) shoe.shuffle();
        roundSeats = seats.stream().mapToInt(Integer::intValue).toArray();
        round = new BlackjackRound(bj().settings().rules(), shoe, stakes);
        round.deal();
        phase = Phase.PLAYING;
        awaiting = false;
        clearCards();
        show(round.drain(), 7);
        seq.then(3, this::next);
        labels();
    }

    @Override
    public void act(Player p, Action a) {
        if (round == null || !awaiting || !isTurn(p) || !round.allowed().contains(a)) return;
        long cost = round.cost(a);
        if (cost > 0 && !bj().takeMore(p, cost)) return;
        doAct(a);
    }

    private void doAct(Action a) {
        awaiting = false;
        cancelTimer();
        round.act(a);
        show(round.drain(), 6);
        seq.then(3, this::next);
        labels();
    }

    /** After the cards land: the next player's move, or the dealer. */
    private void next() {
        if (round == null) return;
        if (!round.playersDone()) {
            awaiting = true;
            OfflinePlayer o = players[roundSeats[round.seat()]];
            Player p = o == null ? null : o.getPlayer();
            labels();
            if (p == null || !p.isOnline()) {
                seq.then(10, () -> doAct(Action.STAND));
                awaiting = false;
                return;
            }
            if (dealer != null) dealer.look(spot(roundSeats[round.seat()], SPOT_R).x, spot(roundSeats[round.seat()], SPOT_R).z);
            bj().prompt(p, round.current(), round.dealer().cards().getFirst(), round.allowed(), round.cost(Action.DOUBLE));
            countdown = bj().settings().turnSeconds();
            cancelTimer();
            timer = Tasks.timer(plugin, () -> {
                if (--countdown <= 0) {
                    if (p.isOnline()) plugin.lang().send(p, "bj.timeout");
                    doAct(Action.STAND);
                } else if (countdown <= 5) {
                    labels();
                }
            }, 20, 20);
            return;
        }
        if (dealer != null) dealer.rest();
        round.playDealer();
        show(round.drain(), 12);
        seq.then(12, this::settle);
        labels();
    }

    private void settle() {
        if (round == null) return;
        BlackjackRound done = round;
        round = null;
        awaiting = false;
        cancelTimer();
        boolean live = spawned();
        World w = live ? dealerLabel.getWorld() : null;
        Vector3f tray = new Vector3f(0, TOP + 0.006f, -0.85f);
        List<String> winners = new ArrayList<>();
        boolean swept = false, pays = false;
        int order = 0;
        Vector3f lost = null, won = null;
        var outcomes = done.outcomes();
        for (int i = 0; i < roundSeats.length; i++) {
            int s = roundSeats[i];
            OfflinePlayer p = players[s];
            if (p == null) continue;
            SeatResult result = SeatResult.of(outcomes, i);
            boolean deposited = bj().settle(p, done, result);
            bj().leave(p, this);
            if (!deposited) {
                if (live) removeChips(s);
                seatResult[s] = "";
                continue;
            }
            long staked = result.staked(), paid = result.paid();
            boolean natural = result.natural();
            long net = result.net();
            if (live) {
                // The seat's chip becomes the stake on the felt: taken in, left (a push) or paid beside.
                removeChips(s);
                Vector3f spot = new Vector3f(spot(s, SPOT_R).x, TOP + 0.004f, spot(s, SPOT_R).z);
                effects.addAll(settleStake(plugin, base(w), plugin.roulette().settings().chips(), spot, 0.2f, staked, paid, tray, order++));
                swept |= paid <= 0;
                pays |= paid > staked;
                if (paid <= 0 && lost == null) lost = spot;
                if (paid > staked && won == null) won = spot;
                Vector3f over = spot(s, CARD_R);
                if (natural) {
                    effects.add(popText(plugin, at(w, over.x, TOP + 0.45f, over.z), "<gold><b>" + sign(plugin, "sign.bj.blackjack"), 0.45f));
                    w.playSound(at(w, over.x, TOP, over.z), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.6f);
                }
                if (net > 0) {
                    effects.add(winPlate(plugin, base(w), spot.x, TOP, spot.z, 0.26f, 0.26f));
                    winners.add("<white>" + MiniText.escape(p.getName() == null ? "?" : p.getName()) + " <gold><b>+" + bj().money(net));
                }
            }
            seatResult[s] = net > 0 ? "<green><b>+" + MiniText.escape(bj().money(net)) + "</b>"
                    : net == 0 ? "<yellow><b>" + sign(plugin, "sign.push") + "</b>" : "<red>-" + MiniText.escape(bj().money(-net));
        }
        phase = Phase.RESULTS;
        labels();
        if (spawned()) {
            w.playSound(at(w, 0, 1, 0), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.2f);
            chipSounds(plugin, w, swept, pays);
            dealerSettles(plugin, dealer, lost, won);
            lamp(plugin, winners.isEmpty() ? Lamp.IDLE : Lamp.WIN);
            if (!winners.isEmpty()) effects.add(winText(plugin, at(w, 0, TOP + 0.9f, -0.75f), winners, 0.45f));
            Tasks.later(plugin, () -> {
                if (phase == Phase.RESULTS) reset();
            }, RESULT_TICKS);
        } else {
            reset();
        }
    }

    /** Clears the table for the next round. */
    private void reset() {
        clearCards();
        for (Entity e : effects) e.remove();
        effects.clear();
        for (int s = 0; s < 3; s++) {
            removeChips(s);
            players[s] = null;
            bets[s] = 0;
            ready[s] = false;
            seatResult[s] = null;
        }
        phase = Phase.IDLE;
        labels();
    }

    @Override
    void finish(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
        cancelTimer();
        // The round is settled from its own state below, so the cards still to be shown can go.
        if (seq != null) seq.cancel();
        shoe = null; // a new one next round, by the rules as they are then (a reload may have changed the decks)
        switch (phase) {
            case BETTING -> {
                for (int s = 0; s < 3; s++) stand(s, true);
                phase = Phase.IDLE;
            }
            case PLAYING -> {
                if (round != null) {
                    awaiting = false;
                    while (!round.playersDone()) round.act(Action.STAND);
                    round.drain();
                    round.playDealer();
                    round.drain();
                    settle();
                }
                reset();
            }
            case RESULTS -> reset();
            case IDLE -> { }
        }
    }

    private void cancelTimer() {
        if (timer != null) timer.cancel();
        timer = null;
    }

    // --- Cards on the table ---

    private void clearCards() {
        for (ItemDisplay d : dealerCards) d.remove();
        dealerCards.clear();
        for (List<List<ItemDisplay>> seat : seatCards) {
            for (List<ItemDisplay> hand : seat) for (ItemDisplay d : hand) d.remove();
            seat.clear();
        }
        parts.removeIf(e -> !e.isValid());
        dealerShown.clear();
        holeHidden = false;
        for (List<List<Card>> s : seatShown) s.clear();
    }

    private Vector3f dealerSpot(int i) {
        return new Vector3f(-0.25f + i * 0.2f, TOP + 0.003f + i * 0.002f, -0.45f);
    }

    /** A point {@code r} out from the table's centre of curvature, towards seat {@code s}. */
    private static Vector3f spot(int s, float r) {
        return new Vector3f((float) Math.sin(SEAT_ANGLE[s]) * r, TOP, CZ + (float) Math.cos(SEAT_ANGLE[s]) * r);
    }

    /** Card {@code i} of a hand: hands side by side along the curve, each card overlapping the last towards the dealer. */
    private Vector3f seatSpot(int s, int hand, int hands, int i) {
        float a = SEAT_ANGLE[s];
        float side = (hand - (hands - 1) / 2f) * 0.28f - 0.04f + i * 0.07f; // along the curve, to the players' right
        float in = CARD_R - i * 0.05f;
        return new Vector3f((float) (Math.sin(a) * in + Math.cos(a) * side), TOP + 0.003f + i * 0.002f,
                (float) (CZ + Math.cos(a) * in - Math.sin(a) * side));
    }

    /** How a card at {@code p} lies: its top towards the dealer, square to the curve in front of a seat. */
    private static float cardSpin(Vector3f p) {
        return p.z < -0.35f ? 0 : (float) Math.atan2(p.x, p.z - CZ);
    }

    /** The table without the pack: the same outline, from turned blocks. */
    private void plainTable(LuckyCasinoPlugin plugin, Location at) {
        float step = (float) Math.toRadians(22.5);
        float half = APOTHEM * (float) Math.tan(step / 2) + 0.005f;
        float sideTop = CZ + APOTHEM * (float) Math.tan(step / 2);
        for (int i = 0; i <= 8; i++) {
            float a = (float) Math.toRadians(-90 + 22.5 * i);
            if (i == 0 || i == 8) {
                float side = i == 8 ? 1 : -1;
                float len = sideTop + DEPTH;
                float zc = (sideTop - DEPTH) / 2;
                plainBlock(plugin, at, Material.GREEN_WOOL, new Vector3f(side * APOTHEM / 2, TOP - 0.05f, zc), new Vector3f(APOTHEM, 0.1f, len));
                plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(side * (APOTHEM - 0.3f) / 2, 0.45f, zc), new Vector3f(APOTHEM - 0.3f, 0.8f, len - 0.1f));
                plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(side * (APOTHEM - RAIL / 2), TOP, zc), new Vector3f(RAIL, 0.12f, len));
                continue;
            }
            float mid = APOTHEM / 2;
            plainTurned(plugin, at, Material.GREEN_WOOL, new Vector3f((float) Math.sin(a) * mid, TOP - 0.05f, CZ + (float) Math.cos(a) * mid),
                    new Vector3f(2 * half, 0.1f, APOTHEM), a);
            float body = (APOTHEM - 0.3f) / 2;
            plainTurned(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f((float) Math.sin(a) * body, 0.45f, CZ + (float) Math.cos(a) * body),
                    new Vector3f(2 * half * 0.8f, 0.8f, APOTHEM - 0.3f), a);
            float rail = APOTHEM - RAIL / 2;
            plainTurned(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f((float) Math.sin(a) * rail, TOP, CZ + (float) Math.cos(a) * rail),
                    new Vector3f(2 * half, 0.12f, RAIL), a);
        }
        // Between the centre of the curve and the dealer's edge.
        float zc = (CZ - DEPTH) / 2;
        plainBlock(plugin, at, Material.GREEN_WOOL, new Vector3f(0, TOP - 0.05f, zc), new Vector3f(2 * APOTHEM, 0.1f, CZ + DEPTH + 0.01f));
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(0, 0.45f, zc), new Vector3f(2 * APOTHEM - 0.6f, 0.8f, CZ + DEPTH));
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(0, TOP - 0.02f, -DEPTH + 0.025f), new Vector3f(2 * APOTHEM, 0.1f, 0.05f));
    }

    /** A card that slides from the shoe to its spot. */
    private ItemDisplay deal(ItemStack item, Vector3f to) {
        World w = dealerLabel.getWorld();
        // Every card leaves the shoe face down; one dealt face up is turned over where it lands.
        boolean up = !item.isSimilar(bj().back());
        ItemDisplay d = itemDisplay(plugin, base(w), bj().back(), flat(SHOE, CARD, 0));
        Transformation end = flat(to, CARD, cardSpin(to));
        Tasks.later(plugin, () -> {
            if (!d.isValid()) return;
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(5);
            d.setTransformation(end);
        }, 2);
        if (up) later(plugin, () -> flipCard(plugin, d, to, CARD, cardSpin(to), item), 8);
        w.playSound(at(w, SHOE.x, SHOE.y, SHOE.z), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.3f);
        if (dealer != null) dealer.reach(to.x, to.z);
        return d;
    }

    private void move(ItemDisplay d, Vector3f to) {
        if (!d.isValid()) return;
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(5);
        d.setTransformation(flat(to, CARD, cardSpin(to)));
    }

    private void show(List<BlackjackRound.Event> events, int delay) {
        for (BlackjackRound.Event e : events) seq.then(delay, () -> apply(e));
    }

    private void apply(BlackjackRound.Event e) {
        boolean visible = spawned();
        switch (e) {
            case BlackjackRound.Dealt d when d.seat() < 0 -> {
                dealerShown.add(d.card());
                if (d.faceDown()) holeHidden = true;
                if (visible) dealerCards.add(deal(d.faceDown() ? bj().back() : bj().card(d.card()), dealerSpot(dealerShown.size() - 1)));
            }
            case BlackjackRound.Dealt d -> {
                int s = roundSeats[d.seat()];
                List<List<Card>> hands = seatShown.get(s);
                while (hands.size() <= d.hand()) hands.add(new ArrayList<>());
                hands.get(d.hand()).add(d.card());
                if (visible) {
                    List<List<ItemDisplay>> shown = seatCards.get(s);
                    while (shown.size() <= d.hand()) shown.add(new ArrayList<>());
                    shown.get(d.hand()).add(deal(bj().card(d.card()), seatSpot(s, d.hand(), hands.size(), hands.get(d.hand()).size() - 1)));
                }
            }
            case BlackjackRound.Split sp -> {
                int s = roundSeats[sp.seat()];
                List<List<Card>> hands = seatShown.get(s);
                hands.get(sp.from()).removeLast();
                List<Card> to = new ArrayList<>();
                to.add(sp.moved());
                hands.add(sp.to(), to);
                if (visible) {
                    List<List<ItemDisplay>> shown = seatCards.get(s);
                    ItemDisplay moved = shown.get(sp.from()).removeLast();
                    List<ItemDisplay> list = new ArrayList<>();
                    list.add(moved);
                    shown.add(sp.to(), list);
                    for (int h = 0; h < shown.size(); h++) {
                        for (int i = 0; i < shown.get(h).size(); i++) move(shown.get(h).get(i), seatSpot(s, h, shown.size(), i));
                    }
                }
            }
            case BlackjackRound.Revealed r -> {
                holeHidden = false;
                if (visible && dealerCards.size() > 1) {
                    ItemDisplay hole = dealerCards.get(1);
                    Vector3f spot = dealerSpot(1);
                    flipCard(plugin, hole, spot, CARD, cardSpin(spot), bj().card(r.card()));
                    if (dealer != null) dealer.reach(spot.x, spot.z);
                }
            }
        }
        labels();
    }

    // --- Signs ---

    private void labels() {
        if (!spawned()) return;
        lamp(plugin, switch (phase) {
            case IDLE -> Lamp.IDLE;
            case BETTING -> Lamp.BETTING;
            case PLAYING -> Lamp.PLAYING;
            case RESULTS -> null;
        });
        StringBuilder d = new StringBuilder("<gold><b>" + sign(plugin, "sign.title.blackjack") + "</b>");
        switch (phase) {
            case IDLE -> d.append("\n").append(sign(plugin, "sign.bj.idle")).append("\n").append(sign(plugin, "sign.chips"));
            case BETTING -> d.append("\n").append(sign(plugin, "sign.closing", "seconds", countdown));
            case PLAYING, RESULTS -> {
                if (!dealerShown.isEmpty()) {
                    String total = holeHidden ? Hand.total(List.of(dealerShown.getFirst())) + " + ?" : Integer.toString(Hand.total(dealerShown));
                    d.append("\n").append(sign(plugin, "sign.bj.dealer", "total", total));
                }
            }
        }
        dealerLabel.text(MiniText.of(d.toString()));
        // Say what the card box is for while bets are taken.
        if (shoeLabel != null) {
            shoeLabel.text(MiniText.of(phase == Phase.IDLE || phase == Phase.BETTING ? sign(plugin, "sign.bj.shoe") : ""));
        }
        for (int s = 0; s < 3; s++) {
            if (seatLabel[s] == null) continue;
            OfflinePlayer p = players[s];
            StringBuilder t = new StringBuilder();
            if (p == null) {
                t.append(phase == Phase.IDLE || phase == Phase.BETTING ? sign(plugin, "sign.bj.open") : "");
            } else {
                t.append("<white>").append(MiniText.escape(String.valueOf(p.getName())))
                        .append(" <yellow>").append(MiniText.escape(bj().money(bets[s])));
                if (phase == Phase.BETTING && ready[s]) t.append(" <green>✔");
                List<List<Card>> hands = seatShown.get(s);
                if (!hands.isEmpty()) {
                    t.append("\n");
                    for (int h = 0; h < hands.size(); h++) {
                        boolean current = awaiting && round != null && roundSeats[round.seat()] == s && round.hand() == h;
                        int total = Hand.total(hands.get(h));
                        t.append(h > 0 ? "  " : "").append(current ? "<aqua><b>" : total > 21 ? "<red>" : "<white>")
                                .append(total).append(current ? "</b>" : "").append("<reset>");
                    }
                    if (awaiting && round != null && roundSeats[round.seat()] == s && countdown <= 5) {
                        t.append(" <gray>").append(countdown).append("s");
                    }
                }
                if (seatResult[s] != null) t.append("\n").append(seatResult[s]);
            }
            seatLabel[s].text(t.isEmpty() ? Component.empty() : MiniText.of(t.toString()));
        }
    }
}
