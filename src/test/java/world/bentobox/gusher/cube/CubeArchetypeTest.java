package world.bentobox.gusher.cube;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import world.bentobox.gusher.CommonTestSetup;

/**
 * Tests the block family to archetype mapping (spec §4.3). Under MockBukkit
 * the vanilla sulfur_cube_archetype tags are unavailable, so this exercises
 * the family fallback - the same path used at runtime for untagged blocks.
 *
 * @author tastybento
 */
class CubeArchetypeTest extends CommonTestSetup {

    @Test
    void testFamilyMapping() {
        assertEquals(CubeArchetype.EXPLOSIVE, CubeArchetype.fromMaterial(Material.TNT));
        assertEquals(CubeArchetype.STICKY, CubeArchetype.fromMaterial(Material.HONEYCOMB_BLOCK));
        assertEquals(CubeArchetype.HIGH_RESISTANCE, CubeArchetype.fromMaterial(Material.SOUL_SAND));
        assertEquals(CubeArchetype.HIGH_RESISTANCE, CubeArchetype.fromMaterial(Material.SOUL_SOIL));
        assertEquals(CubeArchetype.HOT, CubeArchetype.fromMaterial(Material.MAGMA_BLOCK));
        assertEquals(CubeArchetype.LIGHT, CubeArchetype.fromMaterial(Material.WHITE_WOOL));
        assertEquals(CubeArchetype.FAST_SLIDING, CubeArchetype.fromMaterial(Material.ICE));
        assertEquals(CubeArchetype.FAST_SLIDING, CubeArchetype.fromMaterial(Material.SNOW_BLOCK));
        assertEquals(CubeArchetype.BOUNCY, CubeArchetype.fromMaterial(Material.OAK_LOG));
        assertEquals(CubeArchetype.BOUNCY, CubeArchetype.fromMaterial(Material.BAMBOO_BLOCK));
        assertEquals(CubeArchetype.REGULAR, CubeArchetype.fromMaterial(Material.STONE));
        assertEquals(CubeArchetype.REGULAR, CubeArchetype.fromMaterial(Material.DIRT));
        assertEquals(CubeArchetype.REGULAR, CubeArchetype.fromMaterial(Material.IRON_ORE));
    }

    @Test
    void testNonFeedMaterials() {
        assertNull(CubeArchetype.fromMaterial(Material.GLASS));
        // Items (non-blocks) are never feeds
        assertNull(CubeArchetype.fromMaterial(Material.DIAMOND));
        assertNull(CubeArchetype.fromMaterial(Material.SHEARS));
    }

    @Test
    void testChannels() {
        assertEquals("mineral", CubeArchetype.REGULAR.getChannel());
        assertEquals("forestry", CubeArchetype.BOUNCY.getChannel());
        assertEquals("husbandry", CubeArchetype.LIGHT.getChannel());
        assertEquals("gems", CubeArchetype.FAST_SLIDING.getChannel());
        assertEquals("nether", CubeArchetype.HOT.getChannel());
        assertNull(CubeArchetype.STICKY.getChannel());
        assertNull(CubeArchetype.HIGH_RESISTANCE.getChannel());
        assertNull(CubeArchetype.EXPLOSIVE.getChannel());
        assertNull(CubeArchetype.NONE.getChannel());
    }

    @Test
    void testVelocityMultiplier() {
        assertEquals(1.25, CubeArchetype.FAST_SLIDING.getLootVelocityMultiplier(), 0.0001);
        assertEquals(1.0, CubeArchetype.REGULAR.getLootVelocityMultiplier(), 0.0001);
    }

    @Test
    void testIdRoundTrip() {
        for (CubeArchetype archetype : CubeArchetype.values()) {
            assertEquals(archetype, CubeArchetype.fromId(archetype.getId()));
        }
        assertEquals(CubeArchetype.NONE, CubeArchetype.fromId(""));
        assertEquals(CubeArchetype.NONE, CubeArchetype.fromId(null));
        assertEquals(CubeArchetype.NONE, CubeArchetype.fromId("bogus"));
    }
}
