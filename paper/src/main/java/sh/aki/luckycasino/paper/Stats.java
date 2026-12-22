package sh.aki.luckycasino.paper;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import sh.aki.luckycasino.core.Ranking;

/** Bets and pays so far, per game: the return players actually got. */
final class Stats {
    private final File file;
    private final Logger log;
    private final YamlConfiguration data;
    private boolean dirty;
    /** Held while writing, so play goes on meanwhile and two saves do not mix. */
    private final Object writing = new Object();

    Stats(File file, Logger log) {
        this.file = file;
        this.log = log;
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    /** One round settled: the game's totals, and the player's for all time and this week. */
    synchronized void add(OfflinePlayer p, String game, long bet, long paid) {
        data.set(game + ".bet", data.getLong(game + ".bet") + bet);
        data.set(game + ".paid", data.getLong(game + ".paid") + paid);
        data.set(game + ".plays", data.getLong(game + ".plays") + 1);
        if (p != null) {
            String key = "players." + p.getUniqueId();
            if (p.getName() != null) data.set(key + ".name", p.getName());
            String week = Ranking.week(LocalDate.now());
            String was = data.getString(key + ".week.id");
            if (!week.equals(was)) {
                // Keep the week just ended, for rebates paid on it.
                if (was != null) {
                    data.set(key + ".last-week.id", was);
                    data.set(key + ".last-week.bet", data.getLong(key + ".week.bet"));
                    data.set(key + ".last-week.paid", data.getLong(key + ".week.paid"));
                }
                data.set(key + ".week", null);
                data.set(key + ".week.id", week);
            }
            String day = LocalDate.now().toString();
            if (!day.equals(data.getString(key + ".day.id"))) {
                data.set(key + ".day", null);
                data.set(key + ".day.id", day);
            }
            data.set(key + ".day.bet", data.getLong(key + ".day.bet") + bet);
            data.set(key + ".day.paid", data.getLong(key + ".day.paid") + paid);
            String g = key + ".games." + game;
            data.set(g + ".bet", data.getLong(g + ".bet") + bet);
            data.set(g + ".paid", data.getLong(g + ".paid") + paid);
            data.set(g + ".plays", data.getLong(g + ".plays") + 1);
            if (paid > bet) data.set(g + ".wins", data.getLong(g + ".wins") + 1);
            data.set(g + ".best", Math.max(data.getLong(g + ".best"), paid - bet));
            for (String period : new String[] {"all", "week"}) {
                Ranking.Entry e = entry(p.getUniqueId(), key + "." + period).plus(bet, paid);
                data.set(key + "." + period + ".bet", e.bet());
                data.set(key + "." + period + ".paid", e.paid());
                data.set(key + "." + period + ".plays", e.plays());
                data.set(key + "." + period + ".best", e.best());
            }
        }
        dirty = true;
    }

    private Ranking.Entry entry(UUID id, String path) {
        String name = data.getString("players." + id + ".name", id.toString().substring(0, 8));
        return new Ranking.Entry(id, name, data.getLong(path + ".bet"), data.getLong(path + ".paid"),
                data.getLong(path + ".plays"), data.getLong(path + ".best"));
    }

    /** Every player's totals for all time, or this week ({@code week} true; last week's count as nothing). */
    synchronized List<Ranking.Entry> players(boolean week) {
        ConfigurationSection s = data.getConfigurationSection("players");
        if (s == null) return List.of();
        String now = Ranking.week(LocalDate.now());
        List<Ranking.Entry> out = new ArrayList<>();
        for (String k : s.getKeys(false)) {
            UUID id;
            try {
                id = UUID.fromString(k);
            } catch (IllegalArgumentException e) {
                continue;
            }
            if (week && !now.equals(s.getString(k + ".week.id"))) continue;
            out.add(entry(id, "players." + k + (week ? ".week" : ".all")));
        }
        return out;
    }

    /** What a player bet and got back today, in settled rounds: {bet, paid}. */
    synchronized long[] today(UUID id) {
        String key = "players." + id + ".day";
        if (!LocalDate.now().toString().equals(data.getString(key + ".id"))) return new long[] {0, 0};
        return new long[] {data.getLong(key + ".bet"), data.getLong(key + ".paid")};
    }

    /** A value kept for a player (their own limit, a break), or {@code fallback}. */
    synchronized long playerValue(UUID id, String name, long fallback) {
        return data.getLong("players." + id + "." + name, fallback);
    }

    synchronized void setPlayerValue(UUID id, String name, Long value) {
        data.set("players." + id + "." + name, value);
        dirty = true;
    }

    /** One player's totals. */
    synchronized Ranking.Entry player(UUID id, boolean week) {
        String key = "players." + id;
        if (week && !Ranking.week(LocalDate.now()).equals(data.getString(key + ".week.id"))) {
            return new Ranking.Entry(id, data.getString(key + ".name", "?"), 0, 0, 0, 0);
        }
        return entry(id, key + (week ? ".week" : ".all"));
    }

    /** One player's totals in one game, kept since this version. {@code wins}: rounds that paid more than the bet. */
    record Game(String id, long bet, long paid, long plays, long wins, long best) {
        long net() {
            return paid - bet;
        }
    }

    /** A player's totals per game, most played first. */
    synchronized List<Game> games(UUID id) {
        ConfigurationSection s = data.getConfigurationSection("players." + id + ".games");
        if (s == null) return List.of();
        List<Game> out = new ArrayList<>();
        for (String g : s.getKeys(false)) {
            out.add(new Game(g, s.getLong(g + ".bet"), s.getLong(g + ".paid"), s.getLong(g + ".plays"), s.getLong(g + ".wins"), s.getLong(g + ".best")));
        }
        out.sort((a, b) -> Long.compare(b.plays(), a.plays()));
        return out;
    }

    /** A player who has played, by name (any case), or null. */
    synchronized UUID find(String name) {
        ConfigurationSection s = data.getConfigurationSection("players");
        if (s == null) return null;
        // A name can sit on an old entry of someone who renamed since: take the one who played last.
        UUID found = null;
        String latest = "";
        for (String k : s.getKeys(false)) {
            if (!name.equalsIgnoreCase(s.getString(k + ".name"))) continue;
            String day = s.getString(k + ".day.id", "");
            if (found != null && day.compareTo(latest) <= 0) continue;
            try {
                found = UUID.fromString(k);
                latest = day;
            } catch (IllegalArgumentException ignored) {
                // Not a player's entry.
            }
        }
        return found;
    }

    synchronized boolean known(UUID id) {
        return data.contains("players." + id);
    }

    synchronized String playerString(UUID id, String name) {
        return data.getString("players." + id + "." + name, "");
    }

    synchronized void setPlayerString(UUID id, String name, String value) {
        data.set("players." + id + "." + name, value);
        dirty = true;
    }

    /** What a player bet and got back last week (Monday to Sunday), {bet, paid}; zeros if they did not play then. */
    synchronized long[] lastWeek(UUID id) {
        String key = "players." + id;
        String last = Ranking.week(LocalDate.now().minusWeeks(1));
        // Not played yet this week: "week" still holds last week.
        if (last.equals(data.getString(key + ".week.id"))) return new long[] {data.getLong(key + ".week.bet"), data.getLong(key + ".week.paid")};
        if (last.equals(data.getString(key + ".last-week.id"))) return new long[] {data.getLong(key + ".last-week.bet"), data.getLong(key + ".last-week.paid")};
        return new long[] {0, 0};
    }

    synchronized long bet(String game) {
        return data.getLong(game + ".bet");
    }

    synchronized long paid(String game) {
        return data.getLong(game + ".paid");
    }

    /** Writes the file if anything changed; returns false if it could not be written. */
    boolean save() {
        synchronized (writing) {
            String text;
            synchronized (this) {
                if (!dirty) return true;
                text = data.saveToString();
                dirty = false;
            }
            try {
                // Beside it first: a crash halfway leaves the old file whole.
                Path next = file.toPath().resolveSibling(file.getName() + ".new");
                Files.writeString(next, text);
                Files.move(next, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
                return true;
            } catch (IOException e) {
                synchronized (this) {
                    dirty = true;
                }
                log.log(Level.WARNING, "Could not save " + file.getName(), e);
                return false;
            }
        }
    }
}
