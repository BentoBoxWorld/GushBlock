package world.bentobox.gusher.dataobjects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests the GusherIslandData data object.
 *
 * @author tastybento
 */
class GusherIslandDataTest {

    private static final String ISLAND_ID = "island-unique-id";

    private GusherIslandData data;

    @BeforeEach
    void setUp() {
        data = new GusherIslandData(ISLAND_ID);
    }

    @Test
    void testUniqueId() {
        assertEquals(ISLAND_ID, data.getUniqueId());
        data.setUniqueId("other");
        assertEquals("other", data.getUniqueId());
    }

    @Test
    void testEruptionCount() {
        assertEquals(0, data.getEruptionCount());
        assertEquals(1, data.incrementEruptionCount());
        assertEquals(2, data.incrementEruptionCount());
        assertEquals(2, data.getEruptionCount());
        data.setEruptionCount(100);
        assertEquals(100, data.getEruptionCount());
    }

    @Test
    void testPhaseIndex() {
        assertEquals(0, data.getPhaseIndex());
        data.setPhaseIndex(3);
        assertEquals(3, data.getPhaseIndex());
    }

    @Test
    void testCubeId() {
        assertNull(data.getCubeId());
        UUID id = UUID.randomUUID();
        data.setCubeId(id);
        assertEquals(id, data.getCubeId());
        data.setCubeId(null);
        assertNull(data.getCubeId());
    }

    @Test
    void testCubeNameNeverNull() {
        assertEquals("", data.getCubeName());
        data.setCubeName("Bubbles");
        assertEquals("Bubbles", data.getCubeName());
        data.setCubeName(null);
        assertEquals("", data.getCubeName());
    }

    @Test
    void testCubeArchetypeNeverNull() {
        assertEquals("", data.getCubeArchetype());
        data.setCubeArchetype("sticky");
        assertEquals("sticky", data.getCubeArchetype());
        data.setCubeArchetype(null);
        assertEquals("", data.getCubeArchetype());
    }

    @Test
    void testCubeRespawnAt() {
        assertEquals(0, data.getCubeRespawnAt());
        data.setCubeRespawnAt(12345L);
        assertEquals(12345L, data.getCubeRespawnAt());
    }

    @Test
    void testStickyStashNeverNull() {
        assertNotNull(data.getStickyStash());
        assertTrue(data.getStickyStash().isEmpty());
        data.setStickyStash(null);
        assertNotNull(data.getStickyStash());
    }

    @Test
    void testPendingBiasNeverNull() {
        assertNotNull(data.getPendingBias());
        assertTrue(data.getPendingBias().isEmpty());
        data.getPendingBias().put("mineral", 5);
        assertEquals(5, data.getPendingBias().get("mineral"));
        data.setPendingBias(null);
        assertNotNull(data.getPendingBias());
    }

    @Test
    void testJackpot() {
        assertFalse(data.isJackpotArmed());
        data.setJackpotArmed(true);
        assertTrue(data.isJackpotArmed());
        assertEquals(0, data.getJackpotCooldownUntil());
        data.setJackpotCooldownUntil(999L);
        assertEquals(999L, data.getJackpotCooldownUntil());
    }

    @Test
    void testKeystoneUnlocks() {
        assertFalse(data.isNetherUnlocked());
        assertFalse(data.isEndUnlocked());
        data.setNetherUnlocked(true);
        assertTrue(data.isNetherUnlocked());
        assertFalse(data.isEndUnlocked());
        data.setEndUnlocked(true);
        assertTrue(data.isEndUnlocked());
    }

    @Test
    void testLockedChannels() {
        // Both channels locked by default
        assertEquals(java.util.Set.of("nether", "end"), data.getLockedChannels());
        data.setNetherUnlocked(true);
        assertEquals(java.util.Set.of("end"), data.getLockedChannels());
        data.setEndUnlocked(true);
        assertTrue(data.getLockedChannels().isEmpty());
    }
}
