package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import sh.aki.luckycasino.core.Wager;

/**
 * A table for a game where everyone bets on one outcome (baccarat, sic bo, big six). Players put
 * chips on the layout; the first chip starts a countdown; when it runs out, or when everyone betting
 * has clicked the table's main part (the shoe, the shaker, the wheel), the round plays out and pays.
 * Each game draws its own table and plays its own round.
 */
abstract class SharedTable<B extends Wager<O>, O> extends Table {
    protected static final float TOP = 0.955f;

    protected enum Phase { IDLE, BETTING, PLAYING, RESULT }

    protected LuckyCasinoPlugin plugin;
    protected Book<B, O> book;
    private final Runnable onChange = this::drawChips;
    protected Phase phase = Phase.IDLE;
    private int countdown;
    private BukkitTask timer;
    private final Set<UUID> ready = new HashSet<>();
    /** Being closed for good: no new round may start while what is left is settled. */
    private boolean closing;
    protected O result;

    private final Map<Entity, B> cells = new HashMap<>();
    /** Which end of the table each click box is on (craps has the same layout at both ends). */
    private final Map<Entity, Integer> cellEnd = new HashMap<>();
    /** The end each player last bet at, for where their chips go. */
    private final Map<UUID, Integer> playerEnd = new HashMap<>();
    protected Interaction main;
    protected TextDisplay label;
    protected Dealer dealer;
    private final List<Entity> chips = new ArrayList<>();
    /** Parts of the round on show (cards, dice, a marker), cleared before the next. */
    protected final List<Entity> shown = new ArrayList<>();

    SharedTable(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    // --- What each game supplies ---

    abstract SharedGame<B, O> service(LuckyCasinoPlugin plugin);

    /** A cell on the layout: where chips go, its size, and how it looks without the pack. */
    protected record Cell(Vector3f centre, float width, float depth, Material plain, String text) {}

    protected abstract Map<B, Cell> layout();

    /** The layout at each end of the table: most tables have one; the first holds the shared middle too. */
    protected List<Map<B, Cell>> ends() {
        return List.of(layout());
    }

    /** Where a player's chips on {@code bet} go, at the end they bet at; null when nowhere on the layout. */
    protected Cell chipCell(B bet, int end) {
        List<Map<B, Cell>> all = ends();
        Cell c = end < all.size() ? all.get(end).get(bet) : null;
        return c != null ? c : all.getFirst().get(bet);
    }

    /** The table, models and plain blocks, the main part; returns the main part's click box. */
    protected abstract Interaction buildTable(LuckyCasinoPlugin plugin, World w, Location at);

    /** Plays the round out on the table; returns ticks until it is settled. */
    protected abstract int play(O outcome);

    /** The menu for this table. */
    protected abstract SharedBoard<B, O> board(Player p, Book<B, O> book, java.util.function.Supplier<Component> status, Runnable ready);

    protected abstract Vector3f dealerFeet();

    /** Where the dealer looks while the round plays. */
    protected abstract Vector3f mainSpot();

    /** The sign's place, above the table. */
    protected abstract Vector3f labelSpot();

    /** The outcome on the sign, short. */
    protected abstract String shortResult(O outcome);

    /** Square click boxes this big tile each cell. */
    protected float clickSize() {
        return 0.2f;
    }

    // --- Building ---

    @Override
    boolean spawned() {
        return label != null && label.isValid();
    }

    protected Book<B, O> book(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
        if (book == null) {
            book = service(plugin).book();
            book.onBets(onChange);
        }
        return book;
    }

    @Override
    protected final void build(LuckyCasinoPlugin plugin, World w, Location at) {
        book(plugin);
        main = buildTable(plugin, w, at);
        List<Map<B, Cell>> all = ends();
        for (int end = 0; end < all.size(); end++) {
            for (Map.Entry<B, Cell> e : all.get(end).entrySet()) cell(plugin, at, e.getKey(), e.getValue(), end);
        }
        dealer = new Dealer(plugin, this, at, dealerFeet());
        Vector3f l = labelSpot();
        label = text(plugin, at(w, l.x, l.y, l.z), 0.4f);
        drawChips(); // with bets carried over a roll still on the book, this starts the next round's betting
        labels();
    }

    private void cell(LuckyCasinoPlugin plugin, Location at, B bet, Cell c, int end) {
        if (c.plain() != null) {
            plainBlock(plugin, at, c.plain(), new Vector3f(c.centre().x, TOP + 0.003f, c.centre().z),
                    new Vector3f(c.width() - 0.012f, 0.002f, c.depth() - 0.012f));
        }
        if (c.text() != null && !c.text().isEmpty()) {
            float scale = Math.min(0.35f, 1.6f * Math.min(c.width(), c.depth()));
            if (c.text().length() > 3) scale *= 0.7f;
            TextDisplay t = text(plugin, at, 1f);
            t.setBillboard(Display.Billboard.FIXED);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.text(MiniText.of(c.text()));
            Vector3f pos = new Vector3f(c.centre().x, TOP + 0.006f, c.centre().z + 0.125f * scale).rotate(turn());
            t.setTransformation(new Transformation(pos, new Quaternionf(turn()).rotateX((float) -Math.PI / 2), new Vector3f(scale), new Quaternionf()));
            plugin.looks().plainOnly(t);
        }
        float size = clickSize();
        int across = Math.max(1, Math.round(c.width() / size)), deep = Math.max(1, Math.round(c.depth() / size));
        float sw = c.width() / across, sd = c.depth() / deep;
        for (int i = 0; i < across; i++) {
            for (int j = 0; j < deep; j++) {
                float sx = c.centre().x - c.width() / 2 + sw * (i + 0.5f), sz = c.centre().z - c.depth() / 2 + sd * (j + 0.5f);
                // Tops above the barrier under the table (y 1), so clicks reach them.
                Interaction box = clickable(plugin, at(at.getWorld(), sx, TOP - 0.02f, sz), Math.min(sw, sd) - 0.01f, 0.075f);
                cells.put(box, bet);
                cellEnd.put(box, end);
            }
        }
    }

    // --- Clicks ---

    @Override
    void use(LuckyCasinoPlugin plugin, Player p, Entity part) {
        book(plugin);
        // Done looking at the result: on to the next round.
        if (phase == Phase.RESULT) endResult();
        if (part == main) {
            // With a bet down: ready (the round plays once everyone betting is); otherwise the board (also in the chip menu).
            if (phase == Phase.BETTING && !book.of(p.getUniqueId()).isEmpty()) {
                ready(p);
                return;
            }
            board(p, book, () -> status(p), () -> ready(p)).open();
            return;
        }
        B b = cells.get(part);
        if (b == null) return;
        if (phase == Phase.PLAYING) {
            plugin.lang().send(p, "game.closed");
            return;
        }
        playerEnd.put(p.getUniqueId(), cellEnd.getOrDefault(part, 0));
        book.place(p, b);
    }

    @Override
    protected java.util.List<ChipMenu.Extra> extras(LuckyCasinoPlugin plugin, Player p) {
        book(plugin);
        return java.util.List.of(ChipMenu.extra(org.bukkit.Material.MAP, plugin.lang().get(p, "chips.board"),
                () -> board(p, book, () -> status(p), () -> ready(p)).open()));
    }

    @Override
    void hit(LuckyCasinoPlugin plugin, Player p, Entity part) {
        book(plugin);
        if (part == main) {
            SharedGame<B, O> g = service(plugin);
            g.changeChip(p, 1);
            p.sendActionBar(plugin.lang().get(p, "roulette.chip-status", Lang.tag("bet", g.money(g.chip(p))),
                    Lang.tag("amount", g.money(plugin.money().balance(p)))));
            p.playSound(p, Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
            return;
        }
        if (phase == Phase.RESULT) endResult();
        B b = cells.get(part);
        if (b != null) book.remove(p, b);
    }

    void ready(Player p) {
        if (phase != Phase.BETTING) return;
        if (book.of(p.getUniqueId()).isEmpty()) {
            plugin.lang().send(p, "roulette.spin-needs-bet");
            return;
        }
        ready.add(p.getUniqueId());
        p.playSound(p, Sound.UI_BUTTON_CLICK, 0.6f, 1.4f);
        if (ready.containsAll(book.all().keySet())) playRound();
        else {
            plugin.lang().send(p, "game.ready");
            labels();
        }
    }

    private int readyCount() {
        int n = 0;
        for (UUID u : book.all().keySet()) if (ready.contains(u)) n++;
        return n;
    }

    // --- Rounds ---

    private void drawChips() {
        // Whoever took all their bets back is asked again when they next bet.
        if (book != null) ready.retainAll(book.all().keySet());
        if (book != null && phase == Phase.IDLE && !book.empty() && plugin != null && !closing && plugin.isEnabled()) startBetting();
        for (Entity e : chips) e.remove();
        chips.clear();
        parts.removeIf(e -> !e.isValid());
        if (!spawned() || book == null) return;
        Location at = base(label.getWorld());
        Map<Cell, Integer> players = new HashMap<>();
        for (Map.Entry<UUID, Map<B, Long>> e : book.all().entrySet()) {
            int end = playerEnd.getOrDefault(e.getKey(), 0);
            for (Map.Entry<B, Long> b : e.getValue().entrySet()) {
                Cell c = chipCell(b.getKey(), end);
                if (c == null) continue;
                int k = players.merge(c, 1, Integer::sum) - 1;
                chips.addAll(chipStack(at, c, chipSpot(c, k), b.getValue()));
            }
        }
    }

    /** Where the {@code k}-th player's chips on a cell stand, a little apart from the others'. */
    private static Vector3f chipSpot(Cell c, int k) {
        return new Vector3f(c.centre().x + 0.035f * k, TOP + 0.006f, c.centre().z - 0.03f * k);
    }

    private static float chipSize(Cell c) {
        return Math.min(0.11f, 0.7f * Math.min(c.width(), c.depth()));
    }

    /** A stack of chips worth about {@code amount}, in the colour of the largest chip it holds, at {@code spot}. */
    private List<ItemDisplay> chipStack(Location at, Cell c, Vector3f spot, long amount) {
        return chipPile(plugin, at, service(plugin).settings().chips(), spot, amount, chipSize(c));
    }

    private void startBetting() {
        phase = Phase.BETTING;
        countdown = service(plugin).settings().bettingSeconds();
        cancelTimer();
        timer = Tasks.timer(plugin, () -> {
            if (book.empty()) {
                cancelTimer();
                phase = Phase.IDLE;
                labels();
                return;
            }
            // Gone more than five blocks (or off line): bets back.
            for (UUID u : List.copyOf(book.all().keySet())) {
                Player p = Bukkit.getPlayer(u);
                if (p == null) continue;
                Location at = base(p.getWorld());
                if (!p.getWorld().getName().equals(world) || p.getLocation().distanceSquared(at) > BlackjackTable.AWAY * BlackjackTable.AWAY) {
                    // Craps bets riding on a point stay: nothing came back, so nothing is said.
                    if (book.clear(p) > 0) plugin.lang().send(p, "roulette.left");
                }
            }
            if (book.empty()) return;
            if (--countdown <= 0) playRound();
            else {
                // The last seconds tick away aloud.
                if (countdown <= 3 && spawned()) {
                    World w = label.getWorld();
                    w.playSound(base(w).add(0, 1, 0), Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, countdown == 1 ? 2f : 1.6f);
                }
                labels();
                book.touch();
            }
        }, 20, 20);
        labels();
    }

    private void playRound() {
        cancelTimer();
        ready.clear();
        clearShown();
        SharedGame<B, O> g = service(plugin);
        result = g.draw(book);
        phase = Phase.PLAYING;
        book.open(false);
        labels();
        if (spawned()) {
            // "No more bets": the dealer rings the table closed.
            World w = label.getWorld();
            w.playSound(base(w).add(0, 1, 0), Sound.BLOCK_NOTE_BLOCK_BELL, 0.7f, 1.0f);
        }
        if (dealer != null) {
            dealer.wave();
            Vector3f m = mainSpot();
            Roulette.later(plugin, () -> {
                if (dealer != null && phase == Phase.PLAYING) dealer.look(m.x, m.z);
            }, 12);
        }
        int ticks = spawned() ? play(result) : 0;
        timer = Tasks.later(plugin, this::settle, Math.max(1, ticks));
    }

    private void settle() {
        timer = null;
        if (phase != Phase.PLAYING) return;
        phase = Phase.RESULT;
        // What was on the layout, for the dealer to take in and pay out once the book is settled.
        Map<UUID, Map<B, Long>> before = new HashMap<>();
        for (Map.Entry<UUID, Map<B, Long>> e : book.all().entrySet()) before.put(e.getKey(), new HashMap<>(e.getValue()));
        Map<UUID, Integer> ends = new HashMap<>(playerEnd);
        before.keySet().removeAll(book.settle(result));
        labels();
        if (dealer != null) dealer.rest();
        if (spawned()) {
            World w = label.getWorld();
            w.playSound(base(w).add(0, 1, 0), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.2f);
            payout(before, ends);
        }
        timer = Tasks.later(plugin, this::endResult, RESULT_TICKS);
    }

    /**
     * The settling on the table: winning cells light up, losing chips are swept to the dealer, winnings are pushed
     * out beside the chips that won them, and each winner's take floats over the table.
     */
    private void payout(Map<UUID, Map<B, Long>> before, Map<UUID, Integer> ends) {
        World w = label.getWorld();
        Location at = base(w);
        Vector3f d = dealerFeet();
        Vector3f tray = new Vector3f(d.x, TOP + 0.006f, d.z + 0.6f);
        List<Long> values = service(plugin).settings().chips();
        Map<Cell, Integer> seen = new HashMap<>();
        Set<Cell> lit = new HashSet<>();
        List<String> winners = new ArrayList<>();
        boolean big = false, swept = false, pays = false;
        int order = 0;
        Vector3f lost = null, won = null;
        for (Map.Entry<UUID, Map<B, Long>> e : before.entrySet()) {
            long staked = 0, paid = 0;
            for (Map.Entry<B, Long> b : e.getValue().entrySet()) {
                B bet = b.getKey();
                if (bet.stays(result)) continue;
                long amount = b.getValue(), back = bet.payout(amount, result);
                staked += amount;
                paid += back;
                Cell c = chipCell(bet, ends.getOrDefault(e.getKey(), 0));
                if (c == null) continue;
                Vector3f spot = chipSpot(c, seen.merge(c, 1, Integer::sum) - 1);
                shown.addAll(settleStake(plugin, at, values, spot, chipSize(c), amount, back, tray, order++));
                if (back > amount) lit.add(c);
                if (back <= 0 && lost == null) lost = spot;
                if (back > amount && won == null) won = spot;
                if (back <= 0) swept = true;
                if (back > amount) pays = true;
            }
            if (paid > staked) {
                // What the player is up, the way the chat says it: the bets that won came back too.
                String name = Bukkit.getOfflinePlayer(e.getKey()).getName();
                winners.add("<white>" + MiniText.escape(name == null ? "?" : name) + " <gold><b>+" + service(plugin).money(paid - staked));
                if (paid >= 10 * staked) big = true;
            }
        }
        chipSounds(plugin, w, swept, pays);
        dealerSettles(plugin, dealer, lost, won);
        for (Cell c : lit) shown.add(winPlate(plugin, at, c.centre().x, TOP, c.centre().z, c.width() - 0.01f, c.depth() - 0.01f));
        lamp(plugin, winners.isEmpty() ? Lamp.IDLE : Lamp.WIN);
        if (!winners.isEmpty()) {
            Vector3f l = labelSpot();
            shown.add(winText(plugin, at(w, 0, l.y - 0.45f, l.z), winners, 0.45f));
        }
        if (big) bigWin(base(w).add(0, 1.4, 0));
    }

    /** A word over the table for the round (a dice total, a hand), popping in; gone with the round. */
    protected TextDisplay callout(Vector3f spot, String mini) {
        TextDisplay t = popText(plugin, at(label.getWorld(), spot.x, spot.y, spot.z), mini, 0.4f);
        shown.add(t);
        return t;
    }
    @Override
    void ambient(LuckyCasinoPlugin plugin, int beat) {
        if (!spawned()) return;
        switch (phase) {
            case IDLE -> {
                if (dealer == null) return;
                if (shuffles() && beat % 3 == 0) dealer.shuffle();
                else if (beat % 2 == 0) dealer.glance();
            }
            case BETTING -> clatter(label.getWorld());
            default -> {}
        }
    }

    /** Card games shuffle while they wait; dice and wheels do not. */
    protected boolean shuffles() {
        return false;
    }

    /** The result has been shown: the cards or dice go and the table is ready for the next round. */
    private void endResult() {
        if (phase != Phase.RESULT) return;
        cancelTimer();
        phase = Phase.IDLE;
        clearShown();
        if (!book.empty()) startBetting();
        labels();
    }

    /** Removes what the last round left on the table. */
    protected void clearShown() {
        for (Entity e : shown) e.remove();
        shown.clear();
        parts.removeIf(e -> !e.isValid());
    }

    @Override
    void finish(LuckyCasinoPlugin plugin) {
        book(plugin);
        if (phase == Phase.PLAYING) {
            cancelTimer();
            settle();
        }
        cancelTimer();
        // Bets left after the round (put down while the result showed) go back; craps bets carried over a roll
        // stay on the book, which outlives the entities, until the table is back.
        book.refundOpen();
        // Who was ready is forgotten: after a reload they confirm again.
        ready.clear();
        phase = Phase.IDLE;
        clearShown();
    }

    @Override
    void close(LuckyCasinoPlugin plugin) {
        closing = true;
        try {
            finish(plugin);
            // For good: what could not be taken back is rolled out now.
            book.close();
        } finally {
            cancelTimer();
            closing = false;
        }
    }

    private void cancelTimer() {
        if (timer != null) timer.cancel();
        timer = null;
    }

    @Override
    protected void cleared() {
        cells.clear();
        cellEnd.clear();
        main = null;
        label = null;
        dealer = null;
        chips.clear();
        shown.clear();
        clearedParts();
    }

    /** Forget the game's own entity references. */
    protected void clearedParts() {}

    // --- Signs ---

    private Component status(Player p) {
        Lang lang = plugin.lang();
        return switch (phase) {
            case IDLE -> lang.get(p, "roulette.status.idle");
            case BETTING -> lang.get(p, "roulette.status.betting", Lang.tag("seconds", countdown));
            case PLAYING -> lang.get(p, "game.status.playing");
            case RESULT -> MiniText.of(service(plugin).describe(p, result));
        };
    }

    protected void labels() {
        if (!spawned()) return;
        lamp(plugin, switch (phase) {
            case IDLE -> Lamp.IDLE;
            case BETTING -> Lamp.BETTING;
            case PLAYING -> Lamp.PLAYING;
            case RESULT -> null;
        });
        StringBuilder s = new StringBuilder("<gold><b>" + sign(plugin, "sign.title." + game()) + "</b>\n");
        switch (phase) {
            case IDLE -> s.append(sign(plugin, "sign.idle")).append("\n").append(sign(plugin, "sign.chips"));
            case BETTING -> s.append(sign(plugin, "sign.closing", "seconds", countdown)).append("\n")
                    .append(sign(plugin, "sign.start", "part", sign(plugin, "sign.part." + mainName()), "ready", readyCount(), "all", book.all().size()));
            case PLAYING -> s.append(sign(plugin, "sign.no-more"));
            case RESULT -> s.append(shortResult(result));
        }
        if (book != null && !book.history().isEmpty() && historyCount() > 0) {
            // The last results, newest first, the way a casino's result board shows them.
            s.append("\n").append(sign(plugin, "sign.history")).append("\n");
            int n = 0;
            for (O o : book.history()) {
                if (n++ >= historyCount()) break;
                s.append(historyMark(o)).append("  ");
            }
        }
        label.text(MiniText.of(s.toString().trim()));
    }

    /** "shoe", "shaker", "wheel": the main part, for the sign. */
    protected abstract String mainName();

    /** One past outcome on the sign, very short. */
    protected abstract String historyMark(O outcome);

    /**
     * How many past results the sign shows; none unless the game has a result board in a real casino
     * (baccarat, sic bo), so the other signs stay short.
     */
    protected int historyCount() {
        return 0;
    }
}
