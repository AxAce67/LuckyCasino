package sh.aki.luckycasino.paper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import sh.aki.luckycasino.core.SlotRules;
import sh.aki.luckycasino.core.blackjack.BlackjackRules;
import sh.aki.luckycasino.core.blackjack.Card;
import sh.aki.luckycasino.core.blackjack.Shoe;

/** config.yml, checked as a whole: a bad edit is refused and the old settings stay. */
record Settings(PackSettings pack, LimitSettings limits, SlotSettings slot, BlackjackSettings blackjack, RouletteSettings roulette,
                TableGameSettings baccarat, TableGameSettings sicbo, TableGameSettings bigsix, TableGameSettings craps, TableGameSettings race, HoldemSettings holdem, KenoSettings keno,
                AnnounceSettings announce, LogSettings log, VipSettings vip, String language, List<Long> chips, long betStep) {

    /** Big wins told to everyone: won at least {@code minWin}, or paid {@code multiplier} times the bet (0: never). */
    record AnnounceSettings(long minWin, long multiplier, String webhook) {}

    record LogSettings(boolean enabled, int keepDays) {}

    record VipRank(String id, String name, long bet, double rebate) {}

    /** Ranks lowest first. */
    record VipSettings(boolean enabled, boolean announce, List<VipRank> ranks) {}

    /** The slots' progressive jackpot: share of each bet added to the pool, and where the pool starts. */
    record Progressive(boolean enabled, double rate, long seed) {}

    /** Daily caps for everyone (0: none), and whether players may set their own and take breaks. */
    record LimitSettings(long dailyBet, long dailyLoss, boolean self, int maxPauseHours) {}

    record PackSettings(boolean enabled, boolean required, int port, String bind, String url) {}

    record SlotSettings(SlotRules rules, List<Long> bets, long cooldownMillis, long announceMultiplier,
                        Map<String, Look> looks, Progressive progressive) {
        long bet(int index) {
            return bets.get(Math.floorMod(index, bets.size()));
        }
    }

    record BlackjackSettings(BlackjackRules rules, List<Long> bets, int bettingSeconds, int turnSeconds,
                             Material cardItem, Material chipItem) {
        long bet(int index) {
            return bets.get(Math.floorMod(index, bets.size()));
        }
    }

    /** @param maxBet most one player can have on one spin, 0 for no limit */
    record RouletteSettings(List<Long> chips, int bettingSeconds, long maxBet) {
        long chip(int index) {
            return chips.get(Math.floorMod(index, chips.size()));
        }
    }

    /**
     * Baccarat, sic bo and big six: chip values, seconds to bet at a table, and the most one player
     * can have on one round (0 for no limit).
     */
    record TableGameSettings(List<Long> chips, int bettingSeconds, long maxBet) {
        long chip(int index) {
            return chips.get(Math.floorMod(index, chips.size()));
        }
    }

    record KenoSettings(List<Long> bets) {}

    record HoldemSettings(List<Long> antes, int turnSeconds) {
        long ante(int index) {
            return antes.get(Math.floorMod(index, antes.size()));
        }
    }

    /** How a symbol is drawn: a plain item, and the picture from the pack laid over it. */
    record Look(Material item, String model) {}

    static final String CARD_BACK = "luckycasino:card_back";
    static final String CHIP = "luckycasino:chip";
    static final String SLOT_MACHINE = "luckycasino:slot_machine";
    static final String BJ_TABLE = "luckycasino:bj_table";
    static final String DEALER = "luckycasino:dealer", DEALER_ARM = "luckycasino:dealer_arm";
    static final String ROULETTE_BOWL = "luckycasino:roulette_bowl";
    static final String ROULETTE_HEAD = "luckycasino:roulette_head";
    static final String ROULETTE_BALL = "luckycasino:roulette_ball";
    static final String ROULETTE_DOLLY = "luckycasino:roulette_dolly";
    static final String ROULETTE_TABLE = "luckycasino:roulette_table", ROULETTE_FRET = "luckycasino:roulette_fret";
    static final String SLOT_BET = "luckycasino:slot_button_bet", SLOT_MAX = "luckycasino:slot_button_max", SLOT_SPIN = "luckycasino:slot_button_spin";
    static final String BAC_TABLE = "luckycasino:bac_table", SICBO_TABLE = "luckycasino:sicbo_table", SICBO_SHAKER = "luckycasino:sicbo_shaker";
    static final String BIGSIX_TABLE = "luckycasino:bigsix_table", BIGSIX_WHEEL = "luckycasino:bigsix_wheel", BIGSIX_STAND = "luckycasino:bigsix_stand";
    static final String HOLDEM_TABLE = "luckycasino:holdem_table", CRAPS_TABLE = "luckycasino:craps_table", RACE_TABLE = "luckycasino:race_table";
    /** 3D models, drawn over the card item. */
    static final List<String> MODELS = List.of(SLOT_MACHINE, BJ_TABLE, DEALER, DEALER_ARM, ROULETTE_BOWL, ROULETTE_HEAD, ROULETTE_BALL,
            ROULETTE_DOLLY, ROULETTE_TABLE, ROULETTE_FRET, SLOT_BET, SLOT_MAX, SLOT_SPIN,
            BAC_TABLE, SICBO_TABLE, SICBO_SHAKER, BIGSIX_TABLE, BIGSIX_WHEEL, BIGSIX_STAND, HOLDEM_TABLE, CRAPS_TABLE, RACE_TABLE,
            horseModel(1), horseModel(2), horseModel(3), horseModel(4), horseModel(5));
    /** Roulette chips, smallest value first; the chip values in the config take these colours in turn. */
    static final List<String> CHIP_COLOURS = List.of("white", "red", "green", "black", "purple", "orange", "yellow");

    static String chipModel(int index) {
        return "luckycasino:chip_" + CHIP_COLOURS.get(Math.floorMod(index, CHIP_COLOURS.size()));
    }

    static String horseModel(int n) {
        return "luckycasino:horse_" + n;
    }

    static String dieModel(int n) {
        return "luckycasino:die_" + n;
    }

    static String cardModel(Card c) {
        return "luckycasino:card_" + c.id();
    }

    /** Every picture in the pack, by the plain item it is drawn over. */
    Map<Material, List<String>> models() {
        Map<Material, List<String>> out = new LinkedHashMap<>();
        for (Look look : slot.looks().values()) {
            if (!look.model().isEmpty()) out.computeIfAbsent(look.item(), k -> new ArrayList<>()).add(look.model());
        }
        List<String> cards = out.computeIfAbsent(blackjack.cardItem(), k -> new ArrayList<>());
        for (Card.Suit suit : Card.Suit.values()) {
            for (int rank = 1; rank <= 13; rank++) cards.add(cardModel(new Card(rank, suit)));
        }
        cards.add(CARD_BACK);
        cards.addAll(MODELS);
        for (int n = 1; n <= 6; n++) cards.add(dieModel(n));
        out.computeIfAbsent(blackjack.chipItem(), k -> new ArrayList<>()).add(CHIP);
        for (int i = 0; i < CHIP_COLOURS.size(); i++) out.get(blackjack.chipItem()).add(chipModel(i));
        return out;
    }

    static Settings read(FileConfiguration c) {
        PackSettings pack = new PackSettings(
                c.getBoolean("pack.enabled", true),
                c.getBoolean("pack.required", false),
                c.getInt("pack.port", 8174),
                c.getString("pack.bind", "0.0.0.0"),
                c.getString("pack.url", "").trim());
        if (pack.port() < 1 || pack.port() > 65535) throw new IllegalArgumentException("pack.port must be 1-65535");
        List<Long> chips = chips(c);
        return new Settings(pack, limits(c.getConfigurationSection("limits")), slot(c.getConfigurationSection("slot"), chips),
                blackjack(c.getConfigurationSection("blackjack"), chips), roulette(c.getConfigurationSection("roulette"), chips),
                tableGame(c, "baccarat", 15, chips), tableGame(c, "sicbo", 20, chips), tableGame(c, "bigsix", 20, chips),
                tableGame(c, "craps", 20, chips), tableGame(c, "race", 20, chips), holdem(c.getConfigurationSection("holdem"), chips),
                new KenoSettings(chips), announce(c.getConfigurationSection("announce")), log(c.getConfigurationSection("log")),
                vip(c.getConfigurationSection("vip")), language(c.getString("language", "auto")), chips, betStep(c));
    }

    /** Bets go up and down in this much, from it up; the chips are quick picks. */
    private static long betStep(FileConfiguration c) {
        long step = c.getLong("bet-step", 100);
        if (step <= 0) throw new IllegalArgumentException("bet-step must be 1 or more");
        return step;
    }

    static final List<Long> DEFAULT_CHIPS = List.of(100L, 500L, 1_000L, 5_000L, 10_000L, 50_000L, 100_000L);

    /** The amounts players bet in, every game alike, smallest first. */
    private static List<Long> chips(FileConfiguration c) {
        if (!c.contains("chips")) return DEFAULT_CHIPS;
        List<Long> chips = c.getLongList("chips");
        if (chips.isEmpty() || chips.size() > CHIP_COLOURS.size()) {
            throw new IllegalArgumentException("chips needs 1 to " + CHIP_COLOURS.size() + " amounts");
        }
        for (int i = 0; i < chips.size(); i++) {
            if (chips.get(i) <= 0 || (i > 0 && chips.get(i) <= chips.get(i - 1))) {
                throw new IllegalArgumentException("chips must be positive and go up, smallest first");
            }
        }
        return List.copyOf(chips);
    }

    private static String language(String s) {
        String l = s.trim().toLowerCase(Locale.ROOT);
        if (!l.equals("auto") && !l.equals("en") && !l.equals("ja")) throw new IllegalArgumentException("language must be auto, en or ja");
        return l;
    }

    private static AnnounceSettings announce(ConfigurationSection s) {
        if (s == null) return new AnnounceSettings(10_000, 50, "");
        long min = s.getLong("min-win", 10_000), times = s.getLong("multiplier", 50);
        if (min < 0 || times < 0) throw new IllegalArgumentException("announce.min-win and announce.multiplier cannot be negative");
        String hook = s.getString("discord-webhook", "").trim();
        if (!hook.isEmpty() && !hook.startsWith("https://")) throw new IllegalArgumentException("announce.discord-webhook must start with https://");
        return new AnnounceSettings(min, times, hook);
    }

    private static LogSettings log(ConfigurationSection s) {
        if (s == null) return new LogSettings(true, 90);
        int keep = s.getInt("keep-days", 90);
        if (keep < 0) throw new IllegalArgumentException("log.keep-days cannot be negative");
        return new LogSettings(s.getBoolean("enabled", true), keep);
    }

    static final List<VipRank> DEFAULT_RANKS = List.of(
            new VipRank("bronze", "<#d08a4a>Bronze", 10_000, 0.005),
            new VipRank("silver", "<#d0d6dc>Silver", 100_000, 0.01),
            new VipRank("gold", "<#ffc83a>Gold", 1_000_000, 0.02),
            new VipRank("diamond", "<#5ce1e6>Diamond", 10_000_000, 0.03));

    private static VipSettings vip(ConfigurationSection s) {
        if (s == null) return new VipSettings(true, true, DEFAULT_RANKS);
        List<VipRank> ranks = new ArrayList<>();
        long last = 0;
        for (Map<?, ?> m : s.getMapList("ranks")) {
            String id = String.valueOf(m.get("id"));
            if (!(m.get("bet") instanceof Number bet) || bet.longValue() <= 0) throw new IllegalArgumentException("vip.ranks." + id + " needs bet: <positive amount>");
            double rebate = m.get("rebate") instanceof Number r ? r.doubleValue() : 0;
            if (rebate < 0 || rebate > 0.5) throw new IllegalArgumentException("vip.ranks." + id + ": rebate must be between 0 and 0.5");
            if (bet.longValue() <= last) throw new IllegalArgumentException("vip.ranks must go from the smallest bet to the biggest");
            last = bet.longValue();
            Object name = m.get("name");
            ranks.add(new VipRank(id, name == null ? id : String.valueOf(name), bet.longValue(), rebate));
        }
        if (!s.contains("ranks")) ranks.addAll(DEFAULT_RANKS);
        return new VipSettings(s.getBoolean("enabled", true), s.getBoolean("announce", true), List.copyOf(ranks));
    }

    private static LimitSettings limits(ConfigurationSection s) {
        if (s == null) return new LimitSettings(0, 0, true, 720);
        long bet = s.getLong("daily-bet", 0), loss = s.getLong("daily-loss", 0);
        int pause = s.getInt("max-pause-hours", 720);
        if (bet < 0 || loss < 0) throw new IllegalArgumentException("limits.daily-bet and limits.daily-loss cannot be negative");
        if (pause < 1) throw new IllegalArgumentException("limits.max-pause-hours must be 1 or more");
        return new LimitSettings(bet, loss, s.getBoolean("self", true), pause);
    }

    private static SlotSettings slot(ConfigurationSection s, List<Long> bets) {
        if (s == null) throw new IllegalArgumentException("slot is missing");

        Map<String, Look> looks = new LinkedHashMap<>();
        ConfigurationSection symbols = s.getConfigurationSection("symbols");
        if (symbols == null) throw new IllegalArgumentException("slot.symbols is missing");
        for (String id : symbols.getKeys(false)) {
            String item = symbols.getString(id + ".item", "");
            Material m = Material.matchMaterial(item);
            if (m == null || !m.isItem() || m.isAir()) throw new IllegalArgumentException("slot.symbols." + id + ": unknown item " + item);
            looks.put(id, new Look(m, symbols.getString(id + ".model", "").trim()));
        }

        List<List<String>> reels = new ArrayList<>();
        for (Object o : s.getList("reels", List.of())) {
            if (!(o instanceof List<?> list)) throw new IllegalArgumentException("slot.reels: each reel is a list");
            List<String> reel = new ArrayList<>();
            for (Object sym : list) {
                String id = String.valueOf(sym);
                if (!looks.containsKey(id)) throw new IllegalArgumentException("slot.reels: " + id + " is not in slot.symbols");
                reel.add(id);
            }
            reels.add(reel);
        }

        List<SlotRules.Pay> pays = new ArrayList<>();
        for (Map<?, ?> m : s.getMapList("pays")) {
            String line = String.valueOf(m.get("line"));
            Object x = m.get("pays");
            if (!(x instanceof Number n)) throw new IllegalArgumentException("slot.pays: " + line + " needs pays: <number>");
            SlotRules.Pay pay = SlotRules.Pay.parse(line, n.longValue(), Boolean.TRUE.equals(m.get("jackpot")));
            for (String token : pay.pattern()) {
                if (token.equals("*")) continue;
                for (String id : token.split("\\|")) {
                    if (!looks.containsKey(id)) throw new IllegalArgumentException("slot.pays: " + id + " is not in slot.symbols");
                }
            }
            pays.add(pay);
        }
        SlotRules rules = new SlotRules(reels, pays);
        rules.odds(); // refuses tables too large to count

        double cooldown = s.getDouble("cooldown", 0.5);
        if (cooldown < 0) throw new IllegalArgumentException("slot.cooldown cannot be negative");
        ConfigurationSection j = s.getConfigurationSection("progressive");
        boolean on = j == null || j.getBoolean("enabled", true);
        double rate = j == null ? 0.01 : j.getDouble("share", 0.01);
        long seed = j == null ? 10_000 : j.getLong("seed", 10_000);
        if (rate < 0 || rate > 0.5) throw new IllegalArgumentException("slot.progressive.share must be between 0 and 0.5");
        if (seed < 0) throw new IllegalArgumentException("slot.progressive.seed cannot be negative");
        return new SlotSettings(rules, bets, Math.round(cooldown * 1000),
                Math.max(0, s.getLong("announce-multiplier", 50)), Map.copyOf(looks), new Progressive(on, rate, seed));
    }

    private static BlackjackSettings blackjack(ConfigurationSection s, List<Long> bets) {
        if (s == null) throw new IllegalArgumentException("blackjack is missing");
        String pays = s.getString("blackjack-pays", "3:2");
        String[] ratio = pays.split(":");
        if (ratio.length != 2) throw new IllegalArgumentException("blackjack.blackjack-pays must look like 3:2");
        BlackjackRules rules;
        try {
            rules = new BlackjackRules(s.getInt("decks", 6), s.getDouble("penetration", 0.75),
                    s.getBoolean("dealer-hits-soft-17", false), Integer.parseInt(ratio[0].trim()), Integer.parseInt(ratio[1].trim()),
                    s.getBoolean("double-after-split", true), s.getInt("max-hands", 4));
            new Shoe(rules.decks(), rules.penetration(), new java.util.SplittableRandom());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("blackjack.blackjack-pays must look like 3:2");
        }
        int betting = s.getInt("betting-seconds", 8), turn = s.getInt("turn-seconds", 20);
        if (betting < 1 || turn < 5) throw new IllegalArgumentException("blackjack.betting-seconds must be 1 or more and turn-seconds 5 or more");
        return new BlackjackSettings(rules, bets, betting, turn,
                item(s, "card-item", "paper"), item(s, "chip-item", "red_dye"));
    }

    private static RouletteSettings roulette(ConfigurationSection s, List<Long> chips) {
        if (s == null) throw new IllegalArgumentException("roulette is missing");
        int betting = s.getInt("betting-seconds", 20);
        if (betting < 5) throw new IllegalArgumentException("roulette.betting-seconds must be 5 or more");
        long max = s.getLong("max-bet", 0);
        if (max < 0) throw new IllegalArgumentException("roulette.max-bet cannot be negative");
        return new RouletteSettings(chips, betting, max);
    }

    /** A missing section takes the defaults, so configs from older versions keep working. */
    private static TableGameSettings tableGame(FileConfiguration c, String name, int seconds, List<Long> chips) {
        ConfigurationSection s = c.getConfigurationSection(name);
        if (s == null) return new TableGameSettings(chips, seconds, 0);
        int betting = s.getInt("betting-seconds", seconds);
        if (betting < 5) throw new IllegalArgumentException(name + ".betting-seconds must be 5 or more");
        long max = s.getLong("max-bet", 0);
        if (max < 0) throw new IllegalArgumentException(name + ".max-bet cannot be negative");
        return new TableGameSettings(chips, betting, max);
    }

    private static HoldemSettings holdem(ConfigurationSection s, List<Long> antes) {
        if (s == null) return new HoldemSettings(antes, 20);
        int turn = s.getInt("turn-seconds", 20);
        if (turn < 5) throw new IllegalArgumentException("holdem.turn-seconds must be 5 or more");
        return new HoldemSettings(antes, turn);
    }

    private static Material item(ConfigurationSection s, String key, String fallback) {
        String name = s.getString(key, fallback);
        Material m = Material.matchMaterial(name);
        if (m == null || !m.isItem() || m.isAir()) throw new IllegalArgumentException(s.getCurrentPath() + "." + key + ": unknown item " + name);
        return m;
    }

    static String percent(double x) {
        return String.format(Locale.ROOT, "%.1f%%", x * 100);
    }
}
