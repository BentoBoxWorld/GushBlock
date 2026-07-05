package world.bentobox.gusher.geyser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.PotentSulfur;
import org.bukkit.entity.Item;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;

import world.bentobox.gusher.CommonTestSetup;
import world.bentobox.gusher.Gusher;
import world.bentobox.gusher.Settings;
import world.bentobox.gusher.cube.CubeManager;
import world.bentobox.gusher.dataobjects.GusherIslandData;
import world.bentobox.gusher.dataobjects.IslandDataManager;
import world.bentobox.gusher.events.GeyserEruptEvent;
import world.bentobox.gusher.events.GeyserEruptedEvent;
import world.bentobox.gusher.util.Debug;

/**
 * Tests the GeyserEngine state machine and eruption mechanics.
 *
 * @author tastybento
 */
class GeyserEngineTest extends CommonTestSetup {

    private static final String ISLAND_ID = "island-unique-id";

    @Mock
    private Gusher addon;
    @Mock
    private CubeManager cubeManager;
    @Mock
    private IslandDataManager islandDataManager;
    @Mock
    private Block block;
    @Mock
    private PotentSulfur potentSulfur;
    @Mock
    private Item lootItem;
    @Mock
    private PersistentDataContainer itemPdc;

    private Settings settings;
    private GusherIslandData data;
    private GeyserEngine engine;

    @Override
    @BeforeEach
    public void setUp() throws Exception {
        super.setUp();
        settings = new Settings();
        data = new GusherIslandData(ISLAND_ID);

        when(addon.getSettings()).thenReturn(settings);
        when(addon.getDebug()).thenReturn(new Debug(addon));
        when(addon.getCubeManager()).thenReturn(cubeManager);
        when(addon.getIslandData(any())).thenReturn(data);
        when(addon.getIslandDataManager()).thenReturn(islandDataManager);
        when(addon.getIslands()).thenReturn(im);
        when(addon.getOverWorld()).thenReturn(world);

        when(island.getUniqueId()).thenReturn(ISLAND_ID);
        when(island.getWorld()).thenReturn(world);
        when(island.getPlayersOnIsland()).thenReturn(Collections.emptyList());

        // Geyser base is the shared mocked location at 0,0,0
        when(cubeManager.findGeyserBase(island)).thenReturn(location);
        when(location.getBlock()).thenReturn(block);
        when(location.add(anyDouble(), anyDouble(), anyDouble())).thenReturn(location);
        when(block.getBlockData()).thenReturn(potentSulfur);

        // Loot
        when(world.dropItem(any(), any())).thenReturn(lootItem);
        when(lootItem.getPersistentDataContainer()).thenReturn(itemPdc);
        when(world.getNearbyEntities(any(BoundingBox.class))).thenReturn(Collections.emptyList());

        engine = new GeyserEngine(addon);
    }

    /**
     * Force the island's status into a given state.
     */
    private GeyserStatus prime(GeyserState state, int seconds) {
        engine.tickIsland(island); // creates status (enters IDLE with random counter)
        GeyserStatus status = engine.getStatus(island);
        status.setState(state, seconds);
        return status;
    }

    // ------------------------------------------------------------------
    // Scheduling & state machine
    // ------------------------------------------------------------------

    @Test
    void testFirstTickSchedulesIdleWithinConfiguredInterval() {
        engine.tickIsland(island);
        GeyserStatus status = engine.getStatus(island);
        assertNotNull(status);
        assertEquals(GeyserState.IDLE, status.getState());
        // interval - telegraph, minus the tick that just happened
        int max = settings.getIntervalMax() - settings.getTelegraphSeconds();
        int min = settings.getIntervalMin() - settings.getTelegraphSeconds() - 1;
        assertTrue(status.getCounter() >= min && status.getCounter() <= max,
                "counter " + status.getCounter() + " outside [" + min + "," + max + "]");
    }

    @Test
    void testIdleMovesToTelegraphWhenCounterExpires() {
        GeyserStatus status = prime(GeyserState.IDLE, 1);
        engine.tickIsland(island);
        assertEquals(GeyserState.TELEGRAPH, status.getState());
        assertEquals(settings.getTelegraphSeconds(), status.getCounter());
    }

    @Test
    void testTelegraphPlaysEffects() {
        prime(GeyserState.TELEGRAPH, 5);
        engine.tickIsland(island);
        verify(world, atLeastOnce()).playSound(any(Location.class), any(org.bukkit.Sound.class), anyFloat(),
                anyFloat());
    }

    @Test
    void testTelegraphEruptsAtZero() {
        GeyserStatus status = prime(GeyserState.TELEGRAPH, 1);
        engine.tickIsland(island);
        // Erupted: now in ERUPTING state
        assertEquals(GeyserState.ERUPTING, status.getState());
        assertEquals(settings.getEruptingSeconds(), status.getCounter());
        // Eruption incremented the count and saved
        assertEquals(1, data.getEruptionCount());
        verify(islandDataManager).save(island);
        // Both events fired
        ArgumentCaptor<Event> captor = ArgumentCaptor.forClass(Event.class);
        verify(pim, atLeastOnce()).callEvent(captor.capture());
        List<Event> events = captor.getAllValues();
        assertTrue(events.stream().anyMatch(GeyserEruptEvent.class::isInstance), "GeyserEruptEvent not fired");
        assertTrue(events.stream().anyMatch(GeyserEruptedEvent.class::isInstance), "GeyserEruptedEvent not fired");
    }

    @Test
    void testEruptionSpawnsTaggedLoot() {
        prime(GeyserState.TELEGRAPH, 1);
        engine.tickIsland(island);
        // Loot was spawned (4-8 items) and tagged
        verify(world, atLeastOnce()).dropItem(any(), any());
        verify(itemPdc, atLeastOnce()).set(any(), any(), any());
        verify(lootItem, atLeastOnce()).setVelocity(any(Vector.class));
    }

    @Test
    void testCancelledEruptionReschedules() {
        doAnswer(invocation -> {
            if (invocation.getArgument(0) instanceof GeyserEruptEvent e) {
                e.setCancelled(true);
            }
            return null;
        }).when(pim).callEvent(any(GeyserEruptEvent.class));

        GeyserStatus status = prime(GeyserState.TELEGRAPH, 1);
        engine.tickIsland(island);

        // Back to IDLE, nothing counted, no loot
        assertEquals(GeyserState.IDLE, status.getState());
        assertEquals(0, data.getEruptionCount());
        verify(world, never()).dropItem(any(), any());
    }

    @Test
    void testEruptingMovesToCooldownThenIdle() {
        GeyserStatus status = prime(GeyserState.ERUPTING, 1);
        engine.tickIsland(island);
        assertEquals(GeyserState.COOLDOWN, status.getState());
        // Cooldown expires back to IDLE
        status.setState(GeyserState.COOLDOWN, 1);
        engine.tickIsland(island);
        assertEquals(GeyserState.IDLE, status.getState());
    }

    // ------------------------------------------------------------------
    // Impulse
    // ------------------------------------------------------------------

    @Test
    void testLaunchEntitiesAppliesUpwardVelocity() {
        Zombie zombie = mock(Zombie.class);
        when(zombie.getVelocity()).thenReturn(new Vector(0.1, 0, -0.1));
        when(world.getNearbyEntities(any(BoundingBox.class))).thenReturn(List.of(zombie));

        engine.launchEntities(location);

        ArgumentCaptor<Vector> captor = ArgumentCaptor.forClass(Vector.class);
        verify(zombie).setVelocity(captor.capture());
        assertEquals(settings.getLaunchVelocity(), captor.getValue().getY(), 0.0001);
        // Horizontal motion preserved
        assertEquals(0.1, captor.getValue().getX(), 0.0001);
        assertEquals(-0.1, captor.getValue().getZ(), 0.0001);
    }

    // ------------------------------------------------------------------
    // Loot table
    // ------------------------------------------------------------------

    @Test
    void testRollLootAlwaysValid() {
        for (int i = 0; i < 500; i++) {
            ItemStack stack = engine.rollLoot();
            assertNotNull(stack);
            assertTrue(stack.getAmount() >= 1 && stack.getAmount() <= 4,
                    "bad amount " + stack.getAmount() + " for " + stack.getType());
            assertTrue(stack.getType() != Material.AIR);
        }
    }

    @Test
    void testSpawnLootCountInRange() {
        List<Item> loot = engine.spawnLoot(island, location);
        assertTrue(loot.size() >= 4 && loot.size() <= 8, "loot count " + loot.size());
    }

    // ------------------------------------------------------------------
    // Active island detection & cleanup
    // ------------------------------------------------------------------

    @Test
    void testTickOnlyTicksIslandsWithPlayers() {
        when(world.getPlayers()).thenReturn(Collections.emptyList());
        engine.tick();
        assertNull(engine.getStatus(island));

        when(world.getPlayers()).thenReturn(List.of(mockPlayer));
        when(im.getIslandAt(any())).thenReturn(Optional.of(island));
        engine.tick();
        assertNotNull(engine.getStatus(island));
    }

    @Test
    void testOfflineEruptionsTicksAllIslands() {
        settings.setOfflineEruptions(true);
        when(world.getPlayers()).thenReturn(Collections.emptyList());
        when(im.getIslands(world)).thenReturn(List.of(island));
        engine.tick();
        assertNotNull(engine.getStatus(island));
    }

    @Test
    void testIslandDeletedClearsState() {
        engine.tickIsland(island);
        assertNotNull(engine.getStatus(island));

        world.bentobox.bentobox.api.events.island.IslandDeletedEvent e = mock(
                world.bentobox.bentobox.api.events.island.IslandDeletedEvent.class);
        when(e.getIsland()).thenReturn(island);
        engine.onIslandDeleted(e);

        assertNull(engine.getStatus(island));
        verify(islandDataManager).delete(ISLAND_ID);
    }
}
