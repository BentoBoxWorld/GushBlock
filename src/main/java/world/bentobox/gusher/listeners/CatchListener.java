package world.bentobox.gusher.listeners;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.scheduler.BukkitTask;

import net.kyori.adventure.text.Component;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.gusher.Gusher;
import world.bentobox.gusher.geyser.LootEntry;
import world.bentobox.gusher.geyser.Phase;
import world.bentobox.gusher.events.GeyserEruptedEvent;

/**
 * Catch streaks (spec §3.4). Eruption loot is tracked from
 * {@link GeyserEruptedEvent}; a pickup while airborne or within
 * {@code catch-window-ticks} of first ground contact counts as a catch.
 * Consecutive catches build a per-player streak granting a growing chance of
 * a bonus roll; a tracked item falling into the void resets the streaks of
 * everyone on that island. Streaks are transient (spec §6).
 *
 * @author tastybento
 */
public class CatchListener implements Listener {

    /** Bonus roll chance per streak point. */
    private static final double BONUS_CHANCE_PER_STREAK = 0.05;

    /** Bonus roll chance cap. */
    private static final double BONUS_CHANCE_CAP = 0.5;

    private static final Random RAND = new Random();

    /**
     * One tracked loot item.
     */
    private static class TrackedLoot {
        final String islandId;
        long landedAt; // epoch millis of first ground contact, 0 while airborne
        double lastY;

        TrackedLoot(String islandId, double y) {
            this.islandId = islandId;
            this.lastY = y;
        }
    }

    private final Gusher addon;

    /** Tracked airborne/fresh loot items by entity id. */
    private final Map<UUID, TrackedLoot> tracked = new HashMap<>();

    /** Per-player catch streaks (transient). */
    private final Map<UUID, Integer> streaks = new HashMap<>();

    private BukkitTask task;

    public CatchListener(Gusher addon) {
        this.addon = addon;
    }

    /**
     * Start the 1s tracking task.
     */
    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(addon.getPlugin(), this::tick, 20L, 20L);
    }

    /**
     * Stop the tracking task.
     */
    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /**
     * Track this eruption's loot.
     * @param e the event
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onErupted(GeyserEruptedEvent e) {
        for (Item item : e.getLoot()) {
            tracked.put(item.getUniqueId(), new TrackedLoot(e.getIsland().getUniqueId(), item.getLocation().getY()));
        }
        addon.getDebug().log(() -> "Tracking " + e.getLoot().size() + " loot items for catches on island "
                + e.getIsland().getUniqueId());
    }

    /**
     * Advance tracking: record landings, expire settled items, detect void
     * losses (Q5 verification lives here too).
     */
    void tick() {
        long now = System.currentTimeMillis();
        long windowMillis = addon.getSettings().getCatchWindowTicks() * 50L;
        Iterator<Map.Entry<UUID, TrackedLoot>> it = tracked.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, TrackedLoot> entry = it.next();
            TrackedLoot loot = entry.getValue();
            Entity entity = Bukkit.getEntity(entry.getKey());
            if (entity == null || !entity.isValid()) {
                // Gone: below the world floor means it fell into the void - miss!
                if (addon.getOverWorld() != null && loot.lastY < addon.getOverWorld().getMinHeight() + 2) {
                    missed(loot.islandId);
                }
                it.remove();
                continue;
            }
            loot.lastY = entity.getLocation().getY();
            if (entity.isOnGround() && loot.landedAt == 0) {
                loot.landedAt = now;
            }
            // Settled well past the catch window: it is ordinary ground loot now
            if (loot.landedAt != 0 && now - loot.landedAt > windowMillis + 3000) {
                it.remove();
            }
        }
    }

    /**
     * A tracked item fell into the void: reset the streaks of everyone on
     * that island (spec §3.4).
     */
    private void missed(String islandId) {
        addon.getIslands().getIslandById(islandId).ifPresent(island -> {
            for (Player player : island.getPlayersOnIsland()) {
                Integer streak = streaks.remove(player.getUniqueId());
                if (streak != null && streak > 0) {
                    User.getInstance(player).sendMessage("gusher.catch.missed");
                }
            }
            addon.getDebug().log(() -> "Loot lost to the void from island " + islandId + " - streaks reset");
        });
    }

    /**
     * Catch detection on pickup.
     * @param e the event
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        TrackedLoot loot = tracked.remove(e.getItem().getUniqueId());
        if (loot == null || !(e.getEntity() instanceof Player player)) {
            return;
        }
        long windowMillis = addon.getSettings().getCatchWindowTicks() * 50L;
        boolean caught = loot.landedAt == 0 || System.currentTimeMillis() - loot.landedAt <= windowMillis;
        if (!caught) {
            return;
        }
        int streak = streaks.merge(player.getUniqueId(), 1, Integer::sum);
        player.sendActionBar(Component.text(User.getInstance(player)
                .getTranslation("gusher.catch.caught", "[number]", String.valueOf(streak))));
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f,
                1.0f + Math.min(1.0f, streak * 0.1f));
        addon.getDebug().log(() -> "Catch by " + player.getName() + " streak " + streak);
        // Streak bonus: growing chance of one extra roll (spec §3.4)
        double chance = Math.min(BONUS_CHANCE_CAP, streak * BONUS_CHANCE_PER_STREAK);
        if (RAND.nextDouble() < chance) {
            grantBonus(player, loot.islandId);
        }
    }

    /**
     * Roll one bonus item from the island's phase table with the cube channel
     * boost and hand it straight to the catcher.
     */
    private void grantBonus(Player player, String islandId) {
        addon.getIslands().getIslandById(islandId).ifPresent(island -> {
            Phase phase = addon.getPhasesManager().getPhase(addon.getIslandData(island).getEruptionCount());
            LootEntry entry = phase.roll(RAND, addon.getCubeManager().getActiveChannel(island),
                    addon.getSettings().getChannelWeightMultiplier(), addon.getIslandData(island).getPendingBias(),
                    addon.getIslandData(island).getLockedChannels());
            if (entry == null || entry.isCommand()) {
                return;
            }
            player.getInventory().addItem(entry.toItemStack(RAND))
                    .forEach((slot, overflow) -> player.getWorld().dropItem(player.getLocation(), overflow));
            User.getInstance(player).sendMessage("gusher.catch.bonus");
            addon.getDebug().log(() -> "Streak bonus for " + player.getName() + ": " + entry.material());
        });
    }

    /**
     * Current streak of a player (for the placeholder).
     *
     * @param playerUUID player UUID
     * @return streak, 0 if none
     */
    public int getStreak(UUID playerUUID) {
        return streaks.getOrDefault(playerUUID, 0);
    }
}
