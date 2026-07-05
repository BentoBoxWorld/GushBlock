package world.bentobox.gusher.cube;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.SulfurCube;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import world.bentobox.gusher.CommonTestSetup;
import world.bentobox.gusher.Gusher;
import world.bentobox.gusher.Settings;
import world.bentobox.gusher.dataobjects.GusherIslandData;
import world.bentobox.gusher.dataobjects.IslandDataManager;
import world.bentobox.gusher.util.Debug;
import world.bentobox.gusher.util.GusherPdc;
// CubeArchetype referenced without FQN because the `world` field shadows the package root

/**
 * Tests the CubeManager cube binding, lookup and protection logic.
 *
 * @author tastybento
 */
class CubeManagerTest extends CommonTestSetup {

    private static final String ISLAND_ID = "island-unique-id";

    @Mock
    private Gusher addon;
    @Mock
    private IslandDataManager islandDataManager;
    @Mock
    private SulfurCube cube;
    @Mock
    private PersistentDataContainer pdc;

    private Settings settings;
    private GusherIslandData data;
    private CubeManager cm;

    @Override
    @BeforeEach
    public void setUp() throws Exception {
        super.setUp();
        settings = new Settings();
        data = new GusherIslandData(ISLAND_ID);

        when(addon.getSettings()).thenReturn(settings);
        when(addon.getDebug()).thenReturn(new Debug(addon));
        when(addon.getIslandData(any())).thenReturn(data);
        when(addon.getIslandDataManager()).thenReturn(islandDataManager);
        when(addon.getIslands()).thenReturn(im);

        when(island.getUniqueId()).thenReturn(ISLAND_ID);
        when(island.getWorld()).thenReturn(world);
        when(island.getProtectionCenter()).thenReturn(location);

        when(cube.getPersistentDataContainer()).thenReturn(pdc);

        cm = new CubeManager(addon);
    }

    // ------------------------------------------------------------------
    // Binding & identification
    // ------------------------------------------------------------------

    @Test
    void testGetBoundIslandIdForBoundCube() {
        when(pdc.get(GusherPdc.ISLAND_CUBE, PersistentDataType.STRING)).thenReturn(ISLAND_ID);
        assertEquals(ISLAND_ID, cm.getBoundIslandId(cube));
        assertTrue(cm.isBoundCube(cube));
    }

    @Test
    void testGetBoundIslandIdForWildCube() {
        when(pdc.get(GusherPdc.ISLAND_CUBE, PersistentDataType.STRING)).thenReturn(null);
        assertNull(cm.getBoundIslandId(cube));
        assertFalse(cm.isBoundCube(cube));
    }

    @Test
    void testGetBoundIslandIdForNonCube() {
        Zombie zombie = mock(Zombie.class);
        assertNull(cm.getBoundIslandId(zombie));
        assertFalse(cm.isBoundCube(zombie));
    }

    @Test
    void testBindStoresIdAndPersistenceFlags() {
        UUID cubeId = UUID.randomUUID();
        when(cube.getUniqueId()).thenReturn(cubeId);

        cm.bind(island, cube);

        verify(cube).setRemoveWhenFarAway(false);
        verify(cube).setPersistent(true);
        verify(pdc).set(GusherPdc.ISLAND_CUBE, PersistentDataType.STRING, ISLAND_ID);
        assertEquals(cubeId, data.getCubeId());
        assertEquals(0, data.getCubeRespawnAt());
        verify(islandDataManager).save(island);
    }

    @Test
    void testBindRestoresName() {
        UUID cubeId = UUID.randomUUID();
        when(cube.getUniqueId()).thenReturn(cubeId);
        data.setCubeName("Bubbles");

        cm.bind(island, cube);

        verify(cube).customName(any());
        verify(cube).setCustomNameVisible(true);
    }

    // ------------------------------------------------------------------
    // Protection
    // ------------------------------------------------------------------

    @Test
    void testDamageCancelledForBoundCube() {
        when(pdc.get(GusherPdc.ISLAND_CUBE, PersistentDataType.STRING)).thenReturn(ISLAND_ID);
        EntityDamageEvent e = mock(EntityDamageEvent.class);
        when(e.getEntity()).thenReturn(cube);

        cm.onCubeDamage(e);

        verify(e).setCancelled(true);
    }

    @Test
    void testDamageNotCancelledForWildCube() {
        when(pdc.get(GusherPdc.ISLAND_CUBE, PersistentDataType.STRING)).thenReturn(null);
        EntityDamageEvent e = mock(EntityDamageEvent.class);
        when(e.getEntity()).thenReturn(cube);

        cm.onCubeDamage(e);

        verify(e, never()).setCancelled(true);
    }

    // ------------------------------------------------------------------
    // Death & respawn scheduling
    // ------------------------------------------------------------------

    @Test
    void testCubeDeathStartsRespawnClock() {
        when(pdc.get(GusherPdc.ISLAND_CUBE, PersistentDataType.STRING)).thenReturn(ISLAND_ID);
        when(im.getIslandById(ISLAND_ID)).thenReturn(Optional.of(island));
        data.setCubeId(UUID.randomUUID());
        EntityDeathEvent e = mock(EntityDeathEvent.class);
        when(e.getEntity()).thenReturn(cube);

        long before = System.currentTimeMillis();
        cm.onCubeDeath(e);

        assertNull(data.getCubeId());
        assertTrue(data.getCubeRespawnAt() >= before + settings.getCubeRespawnSeconds() * 1000L);
        verify(islandDataManager).save(island);
    }

    @Test
    void testNonCubeDeathIgnored() {
        Zombie zombie = mock(Zombie.class);
        EntityDeathEvent e = mock(EntityDeathEvent.class);
        when(e.getEntity()).thenReturn(zombie);

        cm.onCubeDeath(e);

        verify(im, never()).getIslandById(any());
    }

    @Test
    void testEnsureCubeStartsClockWhenMissing() {
        data.setCubeId(null);
        data.setCubeRespawnAt(0);

        cm.ensureCube(island);

        assertTrue(data.getCubeRespawnAt() > 0);
        verify(islandDataManager).save(island);
    }

    @Test
    void testEnsureCubeWaitsForClock() {
        data.setCubeId(null);
        data.setCubeRespawnAt(System.currentTimeMillis() + 60_000);

        cm.ensureCube(island);

        // Clock unchanged, no spawn attempted (world.getBlockAt never called)
        verify(world, never()).spawnEntity(any(), any());
    }

    // ------------------------------------------------------------------
    // Tether
    // ------------------------------------------------------------------

    /**
     * Set up a live cube at the given coordinates relative to the geyser base
     * (which is the shared mocked location at 0,0,0).
     */
    private void primeCubeAt(double x, double y, double z) {
        UUID cubeId = UUID.randomUUID();
        data.setCubeId(cubeId);
        mockedBukkit.when(() -> org.bukkit.Bukkit.getEntity(cubeId)).thenReturn(cube);
        when(cube.isValid()).thenReturn(true);
        Location cubeLoc = mock(Location.class);
        when(cubeLoc.getX()).thenReturn(x);
        when(cubeLoc.getY()).thenReturn(y);
        when(cubeLoc.getZ()).thenReturn(z);
        when(cubeLoc.getWorld()).thenReturn(world);
        when(cube.getLocation()).thenReturn(cubeLoc);
        when(location.add(org.mockito.ArgumentMatchers.anyDouble(), org.mockito.ArgumentMatchers.anyDouble(),
                org.mockito.ArgumentMatchers.anyDouble())).thenReturn(location);
    }

    @Test
    void testTetherLeavesNearbyCubeAlone() {
        primeCubeAt(3.0, 1.0, 2.0); // well within default 12-block radius
        cm.tetherCube(island, location);
        verify(cube, never()).teleport(any(Location.class));
    }

    @Test
    void testTetherFetchesStrayCube() {
        primeCubeAt(20.0, 1.0, 0.0); // beyond radius
        cm.tetherCube(island, location);
        verify(cube).teleport(location);
        verify(cube).setVelocity(any());
    }

    @Test
    void testTetherFetchesFallenCube() {
        primeCubeAt(1.0, -10.0, 0.0); // below the platform, inside radius
        cm.tetherCube(island, location);
        verify(cube).teleport(location);
    }

    @Test
    void testTetherRunsLossAuditWhenCubeMissing() {
        data.setCubeId(null);
        data.setCubeRespawnAt(0);
        cm.tetherCube(island, location);
        // ensureCube path: respawn clock started
        assertTrue(data.getCubeRespawnAt() > 0);
    }

    // ------------------------------------------------------------------
    // Archetype & sticky collect
    // ------------------------------------------------------------------

    @Test
    void testGetArchetypeNoneWithoutCube() {
        data.setCubeArchetype("sticky");
        data.setCubeId(null);
        assertEquals(CubeArchetype.NONE, cm.getArchetype(island));
        assertNull(cm.getActiveChannel(island));
    }

    @Test
    void testGetArchetypeAndChannelWithCube() {
        primeCubeAt(1.0, 1.0, 1.0);
        data.setCubeArchetype("hot");
        assertEquals(CubeArchetype.HOT, cm.getArchetype(island));
        assertEquals("nether", cm.getActiveChannel(island));
    }

    @Test
    void testCollectStickyAbsorbsLandedLoot() {
        primeCubeAt(1.0, 1.0, 1.0);
        data.setCubeArchetype("sticky");
        when(cube.getBoundingBox()).thenReturn(new org.bukkit.util.BoundingBox(0, 0, 0, 1, 1, 1));
        when(cube.getWorld()).thenReturn(world);
        org.bukkit.entity.Item item = mock(org.bukkit.entity.Item.class);
        org.bukkit.persistence.PersistentDataContainer itemPdc = mock(
                org.bukkit.persistence.PersistentDataContainer.class);
        when(item.getPersistentDataContainer()).thenReturn(itemPdc);
        when(itemPdc.has(GusherPdc.LOOT,
                org.bukkit.persistence.PersistentDataType.BYTE)).thenReturn(true);
        when(item.isOnGround()).thenReturn(true);
        when(item.getItemStack()).thenReturn(new org.bukkit.inventory.ItemStack(Material.SULFUR, 3));
        when(world.getNearbyEntities(any(org.bukkit.util.BoundingBox.class)))
                .thenReturn(java.util.List.of(item));

        cm.collectSticky(island);

        verify(item).remove();
        assertEquals(1, data.getStickyStash().size());
        assertEquals(3, data.getStickyStash().get(0).getAmount());
    }

    @Test
    void testCollectStickyIgnoresAirborneAndUntagged() {
        primeCubeAt(1.0, 1.0, 1.0);
        data.setCubeArchetype("sticky");
        when(cube.getBoundingBox()).thenReturn(new org.bukkit.util.BoundingBox(0, 0, 0, 1, 1, 1));
        when(cube.getWorld()).thenReturn(world);
        org.bukkit.entity.Item airborne = mock(org.bukkit.entity.Item.class);
        org.bukkit.persistence.PersistentDataContainer airbornePdc = mock(
                org.bukkit.persistence.PersistentDataContainer.class);
        when(airborne.getPersistentDataContainer()).thenReturn(airbornePdc);
        when(airborne.isOnGround()).thenReturn(false);
        when(world.getNearbyEntities(any(org.bukkit.util.BoundingBox.class)))
                .thenReturn(java.util.List.of(airborne));

        cm.collectSticky(island);

        verify(airborne, never()).remove();
        assertTrue(data.getStickyStash().isEmpty());
    }

    @Test
    void testEjectStash() {
        data.getStickyStash().add(new org.bukkit.inventory.ItemStack(Material.SULFUR, 5));
        data.getStickyStash().add(new org.bukkit.inventory.ItemStack(Material.DIAMOND, 1));
        when(world.dropItemNaturally(any(), any())).thenReturn(mock(org.bukkit.entity.Item.class));

        int ejected = cm.ejectStash(island, location);

        assertEquals(2, ejected);
        assertTrue(data.getStickyStash().isEmpty());
        verify(world, org.mockito.Mockito.times(2)).dropItemNaturally(any(), any());
    }

    // ------------------------------------------------------------------
    // Geyser location
    // ------------------------------------------------------------------

    @Test
    void testFindGeyserBaseCenterColumn() {
        Block air = mock(Block.class);
        when(air.getType()).thenReturn(Material.AIR);
        Block potent = mock(Block.class);
        when(potent.getType()).thenReturn(Material.POTENT_SULFUR);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(air);
        when(world.getBlockAt(eq(0), eq(2), eq(0))).thenReturn(potent);

        Location result = cm.findGeyserBase(island);

        assertNotNull(result);
        assertEquals(0, result.getBlockX());
        assertEquals(2, result.getBlockY());
        assertEquals(0, result.getBlockZ());
    }

    @Test
    void testFindGeyserBaseOffCenter() {
        Block air = mock(Block.class);
        when(air.getType()).thenReturn(Material.AIR);
        Block potent = mock(Block.class);
        when(potent.getType()).thenReturn(Material.POTENT_SULFUR);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(air);
        when(world.getBlockAt(eq(3), eq(1), eq(-2))).thenReturn(potent);

        Location result = cm.findGeyserBase(island);

        assertNotNull(result);
        assertEquals(3, result.getBlockX());
        assertEquals(1, result.getBlockY());
        assertEquals(-2, result.getBlockZ());
    }

    @Test
    void testFindGeyserBaseNotFound() {
        Block air = mock(Block.class);
        when(air.getType()).thenReturn(Material.AIR);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(air);

        assertNull(cm.findGeyserBase(island));
    }
}
