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

/** config.yml, checked as a whole: a bad edit is refused and the old settings stay. */
record Settings(PackSettings pack, SlotSettings slot) {

    record PackSettings(boolean enabled, boolean required, int port, String bind, String url) {}

    record SlotSettings(SlotRules rules, List<Long> bets, long cooldownMillis, long announceMultiplier,
                        Map<String, Look> looks) {
        long bet(int index) {
            return bets.get(Math.floorMod(index, bets.size()));
        }
    }

    /** How a symbol is drawn: a plain item, and the picture from the pack laid over it. */
    record Look(Material item, String model) {}

    static Settings read(FileConfiguration c) {
        PackSettings pack = new PackSettings(
                c.getBoolean("pack.enabled", true),
                c.getBoolean("pack.required", false),
                c.getInt("pack.port", 8174),
                c.getString("pack.bind", "0.0.0.0"),
                c.getString("pack.url", "").trim());
        if (pack.port() < 1 || pack.port() > 65535) throw new IllegalArgumentException("pack.port must be 1-65535");
        return new Settings(pack, slot(c.getConfigurationSection("slot")));
    }

    private static SlotSettings slot(ConfigurationSection s) {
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

        List<Long> bets = s.getLongList("bets");
        if (bets.isEmpty() || bets.stream().anyMatch(b -> b <= 0)) throw new IllegalArgumentException("slot.bets needs positive amounts");

        double cooldown = s.getDouble("cooldown", 0.5);
        if (cooldown < 0) throw new IllegalArgumentException("slot.cooldown cannot be negative");
        return new SlotSettings(rules, List.copyOf(bets), Math.round(cooldown * 1000),
                Math.max(0, s.getLong("announce-multiplier", 50)), Map.copyOf(looks));
    }

    static String percent(double x) {
        return String.format(Locale.ROOT, "%.1f%%", x * 100);
    }
}
