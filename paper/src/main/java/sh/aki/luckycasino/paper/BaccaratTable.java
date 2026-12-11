package sh.aki.luckycasino.paper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.joml.Vector3f;
import sh.aki.luckycasino.core.baccarat.Baccarat;
import sh.aki.luckycasino.core.baccarat.BaccaratBet;
import sh.aki.luckycasino.core.blackjack.Card;

/**
 * A baccarat table: five bets in a row before the players, the player's and banker's cards dealt
 * from the shoe into their boxes. Same numbers as tools/draw-tables.py.
 */
final class BaccaratTable extends SharedTable<BaccaratBet, Baccarat.Coup> {
    private static final float HALF_X = 1.5f, Z0 = -0.7f, Z1 = 0.7f, RAIL = 0.14f;
    private static final float CARDS_Z = -0.28f, PLAYER_X = -0.45f, BANKER_X = 0.45f, CARD = 0.3f, CARD_STEP = 0.2f;
    private static final float BET_Z = 0.25f, BET_W = 0.38f, BET_D = 0.36f;
    private static final float[] BET_X = {-0.84f, -0.42f, 0f, 0.42f, 0.84f};
    private static final Vector3f SHOE = new Vector3f(1.12f, TOP, -0.35f);

    BaccaratTable(UUID id, String world, int x, int y, int z, int facing) {
        super(id, world, x, y, z, facing);
    }

    @Override
    String game() {
        return "baccarat";
    }

    @Override
    SharedGame<BaccaratBet, Baccarat.Coup> service(LuckyCasinoPlugin plugin) {
        return plugin.baccarat();
    }

    @Override
    protected Map<BaccaratBet, Cell> layout() {
        Map<BaccaratBet, Cell> out = new LinkedHashMap<>();
        String[] text = {"P PAIR", "PLAYER", "TIE", "BANKER", "B PAIR"};
        Material[] plain = {Material.LIGHT_BLUE_CONCRETE, Material.BLUE_CONCRETE, Material.LIME_CONCRETE, Material.RED_CONCRETE, Material.PINK_CONCRETE};
        for (int i = 0; i < 5; i++) {
            out.put(BaccaratBet.values()[i], new Cell(new Vector3f(BET_X[i], TOP, BET_Z), BET_W, BET_D, plain[i], text[i]));
        }
        return out;
    }

    @Override
    protected Interaction buildTable(LuckyCasinoPlugin plugin, World w, Location at) {
        model(plugin, at, Settings.BAC_TABLE, new Vector3f(0, 0, 0), 2f, 0);
        float width = 2 * HALF_X;
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(0, 0.45f, 0), new Vector3f(width - 0.24f, 0.9f, Z1 - Z0 - 0.24f));
        plainBlock(plugin, at, Material.GREEN_WOOL, new Vector3f(0, TOP - 0.05f, 0), new Vector3f(width, 0.1f, Z1 - Z0));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(0, TOP, Z1 - RAIL / 2), new Vector3f(width, 0.11f, RAIL));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(-HALF_X + RAIL / 2, TOP, 0), new Vector3f(RAIL, 0.11f, Z1 - Z0));
        plainBlock(plugin, at, Material.BROWN_TERRACOTTA, new Vector3f(HALF_X - RAIL / 2, TOP, 0), new Vector3f(RAIL, 0.11f, Z1 - Z0));
        for (float x : new float[] {PLAYER_X, BANKER_X}) {
            plainBlock(plugin, at, x < 0 ? Material.LIGHT_BLUE_CARPET : Material.RED_CARPET, new Vector3f(x, TOP + 0.002f, CARDS_Z),
                    new Vector3f(0.68f, 0.002f, 0.28f));
        }
        plainBlock(plugin, at, Material.DARK_OAK_PLANKS, new Vector3f(SHOE.x, TOP + 0.065f, SHOE.z), new Vector3f(0.22f, 0.13f, 0.32f));
        return clickable(plugin, at(w, SHOE.x, TOP - 0.02f, SHOE.z), 0.34f, 0.2f);
    }

    @Override
    protected int play(Baccarat.Coup c) {
        World w = label.getWorld();
        Location at = base(w);
        // Player, banker, player, banker from the shoe, face up, then any third cards turned sideways as at a real table.
        int[] tick = {0};
        record Deal(Card card, boolean player, int index) {}
        List<Deal> deals = new java.util.ArrayList<>(List.of(new Deal(c.player().get(0), true, 0), new Deal(c.banker().get(0), false, 0),
                new Deal(c.player().get(1), true, 1), new Deal(c.banker().get(1), false, 1)));
        if (c.player().size() > 2) deals.add(new Deal(c.player().get(2), true, 2));
        if (c.banker().size() > 2) deals.add(new Deal(c.banker().get(2), false, 2));
        int step = 18;
        for (Deal d : deals) {
            tick[0] += step;
            Roulette.later(plugin, () -> {
                if (!spawned() || phase != Phase.PLAYING) return;
                float x = (d.player ? PLAYER_X : BANKER_X) + (d.index - 1) * CARD_STEP;
                float spin = d.index == 2 ? (float) Math.PI / 2 : 0;
                shown.add(itemDisplay(plugin, at, plugin.blackjack().card(d.card), flat(new Vector3f(x, TOP + 0.004f, CARDS_Z), CARD, spin)));
                w.playSound(at(w, x, TOP, CARDS_Z), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.2f);
                if (dealer != null) dealer.look(x, CARDS_Z);
            }, tick[0]);
        }
        return tick[0] + 20;
    }

    @Override
    protected SharedBoard<BaccaratBet, Baccarat.Coup> board(Player p, Book<BaccaratBet, Baccarat.Coup> book, Supplier<Component> status, Runnable ready) {
        return new BaccaratBoard(plugin, p, book, status, ready);
    }

    @Override
    protected Vector3f dealerFeet() {
        return new Vector3f(0, 0, -1.15f);
    }

    @Override
    protected Vector3f mainSpot() {
        return SHOE;
    }

    @Override
    protected Vector3f labelSpot() {
        return new Vector3f(0, TOP + 1.05f, Z0 - 0.1f);
    }

    @Override
    protected String shortResult(Baccarat.Coup c) {
        return "<aqua>P " + c.playerPoints() + "</aqua> <white>-</white> <red>B " + c.bankerPoints() + "</red> <white>"
                + switch (c.winner()) {
                    case PLAYER -> "PLAYER";
                    case BANKER -> "BANKER";
                    case TIE -> "TIE";
                };
    }

    @Override
    protected String mainName() {
        return "shoe";
    }

    @Override
    protected String historyMark(Baccarat.Coup c) {
        return switch (c.winner()) {
            case PLAYER -> "<aqua>P</aqua>";
            case BANKER -> "<red>B</red>";
            case TIE -> "<green>T</green>";
        };
    }

    @Override
    protected List<Solid> solids() {
        return List.of(new Solid(-HALF_X, Z0, HALF_X, Z1, 0, 1));
    }
}
