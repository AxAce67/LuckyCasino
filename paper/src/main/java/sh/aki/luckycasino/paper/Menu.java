package sh.aki.luckycasino.paper;

import org.bukkit.inventory.InventoryHolder;

/** A game in a chest menu. */
interface Menu extends InventoryHolder {
    void click(int slot);

    /** Closed, player gone or plugin stopping: finish the game now and pay. */
    void close();
}
