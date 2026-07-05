package world.bentobox.gusher.geyser;

import java.util.Random;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.util.Vector;

import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.gusher.Gusher;

/**
 * Rolls and executes the per-eruption hazards (spec §3.3): nausea gas cloud,
 * plume-riding mob, sulfur spike growth. A high-resistance (warding) cube
 * halves all hazard chances via {@link #getHazardMultiplier(Island)}.
 *
 * @author tastybento
 */
public class HazardRoller {

    /** How far from the vent spikes may grow. */
    private static final int SPIKE_RANGE = 5;

    /** Attempts per spike to find a valid growth spot. */
    private static final int SPIKE_TRIES = 8;

    private final Gusher addon;
    private final Random random;

    public HazardRoller(Gusher addon) {
        this(addon, new Random());
    }

    HazardRoller(Gusher addon, Random random) {
        this.addon = addon;
        this.random = random;
    }

    /**
     * Roll all hazards for one eruption.
     *
     * @param island the island
     * @param hazards the phase's hazard config
     * @param geyserBase the geyser's potent sulfur block location
     */
    public void roll(Island island, Hazards hazards, Location geyserBase) {
        double multiplier = getHazardMultiplier(island);
        if (random.nextDouble() < hazards.gasChance() * multiplier) {
            gas(hazards, geyserBase);
        }
        if (!hazards.plumeMobs().isEmpty() && random.nextDouble() < hazards.plumeMobChance() * multiplier) {
            plumeMob(hazards, geyserBase);
        }
        if (random.nextDouble() < hazards.spikesChance() * multiplier) {
            spikes(hazards, geyserBase);
        }
    }

    /**
     * Hazard chance multiplier for the island: 0.5 while a high-resistance
     * (warding) cube is active (spec §4.3).
     *
     * @param island the island
     * @return multiplier applied to all hazard chances
     */
    double getHazardMultiplier(Island island) {
        if (addon.getCubeManager().getArchetype(island) == world.bentobox.gusher.cube.CubeArchetype.HIGH_RESISTANCE) {
            addon.getDebug().log(() -> "Warding active on island " + island.getUniqueId() + " - hazards halved");
            return 0.5;
        }
        return 1.0;
    }

    /**
     * Lingering gas cloud over the pool - thematically the potent sulfur's
     * noxious gas.
     */
    private void gas(Hazards hazards, Location geyserBase) {
        World world = geyserBase.getWorld();
        Location top = geyserBase.clone().add(0.5, 3.0, 0.5);
        AreaEffectCloud cloud = (AreaEffectCloud) world.spawnEntity(top, EntityType.AREA_EFFECT_CLOUD);
        cloud.setRadius(2.5f);
        cloud.setRadiusPerTick(0);
        cloud.setDuration(hazards.gasDuration());
        cloud.setParticle(Particle.WHITE_SMOKE);
        for (PotionEffect effect : hazards.gasEffects()) {
            cloud.addCustomEffect(effect, true);
        }
        world.playSound(top, Sound.BLOCK_POTENT_SULFUR_NOXIOUS_GAS, 1.5f, 1.0f);
        addon.getDebug().log(() -> "Hazard: gas cloud at " + top.toVector() + " for " + hazards.gasDuration()
                + " ticks");
    }

    /**
     * A mob launched riding the plume.
     */
    private void plumeMob(Hazards hazards, Location geyserBase) {
        World world = geyserBase.getWorld();
        Location top = geyserBase.clone().add(0.5, 3.0, 0.5);
        EntityType type = hazards.plumeMobs().get(random.nextInt(hazards.plumeMobs().size()));
        Entity mob = world.spawnEntity(top, type);
        mob.setVelocity(new Vector(0, addon.getSettings().getLaunchVelocity() * 0.8, 0));
        addon.getDebug().log(() -> "Hazard: plume mob " + type + " at " + top.toVector());
    }

    /**
     * Grow 1..max sulfur spikes at random platform spots near the vent.
     * Players mine them for sulfur but they deal contact damage (vanilla).
     */
    private void spikes(Hazards hazards, Location geyserBase) {
        World world = geyserBase.getWorld();
        int count = 1 + random.nextInt(Math.max(1, hazards.spikesMax()));
        int placed = 0;
        for (int i = 0; i < count; i++) {
            for (int attempt = 0; attempt < SPIKE_TRIES; attempt++) {
                int x = geyserBase.getBlockX() + random.nextInt(SPIKE_RANGE * 2 + 1) - SPIKE_RANGE;
                int z = geyserBase.getBlockZ() + random.nextInt(SPIKE_RANGE * 2 + 1) - SPIKE_RANGE;
                // Search down a small column at platform height for air-over-solid
                for (int y = geyserBase.getBlockY() + 2; y >= geyserBase.getBlockY() - 2; y--) {
                    Block block = world.getBlockAt(x, y, z);
                    Block below = world.getBlockAt(x, y - 1, z);
                    if (block.getType() == Material.AIR && below.getType().isSolid()
                            && below.getType() != Material.SULFUR_SPIKE) {
                        block.setType(Material.SULFUR_SPIKE);
                        world.playSound(block.getLocation(), Sound.BLOCK_SULFUR_SPIKE_PLACE, 1.0f, 1.0f);
                        placed++;
                        attempt = SPIKE_TRIES; // Next spike
                        break;
                    }
                }
            }
        }
        int total = placed;
        addon.getDebug().log(() -> "Hazard: grew " + total + "/" + count + " sulfur spikes near "
                + geyserBase.toVector());
    }
}
