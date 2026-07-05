package world.bentobox.gusher.util;

import org.bukkit.NamespacedKey;

/**
 * PersistentDataContainer keys used by Gusher.
 *
 * @author tastybento
 */
public final class GusherPdc {

    private static final String NAMESPACE = "gusher";

    /** Marks an Item entity as geyser loot. Value: byte 1. */
    public static final NamespacedKey LOOT = new NamespacedKey(NAMESPACE, "loot");

    /** Island id (String) that launched a loot item. */
    public static final NamespacedKey LOOT_ISLAND = new NamespacedKey(NAMESPACE, "loot_island");

    /** Island id (String) that owns a sulfur cube entity. */
    public static final NamespacedKey ISLAND_CUBE = new NamespacedKey(NAMESPACE, "island_cube");

    private GusherPdc() {
        // Static keys only
    }
}
