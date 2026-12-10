package sh.aki.luckycasino.paper;

import java.util.List;
import java.util.Locale;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import sh.aki.luckycasino.core.SlotRules;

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
            case "odds" -> odds(sender);
            case "place" -> {
                if (!admin(sender)) return true;
                if (!(sender instanceof Player p)) {
                    lang.send(sender, "players-only");
                    return true;
                }
                Block target = p.getTargetBlockExact(6);
                if (target == null || !target.getRelative(0, 1, 0).isPassable()) {
                    lang.send(p, "no-place");
                    return true;
                }
                // Face the player, snapped to the nearest side.
                int facing = Math.floorMod(Math.round((p.getLocation().getYaw() + 180) / 90f) * 90, 360);
                plugin.tables().place(p.getWorld(), target.getX(), target.getY() + 1, target.getZ(), facing);
                lang.send(p, "placed");
            }
            case "remove" -> {
                if (!admin(sender)) return true;
                if (!(sender instanceof Player p)) {
                    lang.send(sender, "players-only");
                    return true;
                }
                Entity e = p.getTargetEntity(5);
                SlotTable t = e == null ? null : plugin.tables().byPart(e);
                if (t == null || !plugin.tables().remove(t)) lang.send(p, "no-table");
                else lang.send(p, "removed");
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
        long bet = plugin.stats().bet("slot"), paid = plugin.stats().paid("slot");
        if (bet > 0 && plugin.money() != null) {
            lang.send(sender, "odds.stats", Lang.tag("bet", plugin.money().format(bet)),
                    Lang.tag("amount", plugin.money().format(paid)), Lang.tag("return", Settings.percent((double) paid / bet)));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = sender.hasPermission("luckycasino.admin")
                    ? List.of("slot", "odds", "place", "remove", "reload") : List.of("slot", "odds");
            return subs.stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("place")) return List.of("slot");
        return List.of();
    }
}
