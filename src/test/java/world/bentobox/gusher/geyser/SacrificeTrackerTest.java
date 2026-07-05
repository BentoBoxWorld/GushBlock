package world.bentobox.gusher.geyser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import world.bentobox.gusher.CommonTestSetup;

/**
 * Tests the sacrifice material categorizer (spec §5).
 *
 * @author tastybento
 */
class SacrificeTrackerTest extends CommonTestSetup {

    @Test
    void testMineral() {
        assertEquals("mineral", SacrificeTracker.categorize(Material.IRON_ORE));
        assertEquals("mineral", SacrificeTracker.categorize(Material.RAW_COPPER));
        assertEquals("mineral", SacrificeTracker.categorize(Material.IRON_INGOT));
        assertEquals("mineral", SacrificeTracker.categorize(Material.COAL));
        assertEquals("mineral", SacrificeTracker.categorize(Material.COBBLESTONE));
        assertEquals("mineral", SacrificeTracker.categorize(Material.REDSTONE));
    }

    @Test
    void testForestry() {
        assertEquals("forestry", SacrificeTracker.categorize(Material.OAK_LOG));
        assertEquals("forestry", SacrificeTracker.categorize(Material.BIRCH_PLANKS));
        assertEquals("forestry", SacrificeTracker.categorize(Material.SPRUCE_SAPLING));
        assertEquals("forestry", SacrificeTracker.categorize(Material.BAMBOO));
    }

    @Test
    void testHusbandry() {
        assertEquals("husbandry", SacrificeTracker.categorize(Material.WHITE_WOOL));
        assertEquals("husbandry", SacrificeTracker.categorize(Material.LEATHER));
        assertEquals("husbandry", SacrificeTracker.categorize(Material.STRING));
        assertEquals("husbandry", SacrificeTracker.categorize(Material.BREAD));
    }

    @Test
    void testGems() {
        assertEquals("gems", SacrificeTracker.categorize(Material.DIAMOND));
        assertEquals("gems", SacrificeTracker.categorize(Material.EMERALD));
        assertEquals("gems", SacrificeTracker.categorize(Material.AMETHYST_SHARD));
        assertEquals("gems", SacrificeTracker.categorize(Material.LAPIS_LAZULI));
    }

    @Test
    void testNether() {
        assertEquals("nether", SacrificeTracker.categorize(Material.NETHERRACK));
        assertEquals("nether", SacrificeTracker.categorize(Material.SOUL_SAND));
        assertEquals("nether", SacrificeTracker.categorize(Material.MAGMA_BLOCK));
        assertEquals("nether", SacrificeTracker.categorize(Material.BLAZE_ROD));
        assertEquals("nether", SacrificeTracker.categorize(Material.QUARTZ));
    }

    @Test
    void testUncategorized() {
        assertNull(SacrificeTracker.categorize(Material.DIRT));
        assertNull(SacrificeTracker.categorize(Material.GLASS));
        assertNull(SacrificeTracker.categorize(Material.STICK));
    }
}
