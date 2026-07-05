package world.bentobox.gusher.geyser;

import java.util.Locale;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.util.BoundingBox;
import org.eclipse.jdt.annotation.Nullable;

import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.gusher.Gusher;
import world.bentobox.gusher.dataobjects.GusherIslandData;

/**
 * Sacrifices (spec §5): items thrown into the geyser pool are consumed with a
 * sizzle and credit bias points by material category. Bias applies to the
 * next eruption only, then clears. Checked once per second per active island
 * from the geyser tick.
 *
 * @author tastybento
 */
public class SacrificeTracker {

    /**
     * Minimum age in ticks before an item in the pool is consumed. Stops the
     * eruption's own freshly-launched loot from being eaten while it passes
     * through the column, but still lets players sacrifice caught loot.
     */
    private static final int MIN_AGE_TICKS = 60;

    private final Gusher addon;

    public SacrificeTracker(Gusher addon) {
        this.addon = addon;
    }

    /**
     * Consume sacrificial items in the island's pool.
     *
     * @param island the island
     * @param geyserBase the geyser's potent sulfur block location
     */
    public void check(Island island, Location geyserBase) {
        World world = geyserBase.getWorld();
        // The pool: the two water blocks above the vent block
        BoundingBox pool = new BoundingBox(
                geyserBase.getBlockX() - 0.25, geyserBase.getBlockY() + 1, geyserBase.getBlockZ() - 0.25,
                geyserBase.getBlockX() + 1.25, geyserBase.getBlockY() + 3, geyserBase.getBlockZ() + 1.25);
        boolean changed = false;
        GusherIslandData data = addon.getIslandData(island);
        for (Entity entity : world.getNearbyEntities(pool)) {
            if (!(entity instanceof Item item) || item.getTicksLived() < MIN_AGE_TICKS) {
                continue;
            }
            // Protection: visitors may not sacrifice (spec §4.1). Attributed
            // via the item's thrower; unattributed items (hopper etc.) pass.
            UUID thrower = item.getThrower();
            if (thrower != null && !island.isAllowed(User.getInstance(thrower), addon.SACRIFICE)) {
                continue; // Leave the item; the pool rejects it
            }
            String channel = categorize(item.getItemStack().getType());
            int points = item.getItemStack().getAmount();
            if (channel != null) {
                data.getPendingBias().merge(channel, points, Integer::sum);
                changed = true;
            }
            // Consumed either way - the geyser is not a storage unit
            item.remove();
            world.playSound(entity.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.8f, 1.2f);
            world.spawnParticle(Particle.LARGE_SMOKE, entity.getLocation(), 8, 0.2, 0.2, 0.2, 0.02);
            String ch = channel;
            addon.getDebug().log(() -> "Sacrifice on island " + island.getUniqueId() + ": "
                    + item.getItemStack().getType() + " x" + points + " -> "
                    + (ch == null ? "no channel" : ch + " +" + points));
        }
        if (changed) {
            addon.getIslandDataManager().save(island);
        }
    }

    /**
     * Map a sacrificed material to a loot channel (spec §5: "config map, e.g.
     * any ore → mineral"). Built-in heuristic; nulls mean the item burns with
     * no bias.
     *
     * @param material the sacrificed material
     * @return channel name or null
     */
    @Nullable
    public static String categorize(Material material) {
        String name = material.name().toUpperCase(Locale.ROOT);
        // Gems first - more specific than ORES
        if (name.contains("DIAMOND") || name.contains("EMERALD") || name.contains("AMETHYST")
                || name.contains("LAPIS") || name.contains("ENDER_PEARL")) {
            return "gems";
        }
        if (name.contains("NETHER") || name.contains("SOUL_") || name.contains("MAGMA") || name.contains("BLAZE")
                || name.contains("QUARTZ") || name.contains("GHAST") || name.contains("BASALT")
                || name.contains("CRIMSON") || name.contains("WARPED")) {
            return "nether";
        }
        if (name.endsWith("_ORE") || name.startsWith("RAW_") || name.endsWith("_INGOT") || name.endsWith("_NUGGET")
                || name.equals("COAL") || name.equals("REDSTONE") || name.contains("STONE")
                || name.contains("DEEPSLATE") || name.contains("GRANITE") || name.contains("DIORITE")
                || name.contains("ANDESITE")) {
            return "mineral";
        }
        if (Tag.LOGS.isTagged(material) || Tag.PLANKS.isTagged(material) || Tag.SAPLINGS.isTagged(material)
                || Tag.LEAVES.isTagged(material) || name.contains("BAMBOO")) {
            return "forestry";
        }
        if (Tag.WOOL.isTagged(material) || name.contains("LEATHER") || name.equals("STRING")
                || name.contains("FEATHER") || name.contains("EGG") || material.isEdible()) {
            return "husbandry";
        }
        return null;
    }
}
