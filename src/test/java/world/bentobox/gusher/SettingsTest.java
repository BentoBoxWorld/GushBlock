package world.bentobox.gusher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests the Gusher Settings defaults and accessors.
 *
 * @author tastybento
 */
class SettingsTest {

    private Settings settings;

    @BeforeEach
    void setUp() {
        settings = new Settings();
    }

    // ------------------------------------------------------------------
    // Identity / WorldSettings basics
    // ------------------------------------------------------------------

    @Test
    void testCommandDefaults() {
        assertEquals("gush", settings.getPlayerCommandAliases());
        assertEquals("gushadmin", settings.getAdminCommandAliases());
        assertEquals("create", settings.getDefaultNewPlayerAction());
        assertEquals("go", settings.getDefaultPlayerAction());
        assertEquals("status", settings.getStatusCommand());
        assertEquals("stash", settings.getStashCommand());
    }

    @Test
    void testWorldDefaults() {
        assertEquals("Gusher", settings.getFriendlyName());
        assertEquals("gusher_world", settings.getWorldName());
        assertEquals("gusher", settings.getPermissionPrefix());
        // Void world - no sea
        assertEquals(0, settings.getSeaHeight());
        // Nether and End are off by design (spec §7)
        assertFalse(settings.isNetherGenerate());
        assertFalse(settings.isNetherIslands());
        assertFalse(settings.isEndGenerate());
        assertFalse(settings.isEndIslands());
    }

    // ------------------------------------------------------------------
    // Geyser settings
    // ------------------------------------------------------------------

    @Test
    void testGeyserDefaults() {
        assertEquals(90, settings.getIntervalMin());
        assertEquals(240, settings.getIntervalMax());
        assertEquals(10, settings.getTelegraphSeconds());
        assertEquals(3, settings.getEruptingSeconds());
        assertEquals(1.6, settings.getLaunchVelocity(), 0.0001);
        assertEquals(6, settings.getColumnHeight());
        assertEquals(0.8, settings.getLootVelocityMin(), 0.0001);
        assertEquals(1.4, settings.getLootVelocityMax(), 0.0001);
        assertEquals(0.35, settings.getLootSpread(), 0.0001);
        assertEquals(40, settings.getCatchWindowTicks());
        assertFalse(settings.isOfflineEruptions());
    }

    @Test
    void testGeyserSetters() {
        settings.setIntervalMin(10);
        settings.setIntervalMax(20);
        settings.setTelegraphSeconds(5);
        settings.setEruptingSeconds(2);
        settings.setLaunchVelocity(2.0);
        settings.setColumnHeight(10);
        settings.setOfflineEruptions(true);
        assertEquals(10, settings.getIntervalMin());
        assertEquals(20, settings.getIntervalMax());
        assertEquals(5, settings.getTelegraphSeconds());
        assertEquals(2, settings.getEruptingSeconds());
        assertEquals(2.0, settings.getLaunchVelocity(), 0.0001);
        assertEquals(10, settings.getColumnHeight());
        assertTrue(settings.isOfflineEruptions());
    }

    // ------------------------------------------------------------------
    // Cube settings
    // ------------------------------------------------------------------

    @Test
    void testCubeDefaults() {
        assertEquals(60, settings.getCubeRespawnSeconds());
        assertEquals(24, settings.getCubeDeathRespawnHours());
        assertEquals(4.0, settings.getStickyRadius(), 0.0001);
        assertEquals(5, settings.getJackpotMultiplier());
        assertEquals(30, settings.getJackpotCooldownMinutes());
        assertEquals(3.0, settings.getChannelWeightMultiplier(), 0.0001);
    }

    @Test
    void testCubeSetters() {
        settings.setCubeRespawnSeconds(120);
        settings.setCubeDeathRespawnHours(1);
        settings.setStickyRadius(8.0);
        settings.setJackpotMultiplier(10);
        settings.setJackpotCooldownMinutes(5);
        settings.setChannelWeightMultiplier(2.0);
        assertEquals(120, settings.getCubeRespawnSeconds());
        assertEquals(1, settings.getCubeDeathRespawnHours());
        assertEquals(8.0, settings.getStickyRadius(), 0.0001);
        assertEquals(10, settings.getJackpotMultiplier());
        assertEquals(5, settings.getJackpotCooldownMinutes());
        assertEquals(2.0, settings.getChannelWeightMultiplier(), 0.0001);
    }

    // ------------------------------------------------------------------
    // Debug
    // ------------------------------------------------------------------

    @Test
    void testDebugDefaultOff() {
        assertFalse(settings.isDebug());
        settings.setDebug(true);
        assertTrue(settings.isDebug());
    }
}
