package sh.aki.luckycasino.paper;

import sh.aki.luckycasino.core.Ranking;
import java.util.List;
import java.util.Locale;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import sh.aki.luckycasino.core.SlotRules;
import sh.aki.luckycasino.core.blackjack.BlackjackRound;
import sh.aki.luckycasino.core.blackjack.BlackjackRules;

final class CasinoCommand implements TabExecutor {
    private final LuckyCasinoPlugin plugin;

    CasinoCommand(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Lang lang = plugin.lang();
        String sub = args.length == 0 ? "slot" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "slot", "slots" -> {
                if (!(sender instanceof Player p)) {
                    lang.send(sender, "players-only");
                } else if (!p.hasPermission("luckycasino.menu") || !p.hasPermission("luckycasino.play")) {
                    lang.send(p, "no-permission");
                } else {
                    plugin.openSlots(p);
                }
            }
            case "blackjack", "bj" -> {
                if (!(sender instanceof Player p)) {
                    lang.send(sender, "players-only");
                } else if (args.length >= 2) {
                    move(p, args[1]);
                } else if (!p.hasPermission("luckycasino.menu") || !p.hasPermission("luckycasino.play")) {
                    lang.send(p, "no-permission");
                } else {
                    plugin.openBlackjack(p);
                }
            }
            case "roulette", "rl" -> {
                if (!(sender instanceof Player p)) {
                    lang.send(sender, "players-only");
                } else if (!p.hasPermission("luckycasino.menu") || !p.hasPermission("luckycasino.play")) {
                    lang.send(p, "no-permission");
                } else {
                    plugin.openRoulette(p);
                }
            }
            case "baccarat", "bac", "sicbo", "dice", "bigsix", "wheel", "holdem", "poker", "craps", "race", "horses", "keno" -> {
                if (!(sender instanceof Player p)) {
                    lang.send(sender, "players-only");
                } else if (!p.hasPermission("luckycasino.menu") || !p.hasPermission("luckycasino.play")) {
                    lang.send(p, "no-permission");
                } else {
                    plugin.openGame(p, canonical(sub));
                }
            }
            case "odds" -> odds(sender);
            case "top", "rank", "ranking" -> top(plugin, sender, args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "week");
            case "limit", "limits" -> {
                if (!(sender instanceof Player p)) lang.send(sender, "players-only");
                else if (plugin.money() == null) lang.send(p, "no-economy");
                else plugin.limits().command(p, args);
            }
            case "pause", "break" -> {
                if (!(sender instanceof Player p)) lang.send(sender, "players-only");
                else plugin.limits().pause(p, args);
            }
            case "me", "stats" -> {
                if (!(sender instanceof Player p)) lang.send(sender, "players-only");
                else me(p);
            }
            case "place" -> {
                if (!admin(sender)) return true;
                if (!(sender instanceof Player p)) {
                    lang.send(sender, "players-only");
                    return true;
                }
                String game = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "slot";
                game = canonical(game);
                if (!Tables.GAMES.contains(game)) {
                    lang.send(p, "usage");
                    return true;
                }
                Block target = p.getTargetBlockExact(6);
                if (target == null || !target.getRelative(0, 1, 0).isPassable()) {
                    lang.send(p, "no-place");
                    return true;
                }
                // Face the player, snapped to the nearest side.
                int facing = Math.floorMod(Math.round((p.getLocation().getYaw() + 180) / 90f) * 90, 360);
                if (plugin.tables().place(game, p.getWorld(), target.getX(), target.getY() + 1, target.getZ(), facing) == null) {
                    lang.send(p, "place.overlap");
                } else {
                    lang.send(p, "placed." + game);
                }
            }
            case "remove" -> {
                if (!admin(sender)) return true;
                if (!(sender instanceof Player p)) {
                    lang.send(sender, "players-only");
                    return true;
                }
                // A little slack round the ray: some click boxes are thin (the betting circles).
                var hit = p.getWorld().rayTraceEntities(p.getEyeLocation(), p.getEyeLocation().getDirection(), 6, 0.25,
                        e -> plugin.tables().byPart(e) != null);
                Table t = hit == null || hit.getHitEntity() == null ? null : plugin.tables().byPart(hit.getHitEntity());
                if (t == null || !plugin.tables().remove(t)) lang.send(p, "no-table");
                else lang.send(p, "removed");
            }
            case "build" -> {
                if (!admin(sender)) return true;
                if (!(sender instanceof Player p)) {
                    lang.send(sender, "players-only");
                    return true;
                }
                String step = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
                switch (step) {
                    case "confirm" -> plugin.builder().confirm(p);
                    case "undo" -> plugin.builder().undo(p);
                    default -> plugin.builder().ask(p);
                }
            }
            case "reload" -> {
                if (!admin(sender)) return true;
                try {
                    plugin.reload();
                    lang.send(sender, "reloaded");
                } catch (Exception e) {
                    lang.send(sender, "reload-failed", Lang.tag("error", String.valueOf(e.getMessage())));
                }
            }
            default -> lang.send(sender, "usage");
        }
        return true;
    }

    /** /casino bj hit|stand|double|split, from the buttons in chat. */
    private void move(Player p, String name) {
        BlackjackRound.Action a;
        try {
            a = BlackjackRound.Action.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            plugin.lang().send(p, "usage");
            return;
        }
        Blackjack.Game g = plugin.blackjack().gameOf(p);
        if (g == null) plugin.lang().send(p, "bj.no-game");
        else g.act(p, a);
    }

    /** Short and other names for the games. */
    static String canonical(String name) {
        return switch (name) {
            case "slots" -> "slot";
            case "bj" -> "blackjack";
            case "rl" -> "roulette";
            case "bac" -> "baccarat";
            case "dice" -> "sicbo";
            case "wheel" -> "bigsix";
            case "poker" -> "holdem";
            case "horses" -> "race";
            default -> name;
        };
    }

    private boolean admin(CommandSender sender) {
        if (sender.hasPermission("luckycasino.admin")) return true;
        plugin.lang().send(sender, "no-permission");
        return false;
    }

    private void odds(CommandSender sender) {
        Lang lang = plugin.lang();
        SlotRules rules = plugin.settings().slot().rules();
        SlotRules.Odds odds = rules.odds();
        lang.send(sender, "odds.header", Lang.tag("return", Settings.percent(odds.returnRate())),
                Lang.tag("hits", Settings.percent(odds.hitRate())));
        for (int i = 0; i < rules.pays().size(); i++) {
            SlotRules.Pay pay = rules.pays().get(i);
            double chance = odds.chance(i);
            String oneIn = chance == 0 ? "-" : String.format(Locale.ROOT, "%,.0f", 1 / chance);
            lang.send(sender, "odds.line", Lang.tag("line", String.join(" ", pay.pattern())),
                    Lang.tag("multiplier", pay.multiplier()), Lang.tag("chance", oneIn));
        }
        Settings.Progressive progressive = plugin.settings().slot().progressive();
        if (progressive.enabled()) {
            lang.send(sender, "odds.jackpot", Lang.tag("share", Settings.percent(progressive.rate())),
                    Lang.tag("amount", plugin.money().format(plugin.jackpot().pool())));
        }
        stats(sender, "slot");
        BlackjackRules r = plugin.settings().blackjack().rules();
        double edge = plugin.blackjack().edge();
        lang.send(sender, "odds.blackjack", Lang.tag("decks", r.decks()),
                Lang.tag("dealer", lang.get(sender, r.dealerHitsSoft17() ? "odds.h17" : "odds.s17")),
                Lang.tag("pays", r.blackjackNumerator() + ":" + r.blackjackDenominator()),
                Lang.tag("edge", Double.isNaN(edge) ? "…" : Settings.percent(edge)));
        stats(sender, "blackjack");
        lang.send(sender, "odds.roulette", Lang.tag("edge", Settings.percent(1 / 37.0)));
        stats(sender, "roulette");
        lang.send(sender, "odds.baccarat");
        stats(sender, "baccarat");
        lang.send(sender, "odds.sicbo");
        stats(sender, "sicbo");
        lang.send(sender, "odds.bigsix");
        stats(sender, "bigsix");
        lang.send(sender, "odds.holdem");
        stats(sender, "holdem");
        lang.send(sender, "odds.craps");
        stats(sender, "craps");
        lang.send(sender, "odds.race", Lang.tag("edge", Settings.percent(sh.aki.luckycasino.core.race.HorseRace.edge())));
        stats(sender, "race");
        lang.send(sender, "odds.keno");
        stats(sender, "keno");
    }

    /** The leaderboard in chat: "week" (this week's net winners), "all" (all time) or "best" (biggest single wins). */
    static void top(LuckyCasinoPlugin plugin, CommandSender sender, String which) {
        Lang lang = plugin.lang();
        boolean best = which.equals("best");
        boolean week = which.equals("week");
        if (!best && !week && !which.equals("all")) {
            lang.send(sender, "top.usage");
            return;
        }
        List<Ranking.Entry> top = Ranking.top(plugin.stats().players(week), best ? Ranking.By.BEST : Ranking.By.NET, 10);
        lang.send(sender, "top.header." + which);
        if (top.isEmpty()) lang.send(sender, "top.empty");
        int i = 1;
        for (Ranking.Entry e : top) {
            long v = best ? e.best() : e.net();
            lang.send(sender, "top.line", Lang.tag("rank", i++), Lang.tag("player", e.name()),
                    Lang.tag("sign", v >= 0 ? "+" : "-"), Lang.tag("amount", plugin.money().format(Math.abs(v))),
                    Lang.tag("plays", e.plays()));
        }
    }

    private void me(Player p) {
        Lang lang = plugin.lang();
        for (boolean week : new boolean[] {true, false}) {
            Ranking.Entry e = plugin.stats().player(p.getUniqueId(), week);
            long net = e.net();
            lang.send(p, week ? "me.week" : "me.all", Lang.tag("plays", e.plays()), Lang.tag("bet", plugin.money().format(e.bet())),
                    Lang.tag("sign", net >= 0 ? "+" : "-"), Lang.tag("amount", plugin.money().format(Math.abs(net))),
                    Lang.tag("best", plugin.money().format(Math.max(0, e.best()))));
        }
    }

    private void stats(CommandSender sender, String game) {
        long bet = plugin.stats().bet(game), paid = plugin.stats().paid(game);
        if (bet > 0 && plugin.money() != null) {
            plugin.lang().send(sender, "odds.stats", Lang.tag("bet", plugin.money().format(bet)),
                    Lang.tag("amount", plugin.money().format(paid)), Lang.tag("return", Settings.percent((double) paid / bet)));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = sender.hasPermission("luckycasino.admin")
                    ? List.of("slot", "blackjack", "roulette", "baccarat", "sicbo", "bigsix", "holdem", "craps", "race", "keno", "odds", "top", "me", "limit", "pause", "place", "remove", "build", "reload")
                    : List.of("slot", "blackjack", "roulette", "baccarat", "sicbo", "bigsix", "holdem", "craps", "race", "keno", "odds", "top", "me", "limit", "pause");
            return subs.stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("place")) return Tables.GAMES;
        if (args.length == 2 && args[0].equalsIgnoreCase("build") && sender.hasPermission("luckycasino.admin")) return List.of("confirm", "undo");
        if (args.length == 2 && args[0].equalsIgnoreCase("top")) return List.of("week", "all", "best");
        if (args.length == 2 && args[0].equalsIgnoreCase("limit")) return List.of("1000", "10000", "off");
        if (args.length == 2 && args[0].equalsIgnoreCase("pause")) return List.of("1", "24", "168");
        return List.of();
    }
}
