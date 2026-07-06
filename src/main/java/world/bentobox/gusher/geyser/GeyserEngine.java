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
import world.bentobox.gusher.events.GusherPhaseEvent;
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

    private static final Random RAND = new Random();

    private final Gusher addon;

    /**
     * Per-island transient geyser state, keyed by island id.
     */
    private final Map<String, GeyserStatus> statuses = new HashMap<>();

    private BukkitTask task;

    /** Rolls the per-eruption hazards. */
    private final HazardRoller hazardRoller;

    /** Consumes items thrown into the pool. */
    private final SacrificeTracker sacrificeTracker;

    public GeyserEngine(Gusher addon) {
        this.addon = addon;
        this.hazardRoller = new HazardRoller(addon);
        this.sacrificeTracker = new SacrificeTracker(addon);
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
        // Consume sacrifices thrown into the pool
        sacrificeTracker.check(island, status.getGeyserBase());
        // Sticky cube absorbs nearby landed loot (spec §4.3)
        addon.getCubeManager().collectSticky(island);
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
                // Quieten the vanilla geyser FIRST: while the block is
                // ERUPTING, vanilla launches anything in the column sky-high
                // and loot drifts far past the platform into the void
                // (playtest bug: "eruptions happen but no loot").
                setGeyserBlockState(status.getGeyserBase(), PotentSulfur.State.DORMANT);
                payOutLoot(island, status);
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
        GusherIslandData data = addon.getIslandData(island);
        Phase phase = addon.getPhasesManager().getPhase(data.getEruptionCount());

        // Vanilla visual eruption in sync with ours (Q3: watch debug log)
        setGeyserBlockState(base, PotentSulfur.State.ERUPTING);

        // Impulse on entities in the column
        launchEntities(base);

        // Sounds & burst particles
        world.playSound(top, Sound.BLOCK_POTENT_SULFUR_GEYSER_ERUPTION, 2.0f, 1.0f);
        world.spawnParticle(Particle.GEYSER_POOF, top, 1, new Particle.GeyserBase(2, 1.5f));
        world.spawnParticle(Particle.SPLASH, top, 60, 0.4, 0.6, 0.4, 0.2);

        // Loot pays out when the plume settles (see payOutLoot) so the
        // vanilla eruption cannot fling it into the void
        status.setPendingLootPhase(phase);

        // Hazards (spec §3.3)
        hazardRoller.roll(island, phase.getHazards(), base);

        // Count the eruption and persist
        long count = data.incrementEruptionCount();

        // Phase advance check (spec §5)
        int newIndex = addon.getPhasesManager().getPhaseIndex(count);
        if (newIndex != data.getPhaseIndex()) {
            int oldIndex = data.getPhaseIndex();
            data.setPhaseIndex(newIndex);
            Phase newPhase = addon.getPhasesManager().getPhases().get(newIndex);
            celebratePhase(island, base, newPhase);
            Bukkit.getPluginManager().callEvent(
                    new GusherPhaseEvent(island, base, oldIndex, newIndex, newPhase.getName(), count));
        }
        addon.getIslandDataManager().save(island);

        status.setState(GeyserState.ERUPTING, addon.getSettings().getEruptingSeconds());
        String phaseName = phase.getName();
        addon.getDebug().log(() -> "Geyser " + island.getUniqueId() + " ERUPTED (phase " + phaseName
                + "), eruption #" + count + " - loot pays out when the plume settles");
    }

    /**
     * The plume has settled (block back to DORMANT): launch the loot with our
     * controlled velocities and fire the post-event. Doing this after the
     * vanilla eruption ends is what keeps loot on the island.
     */
    private void payOutLoot(Island island, GeyserStatus status) {
        Phase phase = status.getPendingLootPhase();
        if (phase == null) {
            return;
        }
        status.setPendingLootPhase(null);
        Location base = status.getGeyserBase();
        GusherIslandData data = addon.getIslandData(island);
        List<Item> loot = spawnLoot(island, poolTop(base), phase, data);

        // Bias was for this eruption only (spec §5)
        if (!data.getPendingBias().isEmpty()) {
            addon.getDebug().log(() -> "Bias consumed on island " + island.getUniqueId() + ": "
                    + data.getPendingBias());
            data.getPendingBias().clear();
            addon.getIslandDataManager().save(island);
        }

        Bukkit.getPluginManager().callEvent(
                new GeyserEruptedEvent(island, base, loot, data.getEruptionCount()));
        addon.getDebug().log(() -> "Geyser " + island.getUniqueId() + " paid out " + loot.size() + " loot items");
    }

    /**
     * Island-wide phase-up celebration (spec §5): big effect, message.
     * Blueprint stamping is deliberately not implemented (config-gated,
     * default off, invasive - see spec).
     */
    private void celebratePhase(Island island, Location base, Phase newPhase) {
        World world = base.getWorld();
        Location top = poolTop(base);
        world.playSound(top, Sound.UI_TOAST_CHALLENGE_COMPLETE, 2.0f, 1.0f);
        world.spawnParticle(Particle.FIREWORK, top, 120, 3.0, 2.0, 3.0, 0.08);
        for (Player player : island.getPlayersOnIsland()) {
            User.getInstance(player).sendMessage("gusher.phase.advanced", "[name]", newPhase.getName());
        }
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
            // Loot items are never impulsed - double-launching flings them off
            // the island
            if (entity.getPersistentDataContainer().has(GusherPdc.LOOT, PersistentDataType.BYTE)) {
                continue;
            }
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
     * mechanic and Q5 void-cleanup verification. Command rewards execute for
     * a random player on the island.
     *
     * @param island the island
     * @param top the launch location (above the pool)
     * @param phase the island's active phase
     * @param data the island's data (channel bias)
     * @return the spawned item entities
     */
    List<Item> spawnLoot(Island island, Location top, Phase phase, GusherIslandData data) {
        World world = top.getWorld();
        int count = phase.rollLootCount(RAND);
        String activeChannel = addon.getCubeManager().getActiveChannel(island);
        double channelMultiplier = addon.getSettings().getChannelWeightMultiplier();
        java.util.Set<String> locked = data.getLockedChannels();
        // Jackpot Mode (spec §4.4): multiplied loot count, ≥1 top-rarity item
        boolean jackpot = data.isJackpotArmed();
        if (jackpot) {
            count *= Math.max(1, addon.getSettings().getJackpotMultiplier());
        }
        // fast_sliding: loot launches 25% faster - harder catches (spec §4.3)
        double vMult = addon.getCubeManager().getArchetype(island).getLootVelocityMultiplier();
        List<Item> loot = new ArrayList<>(count);
        double spread = addon.getSettings().getLootSpread();
        double vMin = addon.getSettings().getLootVelocityMin();
        double vMax = addon.getSettings().getLootVelocityMax();
        for (int i = 0; i < count; i++) {
            LootEntry entry;
            if (jackpot && i == 0) {
                // Guaranteed top-rarity: the lowest-weight unlocked item entry
                entry = phase.getLoot().stream()
                        .filter(le -> !le.isCommand() && !locked.contains(le.channel()))
                        .min(java.util.Comparator.comparingInt(LootEntry::weight)).orElse(null);
            } else {
                entry = phase.roll(RAND, activeChannel, channelMultiplier, data.getPendingBias(), locked);
            }
            if (entry == null) {
                continue;
            }
            if (entry.isCommand()) {
                executeReward(island, entry);
                continue;
            }
            Item item = world.dropItem(top, entry.toItemStack(RAND));
            // Radial launch: guaranteed outward motion so loot clears the
            // pool and rains onto the platform instead of falling back in
            double angle = RAND.nextDouble() * 2 * Math.PI;
            double horizontal = (0.3 + RAND.nextDouble() * 0.7) * spread * vMult;
            item.setVelocity(new Vector(
                    Math.cos(angle) * horizontal,
                    (vMin + RAND.nextDouble() * (vMax - vMin)) * vMult,
                    Math.sin(angle) * horizontal));
            item.getPersistentDataContainer().set(GusherPdc.LOOT, PersistentDataType.BYTE, (byte) 1);
            item.getPersistentDataContainer().set(GusherPdc.LOOT_ISLAND, PersistentDataType.STRING,
                    island.getUniqueId());
            loot.add(item);
        }
        if (jackpot) {
            // The gamble resolves: disarm, eject the TNT, start the cooldown
            data.setJackpotArmed(false);
            data.setJackpotCooldownUntil(System.currentTimeMillis()
                    + addon.getSettings().getJackpotCooldownMinutes() * 60_000L);
            addon.getCubeManager().ejectTnt(island);
            for (Player player : island.getPlayersOnIsland()) {
                User.getInstance(player).sendMessage("gusher.cube.jackpot-hit");
            }
            addon.getDebug().log(() -> "JACKPOT eruption on island " + island.getUniqueId() + ": " + loot.size()
                    + " items");
        }
        return loot;
    }

    /**
     * Execute a command reward for a random player on the island
     * (AOneBlock-style, %player% substitution).
     */
    private void executeReward(Island island, LootEntry entry) {
        List<Player> players = island.getPlayersOnIsland();
        if (players.isEmpty()) {
            return;
        }
        Player player = players.get(RAND.nextInt(players.size()));
        String command = entry.command().replace("%player%", player.getName());
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        addon.getDebug().log(() -> "Command reward on island " + island.getUniqueId() + ": " + command);
    }

    /**
     * Seconds until the island's next eruption starts, for status command and
     * placeholders. 0 while erupting.
     *
     * @param island the island
     * @return seconds, or -1 if the island has never ticked
     */
    public int getSecondsUntilEruption(Island island) {
        GeyserStatus status = getStatus(island);
        if (status == null) {
            return -1;
        }
        return switch (status.getState()) {
        case IDLE -> status.getCounter() + addon.getSettings().getTelegraphSeconds();
        case TELEGRAPH -> status.getCounter();
        case ERUPTING, COOLDOWN -> 0;
        };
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
     * Force an eruption on an island right now (admin command). Creates the
     * status if the island has never ticked.
     *
     * @param island the island
     * @return true if the eruption fired, false if no geyser was found
     */
    public boolean forceErupt(Island island) {
        GeyserStatus status = statuses.computeIfAbsent(island.getUniqueId(), id -> newStatus(island));
        if (status.getGeyserBase() == null) {
            status.setGeyserBase(addon.getCubeManager().findGeyserBase(island));
            if (status.getGeyserBase() == null) {
                return false;
            }
        }
        addon.getDebug().log(() -> "Force-erupting island " + island.getUniqueId());
        erupt(island, status);
        return true;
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
     * Drop state for deleted islands. BentoBox builds the DELETED event with
     * only an {@link world.bentobox.bentobox.database.objects.IslandDeletion}
     * payload - {@code getIsland()} is null and the payload does not carry
     * the island id - so when the island is absent, prune any status whose
     * geyser lies inside the deleted area instead.
     *
     * @param e the event
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onIslandDeleted(IslandDeletedEvent e) {
        if (e.getIsland() != null) {
            statuses.remove(e.getIsland().getUniqueId());
            addon.getIslandDataManager().delete(e.getIsland().getUniqueId());
            return;
        }
        if (e.getDeletedIslandInfo() == null || e.getDeletedIslandInfo().getLocation() == null) {
            return;
        }
        World world = e.getDeletedIslandInfo().getWorld();
        statuses.entrySet().removeIf(entry -> {
            Location base = entry.getValue().getGeyserBase();
            boolean inside = base != null && base.getWorld().equals(world)
                    && base.getBlockX() >= e.getDeletedIslandInfo().getMinX()
                    && base.getBlockX() <= e.getDeletedIslandInfo().getMaxX()
                    && base.getBlockZ() >= e.getDeletedIslandInfo().getMinZ()
                    && base.getBlockZ() <= e.getDeletedIslandInfo().getMaxZ();
            if (inside) {
                addon.getDebug().log(() -> "Pruned geyser status for deleted island " + entry.getKey());
            }
            return inside;
        });
    }
}
