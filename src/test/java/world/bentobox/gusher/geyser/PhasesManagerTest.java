package world.bentobox.gusher.geyser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;

import world.bentobox.gusher.CommonTestSetup;
import world.bentobox.gusher.Gusher;

/**
 * Tests phase file loading and threshold resolution.
 *
 * @author tastybento
 */
class PhasesManagerTest extends CommonTestSetup {

    @Mock
    private Gusher addon;

    @TempDir
    Path tempDir;

    private PhasesManager manager;

    @Override
    @BeforeEach
    public void setUp() throws Exception {
        super.setUp();
        when(addon.getDataFolder()).thenReturn(tempDir.toFile());
        File phasesDir = new File(tempDir.toFile(), "phases");
        phasesDir.mkdirs();
        write(phasesDir, "0_start.yml", """
                name: "Start"
                threshold: 0
                loot:
                  - {item: SULFUR, weight: 10}
                """);
        write(phasesDir, "1_mid.yml", """
                name: "Mid"
                threshold: 50
                loot:
                  - {item: IRON_ORE, weight: 10}
                """);
        write(phasesDir, "2_end.yml", """
                name: "End"
                threshold: 200
                loot:
                  - {item: DIAMOND, weight: 10}
                """);
        write(phasesDir, "broken.yml", "not: a phase");
        manager = new PhasesManager(addon);
    }

    private void write(File dir, String name, String content) throws Exception {
        Files.writeString(new File(dir, name).toPath(), content);
    }

    @Override
    @AfterEach
    public void tearDown() throws Exception {
        super.tearDown();
    }

    @Test
    void testLoadSkipsBroken() {
        assertTrue(manager.load());
        assertEquals(3, manager.getPhases().size());
    }

    @Test
    void testPhasesSortedByThreshold() {
        manager.load();
        assertEquals("Start", manager.getPhases().get(0).getName());
        assertEquals("Mid", manager.getPhases().get(1).getName());
        assertEquals("End", manager.getPhases().get(2).getName());
    }

    @Test
    void testGetPhaseByCount() {
        manager.load();
        assertEquals("Start", manager.getPhase(0).getName());
        assertEquals("Start", manager.getPhase(49).getName());
        assertEquals("Mid", manager.getPhase(50).getName());
        assertEquals("Mid", manager.getPhase(199).getName());
        assertEquals("End", manager.getPhase(200).getName());
        assertEquals("End", manager.getPhase(999999).getName());
    }

    @Test
    void testGetPhaseIndex() {
        manager.load();
        assertEquals(0, manager.getPhaseIndex(0));
        assertEquals(0, manager.getPhaseIndex(49));
        assertEquals(1, manager.getPhaseIndex(50));
        assertEquals(2, manager.getPhaseIndex(200));
    }
}
