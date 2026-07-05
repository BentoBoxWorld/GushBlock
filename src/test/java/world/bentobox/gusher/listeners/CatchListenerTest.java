package world.bentobox.gusher.listeners;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import world.bentobox.gusher.CommonTestSetup;
import world.bentobox.gusher.Gusher;
import world.bentobox.gusher.Settings;
import world.bentobox.gusher.cube.CubeManager;
import world.bentobox.gusher.dataobjects.GusherIslandData;
import world.bentobox.gusher.events.GeyserEruptedEvent;
import world.bentobox.gusher.geyser.Hazards;
import world.bentobox.gusher.geyser.LootEntry;
import world.bentobox.gusher.geyser.Phase;
import world.bentobox.gusher.geyser.PhasesManager;
import world.bentobox.gusher.util.Debug;

/**
 * Tests the catch streak mechanic (spec §3.4).
 *
 * @author tastybento
 */
class CatchListenerTest extends CommonTestSetup {

    private static final String ISLAND_ID = "island-unique-id";

    @Mock
    private Gusher addon;
    @Mock
    private CubeManager cubeManager;
    @Mock
    private PhasesManager phasesManager;
    @Mock
    private Item lootItem;

    private Settings settings;
    private GusherIslandData data;
    private CatchListener listener;
    private UUID itemId;

    @Override
    @BeforeEach
    public void setUp() throws Exception {
        super.setUp();
        settings = new Settings();
        data = new GusherIslandData(ISLAND_ID);

        when(addon.getSettings()).thenReturn(settings);
        when(addon.getDebug()).thenReturn(new Debug(addon));
        when(addon.getIslands()).thenReturn(im);
        when(addon.getOverWorld()).thenReturn(world);
        when(addon.getCubeManager()).thenReturn(cubeManager);
        when(addon.getPhasesManager()).thenReturn(phasesManager);
        when(addon.getIslandData(any())).thenReturn(data);

        when(island.getUniqueId()).thenReturn(ISLAND_ID);
        when(im.getIslandById(ISLAND_ID)).thenReturn(Optional.of(island));

        itemId = UUID.randomUUID();
        when(lootItem.getUniqueId()).thenReturn(itemId);
        when(lootItem.getLocation()).thenReturn(location);
        when(location.getY()).thenReturn(120.0);

        Phase phase = new Phase("Test", 0, 4, 8, Hazards.NONE,
                List.of(new LootEntry(Material.SULFUR, null, 10, null, 1, 1)));
        when(phasesManager.getPhase(org.mockito.ArgumentMatchers.anyLong())).thenReturn(phase);

        listener = new CatchListener(addon);
        // Track one item via the eruption event
        GeyserEruptedEvent event = mock(GeyserEruptedEvent.class);
        when(event.getLoot()).thenReturn(List.of(lootItem));
        when(event.getIsland()).thenReturn(island);
        listener.onErupted(event);
    }

    private EntityPickupItemEvent pickup() {
        EntityPickupItemEvent e = mock(EntityPickupItemEvent.class);
        when(e.getItem()).thenReturn(lootItem);
        when(e.getEntity()).thenReturn(mockPlayer);
        return e;
    }

    @Test
    void testAirborneCatchBuildsStreak() {
        // Never touched ground: airborne catch
        listener.onPickup(pickup());
        assertEquals(1, listener.getStreak(uuid));
    }

    @Test
    void testConsecutiveCatches() {
        listener.onPickup(pickup());
        // Track a second item and catch it too
        Item second = mock(Item.class);
        UUID secondId = UUID.randomUUID();
        when(second.getUniqueId()).thenReturn(secondId);
        when(second.getLocation()).thenReturn(location);
        GeyserEruptedEvent event = mock(GeyserEruptedEvent.class);
        when(event.getLoot()).thenReturn(List.of(second));
        when(event.getIsland()).thenReturn(island);
        listener.onErupted(event);
        EntityPickupItemEvent e = mock(EntityPickupItemEvent.class);
        when(e.getItem()).thenReturn(second);
        when(e.getEntity()).thenReturn(mockPlayer);
        listener.onPickup(e);
        assertEquals(2, listener.getStreak(uuid));
    }

    @Test
    void testUntrackedItemIgnored() {
        Item random = mock(Item.class);
        when(random.getUniqueId()).thenReturn(UUID.randomUUID());
        EntityPickupItemEvent e = mock(EntityPickupItemEvent.class);
        when(e.getItem()).thenReturn(random);
        when(e.getEntity()).thenReturn(mockPlayer);
        listener.onPickup(e);
        assertEquals(0, listener.getStreak(uuid));
    }

    @Test
    void testMobPickupIgnored() {
        Zombie zombie = mock(Zombie.class);
        EntityPickupItemEvent e = mock(EntityPickupItemEvent.class);
        when(e.getItem()).thenReturn(lootItem);
        when(e.getEntity()).thenReturn(zombie);
        listener.onPickup(e);
        assertEquals(0, listener.getStreak(uuid));
        // Item no longer tracked (consumed by the mob)
        listener.onPickup(pickup());
        assertEquals(0, listener.getStreak(uuid));
    }

    @Test
    void testVoidLossResetsStreaks() {
        // Build a streak first
        listener.onPickup(pickup());
        assertEquals(1, listener.getStreak(uuid));
        // Track another item, let it fall into the void and vanish
        Item doomed = mock(Item.class);
        UUID doomedId = UUID.randomUUID();
        when(doomed.getUniqueId()).thenReturn(doomedId);
        org.bukkit.Location lowLoc = mock(org.bukkit.Location.class);
        when(lowLoc.getY()).thenReturn(-100.0);
        when(doomed.getLocation()).thenReturn(lowLoc);
        GeyserEruptedEvent event = mock(GeyserEruptedEvent.class);
        when(event.getLoot()).thenReturn(List.of(doomed));
        when(event.getIsland()).thenReturn(island);
        listener.onErupted(event);
        // First tick: item alive, low Y recorded
        when(doomed.isValid()).thenReturn(true);
        when(doomed.isOnGround()).thenReturn(false);
        mockedBukkit.when(() -> Bukkit.getEntity(doomedId)).thenReturn(doomed);
        when(world.getMinHeight()).thenReturn(-64);
        when(island.getPlayersOnIsland()).thenReturn(List.of(mockPlayer));
        listener.tick();
        // Second tick: item gone below the floor -> miss, streak reset
        mockedBukkit.when(() -> Bukkit.getEntity(doomedId)).thenReturn(null);
        listener.tick();
        assertEquals(0, listener.getStreak(uuid));
    }
}
