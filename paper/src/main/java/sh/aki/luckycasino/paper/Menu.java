package sh.aki.luckycasino.paper;

import org.bukkit.inventory.InventoryHolder;

/** A game in a chest menu. */
interface Menu extends InventoryHolder {
    void click(int slot);

    /** Right-clicks and the like; most menus treat every click the same. */
    default void click(int slot, org.bukkit.event.inventory.ClickType type) {
        click(slot);
    }

    /** Closed, player gone or plugin stopping: finish the game now and pay. */
    void close();
}
