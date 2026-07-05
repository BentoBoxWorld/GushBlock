package world.bentobox.gusher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import world.bentobox.bentobox.Settings;
import world.bentobox.bentobox.api.addons.Addon.State;
import world.bentobox.bentobox.api.addons.AddonDescription;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.AbstractDatabaseHandler;
import world.bentobox.bentobox.database.DatabaseSetup;
import world.bentobox.bentobox.database.DatabaseSetup.DatabaseType;
import world.bentobox.bentobox.managers.AddonsManager;
import world.bentobox.bentobox.managers.CommandsManager;
import world.bentobox.bentobox.managers.FlagsManager;
import world.bentobox.gusher.dataobjects.GusherIslandData;

/**
 * Tests the Gusher addon lifecycle.
 *
 * @author tastybento
 */
class GusherTest extends CommonTestSetup {

    @Mock
    private User user;

    private Gusher addon;
    @Mock
    private FlagsManager flagsManager;
    @Mock
    private Settings pluginSettings;

    private MockedStatic<DatabaseSetup> mockDb;

    @Override
    @AfterEach
    public void tearDown() throws Exception {
        mockDb.closeOnDemand();
        super.tearDown();
        deleteAll(new File("database"));
        deleteAll(new File("database_backup"));
        new File("config.yml").delete();
        new File("addon.jar").delete();
        deleteAll(new File("addons"));
        deleteAll(new File("phases"));
    }

    @SuppressWarnings("unchecked")
    @Override
    @BeforeEach
    public void setUp() throws Exception {
        super.setUp();
        // Database
        AbstractDatabaseHandler<Object> h = mock(AbstractDatabaseHandler.class);
        mockDb = Mockito.mockStatic(DatabaseSetup.class);
        DatabaseSetup dbSetup = mock(DatabaseSetup.class);
        mockDb.when(DatabaseSetup::getDatabase).thenReturn(dbSetup);
        when(dbSetup.getHandler(any())).thenReturn(h);
        when(h.saveObject(any())).thenReturn(CompletableFuture.completedFuture(true));

        // The database type has to be created one line before the thenReturn() to work!
        DatabaseType value = DatabaseType.JSON;
        when(plugin.getSettings()).thenReturn(pluginSettings);
        when(pluginSettings.getDatabaseType()).thenReturn(value);

        // Command manager
        CommandsManager cm = mock(CommandsManager.class);
        when(plugin.getCommandsManager()).thenReturn(cm);

        // Player
        when(user.isOp()).thenReturn(false);
        UUID userUuid = UUID.randomUUID();
        when(user.getUniqueId()).thenReturn(userUuid);
        when(user.getPlayer()).thenReturn(mockPlayer);
        when(user.getName()).thenReturn("tastybento");
        User.setPlugin(plugin);

        // Player has island to begin with
        when(im.getIsland(any(), any(UUID.class))).thenReturn(island);

        // Create the addon with a temporary jar containing config.yml and the phase files
        addon = new Gusher();
        File jFile = new File("addon.jar");
        try (JarOutputStream tempJarOutputStream = new JarOutputStream(new FileOutputStream(jFile))) {
            Path fromPath = Paths.get("src/main/resources/config.yml");
            Path path = Paths.get("config.yml");
            Files.copy(fromPath, path);
            add(path, tempJarOutputStream);
            // Phase files (loaded by PhasesManager on enable)
            Path phasesDir = Paths.get("phases");
            Files.createDirectories(phasesDir);
            try (var stream = Files.list(Paths.get("src/main/resources/phases"))) {
                for (Path phase : stream.toList()) {
                    Path dest = phasesDir.resolve(phase.getFileName());
                    Files.copy(phase, dest);
                    add(dest, tempJarOutputStream);
                }
            }
        }

        File dataFolder = new File("addons/Gusher");
        addon.setDataFolder(dataFolder);
        addon.setFile(jFile);
        AddonDescription desc = new AddonDescription.Builder("bentobox", "gusher", "0.1.0").description("test")
                .authors("tastybento").build();
        addon.setDescription(desc);
        // Addons manager
        AddonsManager am = mock(AddonsManager.class);
        when(plugin.getAddonsManager()).thenReturn(am);

        // Flags manager
        when(plugin.getFlagsManager()).thenReturn(flagsManager);
        when(flagsManager.getFlags()).thenReturn(Collections.emptyList());
    }

    private void add(Path path, JarOutputStream tempJarOutputStream) throws IOException {
        try (FileInputStream fis = new FileInputStream(path.toFile())) {
            byte[] buffer = new byte[1024];
            int bytesRead = 0;
            JarEntry entry = new JarEntry(path.toString());
            tempJarOutputStream.putNextEntry(entry);
            while ((bytesRead = fis.read(buffer)) != -1) {
                tempJarOutputStream.write(buffer, 0, bytesRead);
            }
        }
    }

    /**
     * Test method for {@link Gusher#onLoad()}.
     */
    @Test
    void testOnLoad() {
        addon.onLoad();
        // Check that config.yml file has been saved
        File check = new File("addons/Gusher", "config.yml");
        assertTrue(check.exists());
        assertTrue(addon.getPlayerCommand().isPresent());
        assertTrue(addon.getAdminCommand().isPresent());
    }

    /**
     * Test method for {@link Gusher#onEnable()}.
     */
    @Test
    void testOnEnable() {
        testOnLoad();
        addon.setState(State.ENABLED);
        addon.onEnable();
        assertNotEquals(State.DISABLED, addon.getState());
        assertNotNull(addon.getCubeManager());
        assertNotNull(addon.getIslandDataManager());
        assertNotNull(addon.getDebug());
    }

    /**
     * Test method for {@link Gusher#onReload()}.
     */
    @Test
    void testOnReload() {
        addon.onLoad();
        addon.onEnable();
        addon.onReload();
        File check = new File("addons/Gusher", "config.yml");
        assertTrue(check.exists());
    }

    /**
     * Test method for {@link Gusher#createWorlds()}. Nether and End are off by
     * default for Gusher, so only the overworld should be created.
     */
    @Test
    void testCreateWorlds() {
        addon.onLoad();
        addon.createWorlds();
        verify(plugin).log("[gusher] Creating Gusher world ...");
        verify(plugin, never()).log("[gusher] Creating Gusher's Nether...");
        verify(plugin, never()).log("[gusher] Creating Gusher's End World...");
    }

    /**
     * Test method for {@link Gusher#getSettings()}.
     */
    @Test
    void testGetSettings() {
        addon.onLoad();
        assertNotNull(addon.getSettings());
        assertEquals(addon.getSettings(), addon.getWorldSettings());
    }

    /**
     * Test method for {@link Gusher#getIslandData(world.bentobox.bentobox.database.objects.Island)}.
     */
    @Test
    void testGetIslandData() {
        addon.onLoad();
        addon.onEnable();
        GusherIslandData data = addon.getIslandData(island);
        assertNotNull(data);
        assertEquals(island.getUniqueId(), data.getUniqueId());
    }

    /**
     * Managers are null before enable.
     */
    @Test
    void testManagersNullBeforeEnable() {
        assertNull(addon.getCubeManager());
        assertNull(addon.getIslandDataManager());
    }
}
