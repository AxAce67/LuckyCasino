package sh.aki.luckycasino.paper;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

/** Money through Vault. Only loaded once a Vault plugin is known to be present. */
final class Money {
    private final Economy economy;

    private Money(Economy economy) {
        this.economy = economy;
    }

    static Money find() {
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        return rsp == null ? null : new Money(rsp.getProvider());
    }

    String name() {
        return economy.getName();
    }

    boolean has(OfflinePlayer player, long amount) {
        return economy.has(player, amount);
    }

    double balance(OfflinePlayer player) {
        return economy.getBalance(player);
    }

    boolean take(OfflinePlayer player, long amount) {
        if (!economy.has(player, amount)) return false;
        EconomyResponse r = economy.withdrawPlayer(player, amount);
        return r != null && r.transactionSuccess();
    }

    boolean give(OfflinePlayer player, long amount) {
        EconomyResponse r = economy.depositPlayer(player, amount);
        return r != null && r.transactionSuccess();
    }

    String format(double amount) {
        return economy.format(amount);
    }
}
