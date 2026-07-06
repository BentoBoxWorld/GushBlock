package world.bentobox.gusher.geyser;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.bukkit.configuration.file.YamlConfiguration;
import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;

/**
 * One Gusher phase (spec §5): a name, an eruption-count threshold, a loot
 * count range, hazards and a weighted loot table with optional channels.
 *
 * @author tastybento
 */
public class Phase {

    private final String name;
    private final long threshold;
    private final int lootCountMin;
    private final int lootCountMax;
    private final Hazards hazards;
    private final List<LootEntry> loot;

    public Phase(String name, long threshold, int lootCountMin, int lootCountMax, Hazards hazards,
            List<LootEntry> loot) {
        this.name = name;
        this.threshold = threshold;
        this.lootCountMin = lootCountMin;
        this.lootCountMax = lootCountMax;
        this.hazards = hazards;
        this.loot = loot;
    }

    /**
     * Load a phase from a YAML file.
     *
     * @param config loaded YAML
     * @return the phase, or null if the file is not a valid phase
     */
    @Nullable
    public static Phase parse(YamlConfiguration config) {
        String name = config.getString("name");
        if (name == null || !config.contains("threshold")) {
            return null;
        }
        long threshold = config.getLong("threshold");
        int min = config.getInt("loot-count.min", 4);
        int max = Math.max(min, config.getInt("loot-count.max", 8));
        Hazards hazards = Hazards.parse(config.getConfigurationSection("hazards"));
        List<LootEntry> loot = new ArrayList<>();
        for (Map<?, ?> map : config.getMapList("loot")) {
            LootEntry entry = LootEntry.parse(map);
            if (entry != null) {
                loot.add(entry);
            }
        }
        return new Phase(name, threshold, min, max, hazards, loot);
    }

    /**
     * @return phase display name
     */
    @NonNull
    public String getName() {
        return name;
    }

    /**
     * @return eruption count at which this phase begins
     */
    public long getThreshold() {
        return threshold;
    }

    /**
     * Roll how many loot items this eruption launches.
     *
     * @param random random source
     * @return count in [loot-count.min, loot-count.max]
     */
    public int rollLootCount(Random random) {
        return lootCountMin >= lootCountMax ? lootCountMin
                : lootCountMin + random.nextInt(lootCountMax - lootCountMin + 1);
    }

    /**
     * @return the hazards configuration
     */
    @NonNull
    public Hazards getHazards() {
        return hazards;
    }

    /**
     * @return the raw loot table (unmodifiable view not enforced; do not mutate)
     */
    @NonNull
    public List<LootEntry> getLoot() {
        return loot;
    }

    /**
     * Weighted roll honoring the cube's active channel and the island's
     * pending sacrifice bias (spec §4.3, §5):
     * <pre>
     * effective = weight × channelMultiplier(if entry.channel == activeChannel)
     *                    × (1 + 0.5 × biasPoints(entry.channel))
     * </pre>
     *
     * @param random random source
     * @param activeChannel the cube's channel, or null for none
     * @param channelMultiplier config {@code cube.channel-weight-multiplier}
     * @param bias channel name to sacrifice bias points
     * @return the rolled entry, or null if the table is empty
     */
    @Nullable
    public LootEntry roll(Random random, @Nullable String activeChannel, double channelMultiplier,
            @NonNull Map<String, Integer> bias) {
        return roll(random, activeChannel, channelMultiplier, bias, Set.of());
    }

    /**
     * As {@link #roll(Random, String, double, Map)} but excludes entries whose
     * channel is locked (keystone progression): {@code nether} until the
     * obsidian keystone is fed, {@code end} until purpur. Locked entries
     * contribute zero weight, so the geyser cannot pay out Nether/End loot
     * before the island has earned it.
     *
     * @param lockedChannels channel names that cannot roll
     * @see world.bentobox.gusher.dataobjects.GusherIslandData#getLockedChannels()
     */
    @Nullable
    public LootEntry roll(Random random, @Nullable String activeChannel, double channelMultiplier,
            @NonNull Map<String, Integer> bias, @NonNull Set<String> lockedChannels) {
        double total = 0;
        double[] weights = new double[loot.size()];
        for (int i = 0; i < loot.size(); i++) {
            weights[i] = effectiveWeight(loot.get(i), activeChannel, channelMultiplier, bias, lockedChannels);
            total += weights[i];
        }
        if (total <= 0) {
            return null;
        }
        double roll = random.nextDouble() * total;
        for (int i = 0; i < loot.size(); i++) {
            roll -= weights[i];
            if (roll < 0) {
                return loot.get(i);
            }
        }
        return loot.get(loot.size() - 1);
    }

    /**
     * Effective weight of one entry given channel, bias and locked channels.
     * A locked channel yields zero weight (entry cannot roll).
     */
    double effectiveWeight(LootEntry entry, @Nullable String activeChannel, double channelMultiplier,
            @NonNull Map<String, Integer> bias, @NonNull Set<String> lockedChannels) {
        double weight = entry.weight();
        if (entry.channel() != null) {
            if (lockedChannels.contains(entry.channel())) {
                return 0;
            }
            if (entry.channel().equals(activeChannel)) {
                weight *= channelMultiplier;
            }
            weight *= 1 + 0.5 * bias.getOrDefault(entry.channel(), 0);
        }
        return weight;
    }
}
