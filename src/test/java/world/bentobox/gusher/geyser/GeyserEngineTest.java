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
import world.bentobox.gusher.cube.CubeArchetype;
import world.bentobox.gusher.cube.CubeManager;
import world.bentobox.gusher.dataobjects.GusherIslandData;
import world.bentobox.gusher.dataobjects.IslandDataManager;
import world.bentobox.gusher.events.GeyserEruptEvent;
import world.bentobox.gusher.events.GeyserEruptedEvent;
import world.bentobox.gusher.events.GusherPhaseEvent;
import world.bentobox.gusher.util.Debug;
import world.bentobox.gusher.util.GusherPdc;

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

    @Mock
    private PhasesManager phasesManager;

    private Settings settings;
    private GusherIslandData data;
    private GeyserEngine engine;
    private Phase phase;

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
        when(cubeManager.getArchetype(island)).thenReturn(CubeArchetype.NONE);
        when(location.getBlock()).thenReturn(block);
        when(location.add(anyDouble(), anyDouble(), anyDouble())).thenReturn(location);
        when(block.getBlockData()).thenReturn(potentSulfur);

        // Loot
        when(world.dropItem(any(), any())).thenReturn(lootItem);
        when(lootItem.getPersistentDataContainer()).thenReturn(itemPdc);
        when(world.getNearbyEntities(any(BoundingBox.class))).thenReturn(Collections.emptyList());

        // A simple test phase: 4-8 items, no hazards
        phase = new Phase("TestPhase", 0, 4, 8, Hazards.NONE, List.of(
                new LootEntry(Material.SULFUR, null, 10, null, 1, 2),
                new LootEntry(Material.COBBLESTONE, null, 5, "mineral", 1, 3),
                new LootEntry(Material.DIAMOND, null, 1, "gems", 1, 1)));
        when(addon.getPhasesManager()).thenReturn(phasesManager);
        when(phasesManager.getPhase(org.mockito.ArgumentMatchers.anyLong())).thenReturn(phase);
        when(phasesManager.getPhaseIndex(org.mockito.ArgumentMatchers.anyLong())).thenReturn(0);
        when(phasesManager.getPhases()).thenReturn(List.of(phase));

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
        // Erupted: now in ERUPTING state, loot pending until the plume settles
        assertEquals(GeyserState.ERUPTING, status.getState());
        assertEquals(settings.getEruptingSeconds(), status.getCounter());
        assertNotNull(status.getPendingLootPhase());
        // Eruption incremented the count and saved
        assertEquals(1, data.getEruptionCount());
        verify(islandDataManager).save(island);
        // Pre-event fired at eruption; loot has NOT paid out yet (vanilla
        // plume would fling it into the void - playtest bug)
        ArgumentCaptor<Event> captor = ArgumentCaptor.forClass(Event.class);
        verify(pim, atLeastOnce()).callEvent(captor.capture());
        List<Event> events = captor.getAllValues();
        assertTrue(events.stream().anyMatch(GeyserEruptEvent.class::isInstance), "GeyserEruptEvent not fired");
        verify(world, never()).dropItem(any(), any());
    }

    @Test
    void testEruptionSpawnsTaggedLootWhenPlumeSettles() {
        GeyserStatus status = prime(GeyserState.TELEGRAPH, 1);
        engine.tickIsland(island); // erupts -> ERUPTING with pending loot
        status.setState(GeyserState.ERUPTING, 1);
        engine.tickIsland(island); // plume settles -> DORMANT + loot payout
        assertEquals(GeyserState.COOLDOWN, status.getState());
        assertNull(status.getPendingLootPhase());
        // Loot was spawned (4-8 items), tagged and launched
        verify(world, atLeastOnce()).dropItem(any(), any());
        verify(itemPdc, atLeastOnce()).set(any(), any(), any());
        verify(lootItem, atLeastOnce()).setVelocity(any(Vector.class));
        // Post-event carries the loot
        ArgumentCaptor<Event> captor = ArgumentCaptor.forClass(Event.class);
        verify(pim, atLeastOnce()).callEvent(captor.capture());
        assertTrue(captor.getAllValues().stream().anyMatch(GeyserEruptedEvent.class::isInstance),
                "GeyserEruptedEvent not fired");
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
        status.setPendingLootPhase(null); // no eruption fired in this test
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
        when(zombie.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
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

    @Test
    void testLaunchEntitiesSkipsTaggedLoot() {
        Item taggedLoot = mock(Item.class);
        PersistentDataContainer lootPdc = mock(PersistentDataContainer.class);
        when(taggedLoot.getPersistentDataContainer()).thenReturn(lootPdc);
        when(lootPdc.has(GusherPdc.LOOT, org.bukkit.persistence.PersistentDataType.BYTE)).thenReturn(true);
        when(world.getNearbyEntities(any(BoundingBox.class))).thenReturn(List.of(taggedLoot));

        engine.launchEntities(location);

        verify(taggedLoot, never()).setVelocity(any());
    }

    // ------------------------------------------------------------------
    // Loot table
    // ------------------------------------------------------------------

    @Test
    void testSpawnLootCountInRange() {
        List<Item> loot = engine.spawnLoot(island, location, phase, data);
        assertTrue(loot.size() >= 4 && loot.size() <= 8, "loot count " + loot.size());
    }

    @Test
    void testPhaseAdvanceFiresEventAndUpdatesIndex() {
        when(phasesManager.getPhaseIndex(org.mockito.ArgumentMatchers.anyLong())).thenReturn(1);
        Phase next = new Phase("NextPhase", 1, 4, 8, Hazards.NONE,
                List.of(new LootEntry(Material.SULFUR, null, 10, null, 1, 1)));
        when(phasesManager.getPhases()).thenReturn(List.of(phase, next));

        prime(GeyserState.TELEGRAPH, 1);
        engine.tickIsland(island);

        assertEquals(1, data.getPhaseIndex());
        ArgumentCaptor<Event> captor = ArgumentCaptor.forClass(Event.class);
        verify(pim, atLeastOnce()).callEvent(captor.capture());
        assertTrue(captor.getAllValues().stream().anyMatch(GusherPhaseEvent.class::isInstance),
                "GusherPhaseEvent not fired");
    }

    @Test
    void testJackpotEruption() {
        data.setJackpotArmed(true);
        List<Item> loot = engine.spawnLoot(island, location, phase, data);
        // 4-8 base x5 multiplier
        assertTrue(loot.size() >= 20 && loot.size() <= 40, "jackpot loot count " + loot.size());
        // Gamble resolved: disarmed, cooldown running, TNT ejected
        assertTrue(!data.isJackpotArmed(), "jackpot should disarm");
        assertTrue(data.getJackpotCooldownUntil() > System.currentTimeMillis(), "cooldown should be set");
        verify(cubeManager).ejectTnt(island);
    }

    @Test
    void testFastSlidingBoostsLootVelocity() {
        when(cubeManager.getArchetype(island)).thenReturn(CubeArchetype.FAST_SLIDING);
        engine.spawnLoot(island, location, phase, data);
        ArgumentCaptor<Vector> captor = ArgumentCaptor.forClass(Vector.class);
        verify(lootItem, atLeastOnce()).setVelocity(captor.capture());
        // Max possible base up-velocity is 1.4; with 1.25 multiplier some rolls
        // exceed it and none exceed 1.75
        assertTrue(captor.getAllValues().stream().allMatch(v -> v.getY() <= 1.4 * 1.25 + 0.0001));
        assertTrue(captor.getAllValues().stream().allMatch(v -> v.getY() >= 0.8 - 0.0001));
    }

    @Test
    void testBiasClearedAfterPayout() {
        data.getPendingBias().put("mineral", 5);
        GeyserStatus status = prime(GeyserState.TELEGRAPH, 1);
        engine.tickIsland(island); // erupt
        assertTrue(!data.getPendingBias().isEmpty(), "bias survives until payout");
        status.setState(GeyserState.ERUPTING, 1);
        engine.tickIsland(island); // payout
        assertTrue(data.getPendingBias().isEmpty(), "bias should clear after payout");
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
    void testIslandDeletedWithNullIslandDoesNotThrow() {
        // BentoBox fires the DELETED event with only an IslandDeletion payload
        // (getIsland() == null) - live NPE from playtest round 2
        engine.tickIsland(island);
        var e = mock(world.bentobox.bentobox.api.events.island.IslandDeletedEvent.class);
        when(e.getIsland()).thenReturn(null);
        var deletion = mock(world.bentobox.bentobox.database.objects.IslandDeletion.class);
        when(e.getDeletedIslandInfo()).thenReturn(deletion);
        when(deletion.getLocation()).thenReturn(location);
        when(deletion.getWorld()).thenReturn(world);
        when(deletion.getMinX()).thenReturn(-100);
        when(deletion.getMaxX()).thenReturn(100);
        when(deletion.getMinZ()).thenReturn(-100);
        when(deletion.getMaxZ()).thenReturn(100);

        engine.onIslandDeleted(e); // must not throw

        // Status pruned by location (geyser base 0,0,0 inside the box)
        assertNull(engine.getStatus(island));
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
