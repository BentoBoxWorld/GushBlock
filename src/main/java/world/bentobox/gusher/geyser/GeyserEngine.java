package world.bentobox.gusher.geyser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.PotentSulfur;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.eclipse.jdt.annotation.NonNull;

import net.kyori.adventure.text.Component;
import world.bentobox.bentobox.api.events.island.IslandDeletedEvent;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.gusher.Gusher;
import world.bentobox.gusher.dataobjects.GusherIslandData;
import world.bentobox.gusher.events.GeyserEruptEvent;
import world.bentobox.gusher.events.GeyserEruptedEvent;
import world.bentobox.gusher.util.GusherPdc;

/**
 * The geyser engine (spec §3): a single global 1-second task drives a small
 * state machine per island. Only islands with players present tick (unless
 * {@code offline-eruptions} is on), so empty islands are dormant.
 *
 * @author tastybento
 */
public class GeyserEngine implements Listener {

    /** Seconds of quiet after an eruption before the next interval is rolled. */
    private static final int COOLDOWN_SECONDS = 3;

    /**
     * M1 hardcoded loot table. Replaced by phase YAML tables in M2.
     * weight, material, min-max amount.
     */
    private record LootEntry(Material material, int weight, int min, int max) {
    }

    private static final List<LootEntry> LOOT_TABLE = List.of(
            new LootEntry(Material.SULFUR, 25, 1, 2),
            new LootEntry(Material.COBBLESTONE, 20, 1, 3),
            new LootEntry(Material.IRON_ORE, 12, 1, 2),
            new LootEntry(Material.OAK_LOG, 12, 1, 3),
            new LootEntry(Material.COAL, 10, 1, 3),
            new LootEntry(Material.CINNABAR, 8, 1, 2),
            new LootEntry(Material.KELP, 5, 1, 2),
            new LootEntry(Material.BONE_MEAL, 4, 1, 4),
            new LootEntry(Material.IRON_INGOT, 3, 1, 1),
            new LootEntry(Material.DIAMOND, 1, 1, 1));

    private static final int TOTAL_WEIGHT = LOOT_TABLE.stream().mapToInt(LootEntry::weight).sum();

    /** M1 loot count roll range; phase-dependent from M2. */
    private static final int LOOT_COUNT_MIN = 4;
    private static final int LOOT_COUNT_MAX = 8;

    private static final Random RAND = new Random();

    private final Gusher addon;

    /**
     * Per-island transient geyser state, keyed by island id.
     */
    private final Map<String, GeyserStatus> statuses = new HashMap<>();

    private BukkitTask task;

    public GeyserEngine(Gusher addon) {
        this.addon = addon;
    }

    /**
     * Start the global 1s tick.
     */
    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(addon.getPlugin(), this::tick, 20L, 20L);
        addon.getDebug().log("GeyserEngine started");
    }

    /**
     * Stop the global tick.
     */
    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /**
     * One engine tick (1s): find active islands and advance their machines.
     */
    void tick() {
        World world = addon.getOverWorld();
        if (world == null) {
            return;
        }
        Set<Island> active = new HashSet<>();
        if (addon.getSettings().isOfflineEruptions()) {
            active.addAll(addon.getIslands().getIslands(world));
        } else {
            // Islands are active only when a member or visitor is on them
            for (Player player : world.getPlayers()) {
                addon.getIslands().getIslandAt(player.getLocation()).ifPresent(active::add);
            }
        }
        active.forEach(this::tickIsland);
    }

    /**
     * Advance one island's geyser state machine by one second.
     *
     * @param island the island
     */
    void tickIsland(@NonNull Island island) {
        GeyserStatus status = statuses.computeIfAbsent(island.getUniqueId(), id -> newStatus(island));
        // (Re-)locate the geyser if needed; islands with no geyser stay silent
        if (status.getGeyserBase() == null) {
            status.setGeyserBase(addon.getCubeManager().findGeyserBase(island));
            if (status.getGeyserBase() == null) {
                return;
            }
        }
        // Keep the cube on the island (and respawn it if lost)
        addon.getCubeManager().tetherCube(island, status.getGeyserBase());
        switch (status.getState()) {
        case IDLE -> {
            if (status.countDown() <= 0) {
                status.setState(GeyserState.TELEGRAPH, addon.getSettings().getTelegraphSeconds());
                addon.getDebug().log(() -> "Geyser " + island.getUniqueId() + " IDLE -> TELEGRAPH");
            }
        }
        case TELEGRAPH -> {
            telegraphEffects(island, status);
            if (status.countDown() <= 0) {
                erupt(island, status);
            }
        }
        case ERUPTING -> {
            eruptingEffects(status);
            if (status.countDown() <= 0) {
                setGeyserBlockState(status.getGeyserBase(), PotentSulfur.State.DORMANT);
                status.setState(GeyserState.COOLDOWN, COOLDOWN_SECONDS);
                addon.getDebug().log(() -> "Geyser " + island.getUniqueId() + " ERUPTING -> COOLDOWN");
            }
        }
        case COOLDOWN -> {
            if (status.countDown() <= 0) {
                scheduleNext(island, status);
            }
        }
        }
    }

    /**
     * Create a fresh status for an island, scheduled for a random eruption.
     *
     * @param island the island
     * @return new status
     */
    private GeyserStatus newStatus(Island island) {
        GeyserStatus status = new GeyserStatus();
        status.setGeyserBase(addon.getCubeManager().findGeyserBase(island));
        scheduleNext(island, status);
        return status;
    }

    /**
     * Enter IDLE with a fresh random interval (spec §3.1). The telegraph
     * duration is part of the interval so total time between eruptions stays
     * within [interval-min, interval-max].
     *
     * @param island the island
     * @param status the island's status
     */
    private void scheduleNext(Island island, GeyserStatus status) {
        int min = addon.getSettings().getIntervalMin();
        int max = Math.max(min, addon.getSettings().getIntervalMax());
        int interval = min + RAND.nextInt(max - min + 1);
        int idleSeconds = Math.max(1, interval - addon.getSettings().getTelegraphSeconds());
        status.setState(GeyserState.IDLE, idleSeconds);
        addon.getDebug().log(() -> "Geyser " + island.getUniqueId() + " -> IDLE, next eruption in ~" + interval + "s");
    }

    // ---------------------------------------------------------------------
    // Telegraph
    // ---------------------------------------------------------------------

    /**
     * Per-second rumble: rising bubble pops, smoke from the pool, actionbar
     * countdown for players on the island (spec §3.2).
     */
    private void telegraphEffects(Island island, GeyserStatus status) {
        Location base = status.getGeyserBase();
        World world = base.getWorld();
        Location top = poolTop(base);
        int total = Math.max(1, addon.getSettings().getTelegraphSeconds());
        int remaining = Math.max(0, status.getCounter());
        // Pitch ramps low -> high as the eruption approaches
        float pitch = 0.5f + 1.5f * (1.0f - (float) remaining / total);
        world.playSound(top, Sound.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, 1.0f, pitch);
        world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, top, 5, 0.2, 0.4, 0.2, 0.01);
        world.spawnParticle(Particle.BUBBLE_POP, top, 10, 0.3, 0.3, 0.3, 0.0);
        // Actionbar countdown
        for (Player player : island.getPlayersOnIsland()) {
            player.sendActionBar(Component.text(actionbarText(player, remaining)));
        }
    }

    /**
     * Localized actionbar countdown text.
     */
    private String actionbarText(Player player, int remaining) {
        return User.getInstance(player)
                .getTranslation("gusher.geyser.telegraph-countdown", "[number]", String.valueOf(remaining));
    }

    // ---------------------------------------------------------------------
    // Eruption
    // ---------------------------------------------------------------------

    /**
     * Fire the eruption (spec §3.3): cancellable pre-event, vanilla visual
     * state, entity impulse, loot launch, sounds, post-event, count++.
     */
    private void erupt(Island island, GeyserStatus status) {
        Location base = status.getGeyserBase();
        // Pre-event - cancellable by other addons
        GeyserEruptEvent pre = new GeyserEruptEvent(island, base);
        Bukkit.getPluginManager().callEvent(pre);
        if (pre.isCancelled()) {
            addon.getDebug().log(() -> "Geyser " + island.getUniqueId() + " eruption cancelled by event");
            scheduleNext(island, status);
            return;
        }
        World world = base.getWorld();
        Location top = poolTop(base);

        // Vanilla visual eruption in sync with ours (Q3: watch debug log)
        setGeyserBlockState(base, PotentSulfur.State.ERUPTING);

        // Impulse on entities in the column
        launchEntities(base);

        // Sounds & burst particles
        world.playSound(top, Sound.BLOCK_POTENT_SULFUR_GEYSER_ERUPTION, 2.0f, 1.0f);
        world.spawnParticle(Particle.GEYSER_POOF, top, 1, new Particle.GeyserBase(2, 1.5f));
        world.spawnParticle(Particle.SPLASH, top, 60, 0.4, 0.6, 0.4, 0.2);

        // Loot
        List<Item> loot = spawnLoot(island, top);

        // Count the eruption and persist
        GusherIslandData data = addon.getIslandData(island);
        long count = data.incrementEruptionCount();
        addon.getIslandDataManager().save(island);

        // Post-event
        Bukkit.getPluginManager().callEvent(new GeyserEruptedEvent(island, base, loot, count));

        status.setState(GeyserState.ERUPTING, addon.getSettings().getEruptingSeconds());
        addon.getDebug().log(() -> "Geyser " + island.getUniqueId() + " ERUPTED: " + loot.size()
                + " loot items, eruption #" + count);
    }

    /**
     * Continuous plume while in the ERUPTING state.
     */
    private void eruptingEffects(GeyserStatus status) {
        Location base = status.getGeyserBase();
        World world = base.getWorld();
        Location top = poolTop(base);
        world.spawnParticle(Particle.GEYSER_PLUME, top, 1, new Particle.Geyser(2));
        world.spawnParticle(Particle.CLOUD, top, 20, 0.3, 1.0, 0.3, 0.05);
        world.playSound(top, Sound.BLOCK_POTENT_SULFUR_GEYSER_ERUPTION_ACTIVE, 1.5f, 1.0f);
    }

    /**
     * Apply the upward impulse to every entity whose bounding box intersects
     * the geyser column (pool plus {@code column-height} blocks above).
     *
     * @param base the geyser's potent sulfur block location
     */
    void launchEntities(Location base) {
        World world = base.getWorld();
        double launch = addon.getSettings().getLaunchVelocity();
        BoundingBox column = new BoundingBox(
                base.getBlockX() - 0.5, base.getBlockY(), base.getBlockZ() - 0.5,
                base.getBlockX() + 1.5, base.getBlockY() + 3.0 + addon.getSettings().getColumnHeight(),
                base.getBlockZ() + 1.5);
        for (Entity entity : world.getNearbyEntities(column)) {
            // The island's cube goes straight up only - launching it sideways
            // flings it into the void (the tether would fetch it back, but the
            // straight ride up and down is the better spectacle anyway)
            boolean isCube = addon.getCubeManager().isBoundCube(entity);
            Vector velocity = entity.getVelocity();
            entity.setVelocity(new Vector(isCube ? 0 : velocity.getX(), launch, isCube ? 0 : velocity.getZ()));
            addon.getDebug().log(() -> "Launched " + entity.getType() + " " + entity.getUniqueId());
        }
    }

    /**
     * Roll and launch loot items from the column top (spec §3.3). Items are
     * PDC-tagged with {@code gusher:loot} and the island id for the M4 catch
     * mechanic and Q5 void-cleanup verification.
     *
     * @param island the island
     * @param top the launch location (above the pool)
     * @return the spawned item entities
     */
    List<Item> spawnLoot(Island island, Location top) {
        World world = top.getWorld();
        int count = LOOT_COUNT_MIN + RAND.nextInt(LOOT_COUNT_MAX - LOOT_COUNT_MIN + 1);
        List<Item> loot = new ArrayList<>(count);
        double spread = addon.getSettings().getLootSpread();
        double vMin = addon.getSettings().getLootVelocityMin();
        double vMax = addon.getSettings().getLootVelocityMax();
        for (int i = 0; i < count; i++) {
            ItemStack stack = rollLoot();
            Item item = world.dropItem(top, stack);
            item.setVelocity(new Vector(
                    (RAND.nextDouble() - 0.5) * 2 * spread,
                    vMin + RAND.nextDouble() * (vMax - vMin),
                    (RAND.nextDouble() - 0.5) * 2 * spread));
            item.getPersistentDataContainer().set(GusherPdc.LOOT, PersistentDataType.BYTE, (byte) 1);
            item.getPersistentDataContainer().set(GusherPdc.LOOT_ISLAND, PersistentDataType.STRING,
                    island.getUniqueId());
            loot.add(item);
        }
        return loot;
    }

    /**
     * Weighted roll from the M1 table.
     *
     * @return a loot item stack
     */
    ItemStack rollLoot() {
        int roll = RAND.nextInt(TOTAL_WEIGHT);
        for (LootEntry entry : LOOT_TABLE) {
            roll -= entry.weight();
            if (roll < 0) {
                int amount = entry.min() + RAND.nextInt(entry.max() - entry.min() + 1);
                return new ItemStack(entry.material(), amount);
            }
        }
        // Unreachable, but keep the compiler happy
        return new ItemStack(Material.SULFUR);
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    /**
     * @param base the potent sulfur block location
     * @return centre of the block just above the pool's top water block
     */
    private Location poolTop(Location base) {
        return base.clone().add(0.5, 3.0, 0.5);
    }

    /**
     * Set the geyser block's vanilla state, logging the transition (Q3).
     *
     * @param base the potent sulfur block location
     * @param newState the state to set
     */
    private void setGeyserBlockState(Location base, PotentSulfur.State newState) {
        Block block = base.getBlock();
        BlockData blockData = block.getBlockData();
        if (blockData instanceof PotentSulfur ps) {
            ps.setPotentSulfurState(newState);
            block.setBlockData(ps, false);
            addon.getDebug().log(() -> "Geyser block at " + base.toVector() + " -> " + newState);
        } else {
            addon.getDebug().log(() -> "Geyser block at " + base.toVector() + " is " + block.getType()
                    + ", not potent sulfur - visual state not set");
        }
    }

    /**
     * Peek at an island's geyser status (for status command/placeholders).
     *
     * @param island the island
     * @return the status, or null if the island has never ticked
     */
    public GeyserStatus getStatus(@NonNull Island island) {
        return statuses.get(island.getUniqueId());
    }

    /**
     * Drop state for deleted islands.
     *
     * @param e the event
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onIslandDeleted(IslandDeletedEvent e) {
        statuses.remove(e.getIsland().getUniqueId());
        addon.getIslandDataManager().delete(e.getIsland().getUniqueId());
    }
}
