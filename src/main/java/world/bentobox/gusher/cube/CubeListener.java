package world.bentobox.gusher.cube;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.SulfurCube;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import world.bentobox.bentobox.api.localization.TextVariables;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.gusher.Gusher;
import world.bentobox.gusher.dataobjects.GusherIslandData;
import world.bentobox.gusher.events.CubeFedEvent;
import world.bentobox.gusher.events.KeystoneFedEvent;

/**
 * Feed and shear interception for island cubes (spec §4.2, §4.3, §4.4).
 * <p>
 * Feeding: {@code PlayerInteractEntityEvent} with a block item in the main
 * hand targeting the island's bound cube. The plugin maps block → archetype →
 * channel itself and persists that (authoritative); vanilla is left to run
 * its own absorb for the visuals (API_VERIFICATION.md Q1).
 * <p>
 * Shearing a sticky cube ejects the stash; sneak-shearing resets the
 * archetype (vanilla shear).
 *
 * @author tastybento
 */
public class CubeListener implements Listener {

    private final Gusher addon;

    public CubeListener(Gusher addon) {
        this.addon = addon;
    }

    // ---------------------------------------------------------------------
    // Feeding
    // ---------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFeed(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !(e.getRightClicked() instanceof SulfurCube cube)) {
            return;
        }
        String islandId = addon.getCubeManager().getBoundIslandId(cube);
        if (islandId == null) {
            return;
        }
        Player player = e.getPlayer();
        Material material = player.getInventory().getItemInMainHand().getType();
        if (material == Material.AIR) {
            return; // Not a feed interaction (name tags etc. pass through)
        }
        addon.getIslands().getIslandById(islandId).ifPresent(island -> {
            // Keystones (obsidian -> Nether, purpur -> End) take precedence over
            // ordinary archetype feeding, and are not themselves archetypes.
            if (handleKeystone(e, island, player, material)) {
                return;
            }
            CubeArchetype archetype = CubeArchetype.fromMaterial(material);
            if (archetype != null) {
                handleFeed(e, island, player, material, archetype);
            }
        });
    }

    /**
     * Keystone progression: feeding the cube obsidian cracks open the Nether
     * loot channel, purpur the End. One-way per island. The block is consumed
     * and the cube's archetype is left unchanged (vanilla absorb is cancelled).
     * Already-unlocked keystones fall through so the block stays useful.
     *
     * @return true if this was a fresh keystone feed and has been handled
     */
    private boolean handleKeystone(PlayerInteractEntityEvent e, Island island, Player player, Material material) {
        GusherIslandData data = addon.getIslandData(island);
        String channel;
        if (material == Material.OBSIDIAN && !data.isNetherUnlocked()) {
            channel = "nether";
        } else if (material == Material.PURPUR_BLOCK && !data.isEndUnlocked()) {
            channel = "end";
        } else {
            return false; // not a keystone, or already unlocked
        }
        User user = User.getInstance(player);
        if (!island.isAllowed(user, addon.CUBE_FEED)) {
            user.notify("protection.protected", TextVariables.DESCRIPTION,
                    user.getTranslation("protection.flags.GUSHER_CUBE_FEED.hint"));
            e.setCancelled(true);
            return true;
        }
        // Plugin is authoritative: cancel the vanilla absorb, consume one keystone
        e.setCancelled(true);
        ItemStack hand = player.getInventory().getItemInMainHand();
        hand.setAmount(hand.getAmount() - 1);
        if (channel.equals("nether")) {
            data.setNetherUnlocked(true);
        } else {
            data.setEndUnlocked(true);
        }
        addon.getIslandDataManager().save(island);
        celebrateKeystone(island, e.getRightClicked().getLocation(), channel);
        Bukkit.getPluginManager().callEvent(new KeystoneFedEvent(island, player.getUniqueId(), material, channel));
        addon.getDebug().log(() -> "Keystone " + material + " fed on island " + island.getUniqueId() + " -> "
                + channel + " channel unlocked");
        return true;
    }

    /**
     * Island-wide celebration when a keystone unlocks a channel.
     */
    private void celebrateKeystone(Island island, Location loc, String channel) {
        World world = loc.getWorld();
        if (world != null) {
            world.playSound(loc, Sound.UI_TOAST_CHALLENGE_COMPLETE, 2.0f, channel.equals("end") ? 1.4f : 0.8f);
            world.spawnParticle(Particle.FIREWORK, loc, 120, 1.5, 1.5, 1.5, 0.1);
            world.spawnParticle(Particle.TOTEM_OF_UNDYING, loc, 40, 1.0, 1.0, 1.0, 0.3);
        }
        for (Player p : island.getPlayersOnIsland()) {
            User.getInstance(p).sendMessage("gusher.cube.keystone-" + channel);
        }
    }

    private void handleFeed(PlayerInteractEntityEvent e, Island island, Player player, Material material,
            CubeArchetype archetype) {
        User user = User.getInstance(player);
        // Protection flag: visitors cannot feed (spec §4.1)
        if (!island.isAllowed(user, addon.CUBE_FEED)) {
            user.notify("protection.protected", TextVariables.DESCRIPTION,
                    user.getTranslation("protection.flags.GUSHER_CUBE_FEED.hint"));
            e.setCancelled(true);
            return;
        }
        GusherIslandData data = addon.getIslandData(island);
        // The TNT gamble (spec §4.4)
        if (archetype == CubeArchetype.EXPLOSIVE) {
            long now = System.currentTimeMillis();
            if (data.getJackpotCooldownUntil() > now) {
                long minutes = (data.getJackpotCooldownUntil() - now) / 60000 + 1;
                user.sendMessage("gusher.cube.jackpot-cooldown", TextVariables.NUMBER, String.valueOf(minutes));
                e.setCancelled(true);
                return;
            }
        }
        // Cancellable ecosystem event
        CubeFedEvent event = new CubeFedEvent(island, player.getUniqueId(), material, archetype);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            e.setCancelled(true);
            return;
        }
        // Apply plugin-side state; vanilla proceeds with the visual absorb
        data.setCubeArchetype(archetype.getId());
        if (archetype == CubeArchetype.EXPLOSIVE) {
            data.setJackpotArmed(true);
            user.sendMessage("gusher.cube.jackpot-armed");
        } else {
            user.sendMessage("gusher.cube.fed", TextVariables.DESCRIPTION, archetype.getId());
        }
        addon.getIslandDataManager().save(island);
        player.getWorld().playSound(e.getRightClicked().getLocation(), Sound.ENTITY_SULFUR_CUBE_ABSORB, 1.0f, 1.0f);
        addon.getDebug().log(() -> "Cube fed on island " + island.getUniqueId() + ": " + material + " -> "
                + archetype.getId() + (data.isJackpotArmed() ? " (JACKPOT ARMED)" : ""));
    }

    // ---------------------------------------------------------------------
    // Shearing
    // ---------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShear(PlayerShearEntityEvent e) {
        if (!(e.getEntity() instanceof SulfurCube cube)) {
            return;
        }
        String islandId = addon.getCubeManager().getBoundIslandId(cube);
        if (islandId == null) {
            return;
        }
        addon.getIslands().getIslandById(islandId).ifPresent(island -> handleShear(e, island));
    }

    private void handleShear(PlayerShearEntityEvent e, Island island) {
        User user = User.getInstance(e.getPlayer());
        if (!island.isAllowed(user, addon.CUBE_FEED)) {
            user.notify("protection.protected", TextVariables.DESCRIPTION,
                    user.getTranslation("protection.flags.GUSHER_CUBE_FEED.hint"));
            e.setCancelled(true);
            return;
        }
        GusherIslandData data = addon.getIslandData(island);
        CubeArchetype archetype = CubeArchetype.fromId(data.getCubeArchetype());
        boolean sneaking = e.getPlayer().isSneaking();
        if (archetype == CubeArchetype.STICKY && !sneaking) {
            // Normal shear on a sticky cube: eject the stash, keep the honeycomb
            e.setCancelled(true);
            int ejected = addon.getCubeManager().ejectStash(island, e.getEntity().getLocation());
            user.sendMessage("gusher.cube.stash-ejected", TextVariables.NUMBER, String.valueOf(ejected));
            addon.getDebug().log(() -> "Stash ejected on island " + island.getUniqueId() + ": " + ejected
                    + " stacks");
            return;
        }
        // Reset archetype: allow the vanilla shear (block ejects) and clear state.
        // A sticky cube's stash is ejected too so nothing is lost.
        if (archetype == CubeArchetype.STICKY) {
            addon.getCubeManager().ejectStash(island, e.getEntity().getLocation());
        }
        data.setCubeArchetype("");
        data.setJackpotArmed(false);
        addon.getIslandDataManager().save(island);
        user.sendMessage("gusher.cube.sheared");
        addon.getDebug().log(() -> "Cube sheared (archetype reset) on island " + island.getUniqueId());
    }
}
