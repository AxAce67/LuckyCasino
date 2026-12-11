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
        drawChips();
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
            // With a bet down: ready (the round plays once everyone betting is); otherwise, or sneaking, the board.
            if (!p.isSneaking() && phase == Phase.BETTING && !book.of(p.getUniqueId()).isEmpty()) {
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
        if (book != null && phase == Phase.IDLE && !book.empty() && plugin != null) startBetting();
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
        List<Long> values = service(plugin).settings().chips();
        int colour = 0;
        for (int i = 0; i < values.size(); i++) if (values.get(i) <= amount) colour = i;
        int height = (int) Math.min(6, Math.max(1, amount / values.get(colour)));
        List<ItemDisplay> out = new ArrayList<>();
        for (int h = 0; h < height; h++) {
            out.add(itemDisplay(plugin, at, Blackjack.picture(plugin.settings().blackjack().chipItem(), Settings.chipModel(colour),
                    Component.text("chip")), flat(new Vector3f(spot).add(0, 0.008f * h, 0), chipSize(c), h * 0.7f)));
        }
        return out;
    }

    /** Moves a stack of chips to {@code spot}, keeping its height, over {@code ticks}. */
    private void slideStack(List<ItemDisplay> stack, Cell c, Vector3f spot, int ticks) {
        for (int h = 0; h < stack.size(); h++) glide(stack.get(h), flat(new Vector3f(spot).add(0, 0.008f * h, 0), chipSize(c), h * 0.7f), ticks);
    }

    private void startBetting() {
        phase = Phase.BETTING;
        countdown = service(plugin).settings().bettingSeconds();
        cancelTimer();
        timer = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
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
                    book.clear(p);
                    plugin.lang().send(p, "roulette.left");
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
            Vector3f m = mainSpot();
            dealer.look(m.x, m.z);
        }
        int ticks = spawned() ? play(result) : 0;
        timer = Bukkit.getScheduler().runTaskLater(plugin, this::settle, Math.max(1, ticks));
    }

    private void settle() {
        timer = null;
        if (phase != Phase.PLAYING) return;
        phase = Phase.RESULT;
        // What was on the layout, for the dealer to take in and pay out once the book is settled.
        Map<UUID, Map<B, Long>> before = new HashMap<>();
        for (Map.Entry<UUID, Map<B, Long>> e : book.all().entrySet()) before.put(e.getKey(), new HashMap<>(e.getValue()));
        Map<UUID, Integer> ends = new HashMap<>(playerEnd);
        book.settle(result);
        labels();
        if (dealer != null) dealer.rest();
        if (spawned()) {
            World w = label.getWorld();
            w.playSound(base(w).add(0, 1, 0), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.2f);
            payout(before, ends);
        }
        timer = Bukkit.getScheduler().runTaskLater(plugin, this::endResult, RESULT_TICKS);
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
        Map<Cell, Integer> seen = new HashMap<>();
        Set<Cell> lit = new HashSet<>();
        List<String> winners = new ArrayList<>();
        boolean big = false;
        int sweep = 0, pay = 0;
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
                List<ItemDisplay> stake = chipStack(at, c, spot, amount);
                shown.addAll(stake);
                if (back > 0) {
                    lit.add(c);
                    // The winnings come from the dealer's tray and stop beside the stake.
                    if (back > amount) {
                        List<ItemDisplay> win = chipStack(at, c, tray, back - amount);
                        shown.addAll(win);
                        Vector3f beside = new Vector3f(spot).add(0.07f, 0, 0.02f);
                        Roulette.later(plugin, () -> slideStack(win, c, beside, 6), 14 + 3L * pay++);
                    }
                } else {
                    // Lost: the dealer takes the chips in.
                    Roulette.later(plugin, () -> slideStack(stake, c, tray, 6), 6 + 2L * sweep++);
                    Roulette.later(plugin, () -> stake.forEach(Entity::remove), 14 + 2L * sweep);
                }
            }
            if (paid > 0) {
                String name = Bukkit.getOfflinePlayer(e.getKey()).getName();
                winners.add("<white>" + MiniText.escape(name == null ? "?" : name) + " <gold><b>+" + service(plugin).money(paid));
                if (paid >= 10 * staked) big = true;
            }
        }
        if (sweep > 0) Roulette.later(plugin, () -> {
            if (spawned()) w.playSound(at(w, tray.x, TOP, tray.z), Sound.BLOCK_CHAIN_BREAK, 0.6f, 1.2f);
        }, 8);
        if (pay > 0) Roulette.later(plugin, () -> {
            if (spawned()) w.playSound(base(w).add(0, 1, 0), Sound.BLOCK_CHAIN_PLACE, 0.8f, 1.5f);
        }, 16);
        // The winning places glow gold.
        for (Cell c : lit) {
            BlockDisplay glow = block(plugin, at, Material.YELLOW_STAINED_GLASS, new Vector3f(c.centre().x, TOP + 0.004f, c.centre().z),
                    new Vector3f(c.width() - 0.01f, 0.002f, c.depth() - 0.01f));
            glow.setGlowing(true);
            glow.setGlowColorOverride(Color.fromRGB(0xffc83a));
            shown.add(glow);
            Location l = at(w, c.centre().x, TOP + 0.1f, c.centre().z);
            w.spawnParticle(Particle.HAPPY_VILLAGER, l, 5, c.width() / 3, 0.03, c.depth() / 3, 0);
        }
        if (!winners.isEmpty()) {
            // The take, rising gently over the table.
            Vector3f l = labelSpot();
            TextDisplay t = text(plugin, at(w, 0, l.y - 0.45f, l.z), 0.1f);
            t.text(MiniText.of(String.join("\n", winners.subList(0, Math.min(4, winners.size())))));
            shown.add(t);
            // A billboard turns its offset with the viewer, so it grows in place and rises by teleporting.
            t.setTeleportDuration(10);
            Roulette.later(plugin, () -> {
                if (!t.isValid()) return;
                glide(t, new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.45f), new Quaternionf()), 6);
                t.teleport(t.getLocation().add(0, 0.25, 0));
            }, 2);
        }
        if (big) {
            w.spawnParticle(Particle.FIREWORK, base(w).add(0, 1.4, 0), 40, 0.6, 0.3, 0.6, 0.08);
            w.playSound(base(w).add(0, 1, 0), Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1f, 1f);
            w.playSound(base(w).add(0, 1, 0), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.5f, 1.4f);
        }
    }

    /** A word over the table for the round (a dice total, a hand), popping in; gone with the round. */
    protected TextDisplay callout(Vector3f spot, String mini) {
        TextDisplay t = text(plugin, at(label.getWorld(), spot.x, spot.y, spot.z), 0.05f);
        t.text(MiniText.of(mini));
        shown.add(t);
        Roulette.later(plugin, () -> glide(t, new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.4f), new Quaternionf()), 4), 2);
        return t;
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
        if (phase == Phase.BETTING || phase == Phase.IDLE) book.refundAll();
        phase = Phase.IDLE;
        clearShown();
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
        StringBuilder s = new StringBuilder("<gold><b>" + game().toUpperCase(java.util.Locale.ROOT).replace("SICBO", "SIC BO").replace("BIGSIX", "BIG SIX") + "</b>\n");
        switch (phase) {
            case IDLE -> s.append("<gray>Right-click the layout to bet");
            case BETTING -> s.append("<yellow>Bets close in ").append(countdown)
                    .append("\n<gray>Right-click the ").append(mainName()).append(" to start <white>").append(readyCount()).append("/").append(book.all().size());
            case PLAYING -> s.append("<white>No more bets");
            case RESULT -> s.append(shortResult(result));
        }
        if (book != null && !book.history().isEmpty()) {
            s.append("\n<gray>");
            int n = 0;
            for (O o : book.history()) {
                if (n++ >= 8) break;
                s.append(historyMark(o)).append(' ');
            }
        }
        label.text(MiniText.of(s.toString().trim()));
    }

    /** "shoe", "shaker", "wheel": the main part, for the sign. */
    protected abstract String mainName();

    /** One past outcome on the sign, very short. */
    protected abstract String historyMark(O outcome);
}
