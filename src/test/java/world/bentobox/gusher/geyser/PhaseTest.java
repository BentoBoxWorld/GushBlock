package world.bentobox.gusher.geyser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Random;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import world.bentobox.gusher.CommonTestSetup;

/**
 * Tests Phase YAML parsing and the weighted roll with channels and bias.
 *
 * @author tastybento
 */
class PhaseTest extends CommonTestSetup {

    private static final String YAML = """
            name: "Test Geyser"
            threshold: 150
            loot-count:
              min: 5
              max: 9
            hazards:
              gas:
                chance: 0.20
                duration-ticks: 140
                effects:
                  - NAUSEA:200:0
              plume-mob:
                chance: 0.10
                mobs:
                  - MAGMA_CUBE
                  - DROWNED
              spikes:
                chance: 0.15
                max: 2
            loot:
              - {item: IRON_ORE, weight: 30, channel: mineral}
              - {item: OAK_LOG, weight: 30, channel: forestry, amount: {min: 1, max: 3}}
              - {item: DIAMOND, weight: 2, channel: gems}
              - {item: SULFUR, weight: 25}
              - {item: NOT_A_REAL_ITEM, weight: 10}
              - {command: "say %player% hi", weight: 1}
            """;

    private Phase phase;
    private final Random random = new Random(42);

    @Override
    @BeforeEach
    public void setUp() throws Exception {
        super.setUp();
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(YAML);
        phase = Phase.parse(config);
    }

    @Test
    void testParseBasics() {
        assertNotNull(phase);
        assertEquals("Test Geyser", phase.getName());
        assertEquals(150, phase.getThreshold());
        // 5 valid entries (bad material skipped)
        assertEquals(5, phase.getLoot().size());
    }

    @Test
    void testParseHazards() {
        Hazards hazards = phase.getHazards();
        assertEquals(0.20, hazards.gasChance(), 0.0001);
        assertEquals(140, hazards.gasDuration());
        assertEquals(1, hazards.gasEffects().size());
        assertEquals(200, hazards.gasEffects().get(0).getDuration());
        assertEquals(0.10, hazards.plumeMobChance(), 0.0001);
        assertEquals(2, hazards.plumeMobs().size());
        assertTrue(hazards.plumeMobs().contains(EntityType.MAGMA_CUBE));
        assertEquals(0.15, hazards.spikesChance(), 0.0001);
        assertEquals(2, hazards.spikesMax());
    }

    @Test
    void testParseInvalidReturnsNull() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("some: thing");
        assertNull(Phase.parse(config));
    }

    @Test
    void testRollLootCountInRange() {
        for (int i = 0; i < 200; i++) {
            int count = phase.rollLootCount(random);
            assertTrue(count >= 5 && count <= 9, "count " + count);
        }
    }

    @Test
    void testRollNeverNullAndCommandsPossible() {
        boolean sawCommand = false;
        for (int i = 0; i < 2000; i++) {
            LootEntry entry = phase.roll(random, null, 3.0, Map.of());
            assertNotNull(entry);
            sawCommand |= entry.isCommand();
        }
        assertTrue(sawCommand, "command entry never rolled in 2000 tries");
    }

    @Test
    void testChannelMultiplierBiasesRoll() {
        // With a huge multiplier on gems, DIAMOND (weight 2) should dominate
        int diamonds = 0;
        for (int i = 0; i < 1000; i++) {
            LootEntry entry = phase.roll(random, "gems", 1000.0, Map.of());
            if (entry.material() == Material.DIAMOND) {
                diamonds++;
            }
        }
        assertTrue(diamonds > 900, "expected gems channel to dominate, got " + diamonds + "/1000");
    }

    @Test
    void testSacrificeBiasBoostsChannel() {
        // 20 bias points on forestry -> multiplier 11 on OAK_LOG
        int logs = 0;
        for (int i = 0; i < 1000; i++) {
            LootEntry entry = phase.roll(random, null, 3.0, Map.of("forestry", 20));
            if (entry.material() == Material.OAK_LOG) {
                logs++;
            }
        }
        // OAK_LOG effective 330 of ~388 total - expect the large majority
        assertTrue(logs > 700, "expected forestry bias to dominate, got " + logs + "/1000");
    }

    @Test
    void testEffectiveWeight() {
        LootEntry mineral = phase.getLoot().get(0); // IRON_ORE weight 30 channel mineral
        assertEquals(30, phase.effectiveWeight(mineral, null, 3.0, Map.of(), java.util.Set.of()), 0.001);
        assertEquals(90, phase.effectiveWeight(mineral, "mineral", 3.0, Map.of(), java.util.Set.of()), 0.001);
        assertEquals(60, phase.effectiveWeight(mineral, null, 3.0, Map.of("mineral", 2), java.util.Set.of()), 0.001);
        LootEntry plain = phase.getLoot().get(3); // SULFUR no channel
        assertEquals(25, phase.effectiveWeight(plain, "mineral", 3.0, Map.of("mineral", 99), java.util.Set.of()), 0.001);
    }

    @Test
    void testLockedChannelHasZeroWeight() {
        LootEntry gems = phase.getLoot().get(2); // DIAMOND channel gems
        // Locked -> zero weight even with an active channel/bias
        assertEquals(0, phase.effectiveWeight(gems, "gems", 1000.0, Map.of("gems", 99),
                java.util.Set.of("gems")), 0.001);
        // Unlocked -> normal weight
        assertEquals(2, phase.effectiveWeight(gems, null, 3.0, Map.of(), java.util.Set.of()), 0.001);
    }

    @Test
    void testRollNeverReturnsLockedChannel() {
        // Lock gems: DIAMOND must never roll, even with a huge multiplier on it
        for (int i = 0; i < 3000; i++) {
            LootEntry entry = phase.roll(random, "gems", 1000.0, Map.of("gems", 99), java.util.Set.of("gems"));
            assertNotNull(entry);
            assertTrue(entry.channel() == null || !entry.channel().equals("gems"),
                    "rolled a locked gems entry: " + entry.material());
        }
    }

    @Test
    void testRollAllChannelsLockedFallsBackToChannellessEntries() {
        // Lock every channel present; only the channelless SULFUR entry survives
        java.util.Set<String> locked = java.util.Set.of("mineral", "forestry", "gems");
        for (int i = 0; i < 500; i++) {
            LootEntry entry = phase.roll(random, null, 3.0, Map.of(), locked);
            assertNotNull(entry);
            assertTrue(entry.channel() == null, "expected only channelless entries, got " + entry.channel());
        }
    }

    @Test
    void testLootEntryAmounts() {
        LootEntry logs = phase.getLoot().get(1); // OAK_LOG amount 1-3
        for (int i = 0; i < 100; i++) {
            int amount = logs.toItemStack(random).getAmount();
            assertTrue(amount >= 1 && amount <= 3, "amount " + amount);
        }
    }
}
