package sh.aki.luckycasino.paper;

import java.util.logging.Level;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

/** Money through Vault. Only loaded once a Vault plugin is known to be present. */
final class Money {
    private final Economy economy;
    private final Plugin owner;

    private Money(Economy economy, Plugin owner) {
        this.economy = economy;
        this.owner = owner;
    }

    static Money find() {
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        return rsp == null ? null : new Money(rsp.getProvider(), rsp.getPlugin());
    }

    /** The plugin the money is kept by. */
    Plugin owner() {
        return owner;
    }

    boolean same(Money other) {
        return economy == other.economy;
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
        return deposit(player, amount) == Rebate.Result.SUCCESS;
    }

    Rebate.Result deposit(OfflinePlayer player, long amount) {
        try {
            EconomyResponse r = economy.depositPlayer(player, amount);
            if (r == null) return Rebate.Result.PENDING;
            return r.transactionSuccess() ? Rebate.Result.SUCCESS : Rebate.Result.DECLINED;
        } catch (RuntimeException e) {
            // Not paid, as far as is known: logged as owed by the caller, and the others at the table still get theirs.
            Bukkit.getLogger().log(Level.SEVERE, "The economy plugin failed on a payment", e);
            return Rebate.Result.PENDING;
        }
    }

    String format(double amount) {
        return economy.format(amount);
    }
}
