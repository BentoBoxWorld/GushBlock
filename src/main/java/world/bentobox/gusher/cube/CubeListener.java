package world.bentobox.gusher.cube;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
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
        ItemStack inHand = player.getInventory().getItemInMainHand();
        CubeArchetype archetype = inHand.getType() == Material.AIR ? null
                : CubeArchetype.fromMaterial(inHand.getType());
        if (archetype == null) {
            return; // Not a feed interaction (name tags etc. pass through)
        }
        addon.getIslands().getIslandById(islandId).ifPresent(island -> handleFeed(e, island, player, inHand.getType(),
                archetype));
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
