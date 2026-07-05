package world.bentobox.gusher.geyser;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.eclipse.jdt.annotation.NonNull;

/**
 * Per-phase hazard configuration (spec §3.3): gas cloud, plume mob, spike
 * growth. Chances are rolled once per eruption.
 *
 * @param gasChance chance [0..1] of a lingering gas cloud
 * @param gasEffects potion effects the gas applies
 * @param gasDuration gas cloud duration in ticks
 * @param plumeMobChance chance [0..1] of a mob riding the plume
 * @param plumeMobs candidate mobs, picked uniformly
 * @param spikesChance chance [0..1] of sulfur spike growth
 * @param spikesMax maximum spikes placed when the roll hits
 *
 * @author tastybento
 */
public record Hazards(double gasChance, @NonNull List<PotionEffect> gasEffects, int gasDuration,
        double plumeMobChance, @NonNull List<EntityType> plumeMobs,
        double spikesChance, int spikesMax) {

    /** No hazards at all. */
    public static final Hazards NONE = new Hazards(0, List.of(), 0, 0, List.of(), 0, 0);

    /**
     * Parse the {@code hazards:} section of a phase file. Missing sub-sections
     * mean that hazard is disabled.
     *
     * @param section the hazards section, may be null
     * @return parsed hazards
     */
    @NonNull
    public static Hazards parse(ConfigurationSection section) {
        if (section == null) {
            return NONE;
        }
        double gasChance = section.getDouble("gas.chance", 0);
        int gasDuration = section.getInt("gas.duration-ticks", 100);
        List<PotionEffect> gasEffects = new ArrayList<>();
        for (String spec : section.getStringList("gas.effects")) {
            PotionEffect effect = parseEffect(spec);
            if (effect != null) {
                gasEffects.add(effect);
            }
        }
        double plumeMobChance = section.getDouble("plume-mob.chance", 0);
        List<EntityType> plumeMobs = new ArrayList<>();
        for (String name : section.getStringList("plume-mob.mobs")) {
            try {
                plumeMobs.add(EntityType.valueOf(name.toUpperCase()));
            } catch (IllegalArgumentException e) {
                // Skip unknown mob names; the phase loader logs file-level issues
            }
        }
        double spikesChance = section.getDouble("spikes.chance", 0);
        int spikesMax = section.getInt("spikes.max", 1);
        return new Hazards(gasChance, gasEffects, gasDuration, plumeMobChance, plumeMobs, spikesChance, spikesMax);
    }

    /**
     * Parse an effect spec like {@code NAUSEA:200:0} (name:duration-ticks:amplifier).
     *
     * @param spec the spec string
     * @return the effect or null if unknown
     */
    static PotionEffect parseEffect(String spec) {
        String[] parts = spec.split(":");
        PotionEffectType type = Registry.EFFECT.get(NamespacedKey.minecraft(parts[0].toLowerCase()));
        if (type == null) {
            return null;
        }
        int duration = parts.length > 1 ? Integer.parseInt(parts[1]) : 200;
        int amplifier = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
        return new PotionEffect(type, duration, amplifier);
    }
}
