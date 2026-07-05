package world.bentobox.gusher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.bukkit.Material;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.managers.PlaceholdersManager;
import world.bentobox.gusher.dataobjects.GusherIslandData;
import world.bentobox.gusher.geyser.GeyserEngine;
import world.bentobox.gusher.geyser.Hazards;
import world.bentobox.gusher.geyser.LootEntry;
import world.bentobox.gusher.geyser.Phase;
import world.bentobox.gusher.geyser.PhasesManager;
import world.bentobox.gusher.listeners.CatchListener;

/**
 * Tests the Gusher placeholders.
 *
 * @author tastybento
 */
class GusherPlaceholdersTest extends CommonTestSetup {

    private static final String ISLAND_ID = "island-unique-id";

    @Mock
    private Gusher addon;
    @Mock
    private GeyserEngine engine;
    @Mock
    private PhasesManager phasesManager;
    @Mock
    private CatchListener catchListener;
    @Mock
    private PlaceholdersManager pm;

    private GusherIslandData data;
    private GusherPlaceholders placeholders;
    private User user;

    @Override
    @BeforeEach
    public void setUp() throws Exception {
        super.setUp();
        data = new GusherIslandData(ISLAND_ID);

        when(addon.getIslands()).thenReturn(im);
        when(addon.getOverWorld()).thenReturn(world);
        when(addon.getGeyserEngine()).thenReturn(engine);
        when(addon.getPhasesManager()).thenReturn(phasesManager);
        when(addon.getIslandData(any())).thenReturn(data);
        when(addon.getCatchListener()).thenReturn(catchListener);

        when(im.getIsland(world, User.getInstance(mockPlayer))).thenReturn(island);
        Phase phase = new Phase("Hot Spring", 50, 4, 8, Hazards.NONE,
                List.of(new LootEntry(Material.SULFUR, null, 10, null, 1, 1)));
        when(phasesManager.getPhase(anyLong())).thenReturn(phase);

        user = User.getInstance(mockPlayer);
        placeholders = new GusherPlaceholders(addon, pm);
    }

    @Test
    void testCountdown() {
        when(engine.getSecondsUntilEruption(island)).thenReturn(42);
        assertEquals("42", placeholders.getCountdown(user));
        when(engine.getSecondsUntilEruption(island)).thenReturn(-1);
        assertEquals("", placeholders.getCountdown(user));
    }

    @Test
    void testPhaseName() {
        assertEquals("Hot Spring", placeholders.getPhaseName(user));
    }

    @Test
    void testEruptionCount() {
        data.setEruptionCount(77);
        assertEquals("77", placeholders.getEruptionCount(user));
    }

    @Test
    void testCubeArchetype() {
        data.setCubeArchetype("sticky");
        assertEquals("sticky", placeholders.getCubeArchetype(user));
    }

    @Test
    void testBiasSummary() {
        assertEquals("", placeholders.getBiasSummary(user));
        data.setPendingBias(new java.util.HashMap<>(Map.of("mineral", 3)));
        assertEquals("mineral +3", placeholders.getBiasSummary(user));
    }

    @Test
    void testStreak() {
        when(catchListener.getStreak(uuid)).thenReturn(4);
        assertEquals("4", placeholders.getStreak(user));
    }

    @Test
    void testNullUser() {
        assertEquals("", placeholders.getCountdown(null));
        assertEquals("", placeholders.getPhaseName(null));
        assertEquals("0", placeholders.getStreak(null));
    }
}
