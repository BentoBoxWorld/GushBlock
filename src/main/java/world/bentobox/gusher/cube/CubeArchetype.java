package world.bentobox.gusher.cube;

import java.util.Locale;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;

/**
 * The plugin-side view of a sulfur cube archetype (spec §4.3): the loot
 * channel it selects and its behavior twist. Mapped from the fed block using
 * the vanilla {@code sulfur_cube_archetype/*} item tags where available, with
 * a family heuristic fallback (also used in unit tests, where the vanilla
 * tags are unavailable - see docs/PROGRESS.md).
 *
 * <p>Only families the spec maps get channels; the other vanilla archetypes
 * fall through to {@link #REGULAR}.
 *
 * @author tastybento
 */
public enum CubeArchetype {

    /** Unfed / sheared: base table only. */
    NONE(null, 1.0),
    /** Stone/dirt/minerals: mineral channel. */
    REGULAR("mineral", 1.0),
    /** Wood/bamboo: forestry channel; cube bounces on eruption (vanilla). */
    BOUNCY("forestry", 1.0),
    /** Wool: husbandry channel; cube drifts up in the plume (vanilla). */
    LIGHT("husbandry", 1.0),
    /** Ice/snow: gems channel; loot launches 25% faster (harder catches). */
    FAST_SLIDING("gems", 1.25),
    /** Honeycomb: no channel; auto-collects nearby landed loot. */
    STICKY(null, 1.0),
    /** Soul sand/soil: no channel; hazard chance halved (warding). */
    HIGH_RESISTANCE(null, 1.0),
    /** Magma block: nether channel; cube deals vanilla contact damage. */
    HOT("nether", 1.0),
    /** TNT: jackpot mode (spec §4.4). */
    EXPLOSIVE(null, 1.0);

    @Nullable
    private final String channel;
    private final double lootVelocityMultiplier;

    CubeArchetype(@Nullable String channel, double lootVelocityMultiplier) {
        this.channel = channel;
        this.lootVelocityMultiplier = lootVelocityMultiplier;
    }

    /**
     * @return the loot channel this archetype biases, or null
     */
    @Nullable
    public String getChannel() {
        return channel;
    }

    /**
     * @return multiplier applied to loot launch velocity (fast_sliding: 1.25)
     */
    public double getLootVelocityMultiplier() {
        return lootVelocityMultiplier;
    }

    /**
     * @return lowercase name for persistence and display
     */
    @NonNull
    public String getId() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * Parse a persisted id back to an archetype.
     *
     * @param id lowercase id, may be empty
     * @return the archetype, NONE if empty/unknown
     */
    @NonNull
    public static CubeArchetype fromId(@Nullable String id) {
        if (id == null || id.isEmpty()) {
            return NONE;
        }
        try {
            return valueOf(id.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return NONE;
        }
    }

    /**
     * Map a fed block material to the archetype it produces. Prefers the
     * vanilla item tags; falls back to the spec §4.3 family table.
     *
     * @param material the fed block material
     * @return the archetype, or null if this material is not a cube feed
     */
    @Nullable
    public static CubeArchetype fromMaterial(@NonNull Material material) {
        if (!material.isBlock()) {
            return null;
        }
        // Vanilla tags are authoritative when present (null under MockBukkit)
        CubeArchetype tagged = fromVanillaTags(material);
        if (tagged != null) {
            return tagged;
        }
        return fromFamily(material);
    }

    @Nullable
    private static CubeArchetype fromVanillaTags(Material material) {
        if (isTagged(Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_EXPLOSIVE, material)) {
            return EXPLOSIVE;
        }
        if (isTagged(Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_STICKY, material)) {
            return STICKY;
        }
        if (isTagged(Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_HIGH_RESISTANCE, material)) {
            return HIGH_RESISTANCE;
        }
        if (isTagged(Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_HOT, material)) {
            return HOT;
        }
        if (isTagged(Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_BOUNCY, material)
                || isTagged(Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_SLOW_BOUNCY, material)) {
            return BOUNCY;
        }
        if (isTagged(Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_LIGHT, material)) {
            return LIGHT;
        }
        if (isTagged(Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_FAST_SLIDING, material)
                || isTagged(Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_SLOW_SLIDING, material)) {
            return FAST_SLIDING;
        }
        if (isTagged(Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_REGULAR, material)
                || isTagged(Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_FAST_FLAT, material)
                || isTagged(Tag.ITEMS_SULFUR_CUBE_ARCHETYPE_SLOW_FLAT, material)) {
            return REGULAR;
        }
        return null;
    }

    private static boolean isTagged(@Nullable Tag<Material> tag, Material material) {
        return tag != null && tag.isTagged(material);
    }

    /**
     * Spec §4.3 family fallback for when vanilla tags are unavailable or the
     * material is untagged.
     */
    @Nullable
    static CubeArchetype fromFamily(Material material) {
        String name = material.name().toUpperCase(Locale.ROOT);
        if (material == Material.TNT) {
            return EXPLOSIVE;
        }
        if (material == Material.HONEYCOMB_BLOCK) {
            return STICKY;
        }
        if (material == Material.SOUL_SAND || material == Material.SOUL_SOIL) {
            return HIGH_RESISTANCE;
        }
        if (material == Material.MAGMA_BLOCK) {
            return HOT;
        }
        if (Tag.WOOL.isTagged(material)) {
            return LIGHT;
        }
        if (name.contains("ICE") || name.contains("SNOW")) {
            return FAST_SLIDING;
        }
        if (Tag.LOGS.isTagged(material) || Tag.PLANKS.isTagged(material) || name.contains("BAMBOO")) {
            return BOUNCY;
        }
        if (name.contains("STONE") || name.contains("DIRT") || name.contains("DEEPSLATE") || name.endsWith("_ORE")
                || name.contains("GRANITE") || name.contains("DIORITE") || name.contains("ANDESITE")
                || name.contains("GRAVEL") || name.contains("SAND")) {
            return REGULAR;
        }
        return null;
    }
}
