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

/** {@code /casino}: the main menu, each game, the bet, records, limits and the admin commands, with tab completion. */
final class CasinoCommand implements TabExecutor {
    private final LuckyCasinoPlugin plugin;

    CasinoCommand(LuckyCasinoPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            return execute(sender, args);
        } catch (java.io.UncheckedIOException e) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Cannot update stored data", e);
            plugin.lang().send(sender, "storage.failed");
            return true;
        }
    }

    private boolean execute(CommandSender sender, String[] args) {
        Lang lang = plugin.lang();
        String sub = args.length == 0 ? "menu" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "menu", "help" -> {
                if (!(sender instanceof Player p) || sub.equals("help")) {
                    lang.send(sender, "usage");
                } else if (!p.hasPermission("luckycasino.menu") || !p.hasPermission("luckycasino.play")) {
                    lang.send(p, "usage");
                } else {
                    new CasinoMenu(plugin, p).open();
                }
            }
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
            case "bet", "chip", "chips" -> bet(sender, args);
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
                boolean own = args.length >= 2 && sender instanceof Player self && args[1].equalsIgnoreCase(self.getName());
                // "all" and "week", as for /casino top, show your own.
                boolean word = args.length >= 2 && (args[1].equalsIgnoreCase("all") || args[1].equalsIgnoreCase("week"));
                if (args.length >= 2 && !own && !word) {
                    if (!sender.hasPermission("luckycasino.stats.others")) {
                        lang.send(sender, "no-permission");
                        return true;
                    }
                    java.util.UUID id = plugin.stats().find(args[1]);
                    if (id == null) lang.send(sender, "stats.unknown", Lang.tag("player", args[1]));
                    else stats(sender, id);
                } else if (!(sender instanceof Player p)) {
                    lang.send(sender, "players-only");
                } else {
                    stats(p, p.getUniqueId());
                }
            }
            case "vip" -> {
                if (!(sender instanceof Player p)) lang.send(sender, "players-only");
                else if (plugin.money() == null) lang.send(p, "no-economy");
                else if (args.length >= 2 && args[1].equalsIgnoreCase("claim")) plugin.vip().claim(p);
                else plugin.vip().show(p);
            }
            case "log" -> {
                if (!admin(sender)) return true;
                if (args.length < 2) {
                    lang.send(sender, "log.usage");
                    return true;
                }
                int count = 15;
                if (args.length >= 3) {
                    try {
                        count = Math.max(1, Math.min(100, Integer.parseInt(args[2])));
                    } catch (NumberFormatException e) {
                        lang.send(sender, "log.usage");
                        return true;
                    }
                }
                log(sender, args[1], count);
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
                    plugin.audit().write(p, "place", game, 0, 0);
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
                if (t == null || !plugin.tables().remove(t)) {
                    lang.send(p, "no-table");
                } else {
                    lang.send(p, "removed");
                    plugin.audit().write(p, "remove", t.game(), 0, 0);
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
            lang.send(sender, "odds.line", Lang.tag("line", plugin.slots().line(sender, pay.pattern())),
                    Lang.tag("multiplier", pay.multiplier()), Lang.tag("chance", oneIn));
        }
        Settings.Progressive progressive = plugin.settings().slot().progressive();
        if (progressive.enabled()) {
            lang.send(sender, "odds.jackpot", Lang.tag("share", Settings.percent(progressive.rate())),
                    Lang.tag("amount", plugin.amount(plugin.jackpot().pool())));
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
                    Lang.tag("sign", v >= 0 ? "+" : "-"), Lang.tag("amount", plugin.amount(Math.abs(v))),
                    Lang.tag("plays", e.plays()));
        }
    }

    /** A player's record: this week and all time, VIP rank, and each game. */
    private void stats(CommandSender to, java.util.UUID id) {
        Lang lang = plugin.lang();
        Money money = plugin.money();
        if (money == null) {
            lang.send(to, "no-economy");
            return;
        }
        Ranking.Entry all = plugin.stats().player(id, false);
        String name = org.bukkit.Bukkit.getOfflinePlayer(id).getName();
        lang.send(to, "stats.header", Lang.tag("player", name != null ? name : all.name()));
        for (boolean week : new boolean[] {true, false}) {
            Ranking.Entry e = week ? plugin.stats().player(id, true) : all;
            long net = e.net();
            lang.send(to, week ? "me.week" : "me.all", Lang.tag("plays", e.plays()), Lang.tag("bet", money.format(e.bet())),
                    Lang.tag("sign", net >= 0 ? "+" : "-"), Lang.tag("amount", money.format(Math.abs(net))),
                    Lang.tag("best", money.format(Math.max(0, e.best()))));
        }
        Settings.VipRank rank = plugin.vip().rank(id);
        if (plugin.vip().enabled()) {
            Settings.VipRank next = plugin.vip().next(id);
            lang.send(to, rank == null ? "stats.vip-none" : "stats.vip", Lang.tag("rank", rank == null ? net.kyori.adventure.text.Component.empty() : MiniText.of(rank.name())),
                    Lang.tag("next", next == null ? lang.get(to, "stats.vip-top") : lang.get(to, "stats.vip-next",
                            Lang.tag("rank", MiniText.of(next.name())), Lang.tag("amount", money.format(Math.max(0, next.bet() - all.bet()))))));
            long waiting = plugin.vip().rebate(id);
            if (waiting > 0 && to instanceof Player p && p.getUniqueId().equals(id)) {
                lang.send(to, "vip.waiting", Lang.tag("amount", money.format(waiting)));
            }
        }
        List<Stats.Game> games = plugin.stats().games(id);
        if (games.isEmpty()) return;
        long plays = 0, wins = 0;
        for (Stats.Game g : games) {
            plays += g.plays();
            wins += g.wins();
        }
        lang.send(to, "stats.games", Lang.tag("rate", Settings.percent(plays == 0 ? 0 : (double) wins / plays)));
        for (Stats.Game g : games) {
            long net = g.net();
            String signed = (net >= 0 ? "<green>+" : "<red>-") + MiniText.escape(money.format(Math.abs(net)));
            lang.send(to, "stats.game", Lang.tag("game", lang.get(to, "game.name." + g.id())), Lang.tag("plays", g.plays()),
                    Lang.tag("rate", Settings.percent(g.plays() == 0 ? 0 : (double) g.wins() / g.plays())),
                    Lang.tag("net", MiniText.of(signed)), Lang.tag("best", money.format(Math.max(0, g.best()))));
        }
    }

    /** /casino log: a player's last rounds from the play log. */
    private void log(CommandSender to, String player, int count) {
        Lang lang = plugin.lang();
        plugin.audit().recent(player, count, 14).whenComplete((lines, err) -> {
            if (plugin.isEnabled()) org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> showLog(to, player, lines, err));
        });
    }

    private void showLog(CommandSender to, String player, List<AuditLog.Line> lines, Throwable err) {
        Lang lang = plugin.lang();
        {
            if (err != null || lines == null) {
                lang.send(to, "log.failed");
                return;
            }
            if (lines.isEmpty()) {
                lang.send(to, "log.empty", Lang.tag("player", player));
                return;
            }
            lang.send(to, "log.header", Lang.tag("player", player), Lang.tag("count", lines.size()));
            Money money = plugin.money();
            for (AuditLog.Line l : lines) {
                long net = l.paid() - l.bet();
                String what = l.event().equals("round") ? lang.raw(to, "game.name." + l.game()) : l.event() + " " + l.game();
                lang.send(to, "log.line", Lang.tag("time", l.time().substring(5)), Lang.tag("game", what),
                        Lang.tag("bet", money == null ? Long.toString(l.bet()) : money.format(l.bet())),
                        Lang.tag("net", MiniText.of((net >= 0 ? "<green>+" : "<red>-") + MiniText.escape(money == null ? Long.toString(Math.abs(net)) : money.format(Math.abs(net))))));
            }
        }
    }

    private void stats(CommandSender sender, String game) {
        long bet = plugin.stats().bet(game), paid = plugin.stats().paid(game);
        if (bet > 0 && plugin.money() != null) {
            plugin.lang().send(sender, "odds.stats", Lang.tag("bet", plugin.money().format(bet)),
                    Lang.tag("amount", plugin.money().format(paid)), Lang.tag("return", Settings.percent((double) paid / bet)));
        }
    }

    /** /casino bet: the chip menu; /casino bet 5000: that chip, for every game. */
    private void bet(CommandSender sender, String[] args) {
        Lang lang = plugin.lang();
        if (!(sender instanceof Player p)) {
            lang.send(sender, "players-only");
            return;
        }
        if (plugin.money() == null) {
            lang.send(p, "no-economy");
            return;
        }
        if (args.length < 2) {
            new ChipMenu(plugin, p).open();
            return;
        }
        long amount;
        try {
            amount = Long.parseLong(args[1].replace(",", "").replace("_", ""));
        } catch (NumberFormatException e) {
            amount = -1;
        }
        if (!plugin.chips().valid(amount)) {
            lang.send(p, "chips.unknown", Lang.tag("amount", plugin.money().format(plugin.chips().step())));
            return;
        }
        plugin.chips().set(p, amount);
        lang.send(p, "chips.set", Lang.tag("amount", plugin.money().format(amount)));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = sender.hasPermission("luckycasino.admin")
                    ? List.of("menu", "help", "slot", "blackjack", "roulette", "baccarat", "sicbo", "bigsix", "holdem", "craps", "race", "keno", "bet", "odds", "top", "stats", "vip", "limit", "pause", "log", "place", "remove", "reload")
                    : List.of("menu", "help", "slot", "blackjack", "roulette", "baccarat", "sicbo", "bigsix", "holdem", "craps", "race", "keno", "bet", "odds", "top", "stats", "vip", "limit", "pause");
            return subs.stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("place")) return Tables.GAMES;
        if (args.length == 2 && args[0].equalsIgnoreCase("top")) return List.of("week", "all", "best");
        if (args.length == 2 && args[0].equalsIgnoreCase("limit")) return List.of("1000", "10000", "off");
        if (args.length == 2 && args[0].equalsIgnoreCase("pause")) return List.of("1", "24", "168");
        if (args.length == 2 && args[0].equalsIgnoreCase("vip")) return List.of("claim");
        if (args.length == 2 && args[0].equalsIgnoreCase("bet")) {
            return plugin.chips().values().stream().map(String::valueOf).filter(v -> v.startsWith(args[1])).toList();
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("log") || (args[0].equalsIgnoreCase("stats") && sender.hasPermission("luckycasino.stats.others")))) {
            return org.bukkit.Bukkit.getOnlinePlayers().stream().map(Player::getName)
                    .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        }
        return List.of();
    }
}
