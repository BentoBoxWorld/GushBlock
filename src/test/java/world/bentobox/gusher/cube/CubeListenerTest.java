package world.bentobox.gusher.cube;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.bukkit.Material;
import org.bukkit.entity.SulfurCube;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import world.bentobox.bentobox.api.user.User;
import world.bentobox.gusher.CommonTestSetup;
import world.bentobox.gusher.Gusher;
import world.bentobox.gusher.Settings;
import world.bentobox.gusher.dataobjects.GusherIslandData;
import world.bentobox.gusher.dataobjects.IslandDataManager;
import world.bentobox.gusher.util.Debug;
import world.bentobox.gusher.util.GusherPdc;

/**
 * Tests cube feeding and shearing (spec §4.2-§4.4).
 *
 * @author tastybento
 */
class CubeListenerTest extends CommonTestSetup {

    private static final String ISLAND_ID = "island-unique-id";

    @Mock
    private Gusher addon;
    @Mock
    private CubeManager cubeManager;
    @Mock
    private IslandDataManager islandDataManager;
    @Mock
    private SulfurCube cube;
    @Mock
    private PersistentDataContainer pdc;

    private Settings settings;
    private GusherIslandData data;
    private CubeListener listener;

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

        when(island.getUniqueId()).thenReturn(ISLAND_ID);
        when(im.getIslandById(ISLAND_ID)).thenReturn(Optional.of(island));

        when(cube.getPersistentDataContainer()).thenReturn(pdc);
        when(cube.getLocation()).thenReturn(location);
        when(cubeManager.getBoundIslandId(cube)).thenReturn(ISLAND_ID);

        listener = new CubeListener(addon);
    }

    private PlayerInteractEntityEvent feedEvent(Material inHand) {
        when(inv.getItemInMainHand()).thenReturn(new ItemStack(inHand));
        PlayerInteractEntityEvent e = mock(PlayerInteractEntityEvent.class);
        when(e.getHand()).thenReturn(EquipmentSlot.HAND);
        when(e.getRightClicked()).thenReturn(cube);
        when(e.getPlayer()).thenReturn(mockPlayer);
        return e;
    }

    // ------------------------------------------------------------------
    // Feeding
    // ------------------------------------------------------------------

    @Test
    void testFeedDeniedForVisitor() {
        // Default CommonTestSetup: island.isAllowed(...) is false
        PlayerInteractEntityEvent e = feedEvent(Material.OAK_LOG);
        listener.onFeed(e);
        verify(e).setCancelled(true);
        assertEquals("", data.getCubeArchetype());
    }

    @Test
    void testFeedSetsArchetype() {
        when(island.isAllowed(any(User.class), any())).thenReturn(true);
        PlayerInteractEntityEvent e = feedEvent(Material.OAK_LOG);
        listener.onFeed(e);
        verify(e, never()).setCancelled(true);
        assertEquals("bouncy", data.getCubeArchetype());
        assertFalse(data.isJackpotArmed());
        verify(islandDataManager).save(island);
    }

    @Test
    void testFeedNonFeedItemIgnored() {
        when(island.isAllowed(any(User.class), any())).thenReturn(true);
        PlayerInteractEntityEvent e = feedEvent(Material.DIAMOND);
        listener.onFeed(e);
        verify(e, never()).setCancelled(true);
        assertEquals("", data.getCubeArchetype());
    }

    @Test
    void testFeedWildCubeIgnored() {
        when(island.isAllowed(any(User.class), any())).thenReturn(true);
        when(cubeManager.getBoundIslandId(cube)).thenReturn(null);
        PlayerInteractEntityEvent e = feedEvent(Material.OAK_LOG);
        listener.onFeed(e);
        assertEquals("", data.getCubeArchetype());
    }

    @Test
    void testFeedTntArmsJackpot() {
        when(island.isAllowed(any(User.class), any())).thenReturn(true);
        PlayerInteractEntityEvent e = feedEvent(Material.TNT);
        listener.onFeed(e);
        assertEquals("explosive", data.getCubeArchetype());
        assertTrue(data.isJackpotArmed());
    }

    @Test
    void testFeedTntBlockedDuringCooldown() {
        when(island.isAllowed(any(User.class), any())).thenReturn(true);
        data.setJackpotCooldownUntil(System.currentTimeMillis() + 60_000);
        PlayerInteractEntityEvent e = feedEvent(Material.TNT);
        listener.onFeed(e);
        verify(e).setCancelled(true);
        assertFalse(data.isJackpotArmed());
        assertEquals("", data.getCubeArchetype());
    }

    // ------------------------------------------------------------------
    // Keystones (obsidian -> Nether, purpur -> End)
    // ------------------------------------------------------------------

    @Test
    void testObsidianUnlocksNether() {
        when(island.isAllowed(any(User.class), any())).thenReturn(true);
        PlayerInteractEntityEvent e = feedEvent(Material.OBSIDIAN);
        listener.onFeed(e);
        assertTrue(data.isNetherUnlocked());
        assertFalse(data.isEndUnlocked());
        // Vanilla absorb cancelled; archetype not touched
        verify(e).setCancelled(true);
        assertEquals("", data.getCubeArchetype());
        verify(islandDataManager).save(island);
    }

    @Test
    void testPurpurUnlocksEnd() {
        when(island.isAllowed(any(User.class), any())).thenReturn(true);
        PlayerInteractEntityEvent e = feedEvent(Material.PURPUR_BLOCK);
        listener.onFeed(e);
        assertTrue(data.isEndUnlocked());
        assertFalse(data.isNetherUnlocked());
        verify(e).setCancelled(true);
    }

    @Test
    void testObsidianAlreadyUnlockedPassesThrough() {
        when(island.isAllowed(any(User.class), any())).thenReturn(true);
        data.setNetherUnlocked(true);
        PlayerInteractEntityEvent e = feedEvent(Material.OBSIDIAN);
        listener.onFeed(e);
        // Not a fresh keystone: no cancel, no archetype (obsidian isn't a feed), no save
        verify(e, never()).setCancelled(true);
        assertEquals("", data.getCubeArchetype());
        verify(islandDataManager, never()).save(island);
    }

    @Test
    void testKeystoneDeniedForVisitor() {
        // Default CommonTestSetup: island.isAllowed(...) is false
        PlayerInteractEntityEvent e = feedEvent(Material.OBSIDIAN);
        listener.onFeed(e);
        verify(e).setCancelled(true);
        assertFalse(data.isNetherUnlocked());
        verify(islandDataManager, never()).save(island);
    }

    // ------------------------------------------------------------------
    // Shearing
    // ------------------------------------------------------------------

    private PlayerShearEntityEvent shearEvent(boolean sneaking) {
        when(mockPlayer.isSneaking()).thenReturn(sneaking);
        PlayerShearEntityEvent e = mock(PlayerShearEntityEvent.class);
        when(e.getEntity()).thenReturn(cube);
        when(e.getPlayer()).thenReturn(mockPlayer);
        return e;
    }

    @Test
    void testShearStickyEjectsStashAndKeepsArchetype() {
        when(island.isAllowed(any(User.class), any())).thenReturn(true);
        data.setCubeArchetype("sticky");
        PlayerShearEntityEvent e = shearEvent(false);
        listener.onShear(e);
        // Vanilla shear cancelled, stash ejected, archetype kept
        verify(e).setCancelled(true);
        verify(cubeManager).ejectStash(island, location);
        assertEquals("sticky", data.getCubeArchetype());
    }

    @Test
    void testSneakShearResetsArchetype() {
        when(island.isAllowed(any(User.class), any())).thenReturn(true);
        data.setCubeArchetype("sticky");
        PlayerShearEntityEvent e = shearEvent(true);
        listener.onShear(e);
        // Vanilla shear proceeds, archetype cleared, stash ejected anyway
        verify(e, never()).setCancelled(true);
        verify(cubeManager).ejectStash(island, location);
        assertEquals("", data.getCubeArchetype());
    }

    @Test
    void testShearNonStickyResets() {
        when(island.isAllowed(any(User.class), any())).thenReturn(true);
        data.setCubeArchetype("hot");
        data.setJackpotArmed(true);
        PlayerShearEntityEvent e = shearEvent(false);
        listener.onShear(e);
        verify(e, never()).setCancelled(true);
        assertEquals("", data.getCubeArchetype());
        assertFalse(data.isJackpotArmed());
    }

    @Test
    void testShearDeniedForVisitor() {
        data.setCubeArchetype("sticky");
        PlayerShearEntityEvent e = shearEvent(false);
        listener.onShear(e);
        verify(e).setCancelled(true);
        assertEquals("sticky", data.getCubeArchetype());
        verify(cubeManager, never()).ejectStash(any(), any());
    }
}
