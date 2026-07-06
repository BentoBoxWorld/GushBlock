package world.bentobox.gusher.cube;

import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.PotentSulfur;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.SulfurCube;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.util.BoundingBox;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;
import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;

import net.kyori.adventure.text.Component;
import world.bentobox.bentobox.api.events.island.IslandCreatedEvent;
import world.bentobox.bentobox.api.events.island.IslandEnterEvent;
import world.bentobox.bentobox.api.events.island.IslandResettedEvent;
import world.bentobox.bentobox.api.localization.TextVariables;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.gusher.Gusher;
import world.bentobox.gusher.dataobjects.GusherIslandData;
import world.bentobox.gusher.events.CubeDeathEvent;
import world.bentobox.gusher.util.GusherPdc;

/**
 * Owns the island-bound sulfur cube: initial spawn after blueprint paste,
 * persistence, loss detection and respawn. Also performs post-paste island
 * setup (dormant geyser state, starter chest fill) because blueprints cannot
 * carry those details.
 *
 * @author tastybento
 */
public class CubeManager implements Listener {

    /** How far from the island center the geyser column is searched for. */
    private static final int GEYSER_SEARCH_RANGE = 8;

    /** Relative offset from the geyser base where the cube spawns. */
    private static final int CUBE_SPAWN_OFFSET_X = 2;

    /** How far below the geyser base counts as fallen off the platform. */
    private static final int FELL_OFF_DEPTH = 4;

    /** Damage causes that may kill an EXPLOSIVE cube (the TNT gamble, spec §4.4). */
    private static final java.util.Set<EntityDamageEvent.DamageCause> GAMBLE_DAMAGE = java.util.Set.of(
            EntityDamageEvent.DamageCause.FIRE, EntityDamageEvent.DamageCause.FIRE_TICK,
            EntityDamageEvent.DamageCause.LAVA, EntityDamageEvent.DamageCause.BLOCK_EXPLOSION,
            EntityDamageEvent.DamageCause.ENTITY_EXPLOSION);

    private final Gusher addon;

    public CubeManager(Gusher addon) {
        this.addon = addon;
    }

    // ---------------------------------------------------------------------
    // Island setup
    // ---------------------------------------------------------------------

    /**
     * Sets up a new Gusher island when a BentoBox island is created.
     * @param e the event
     */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onNewIsland(IslandCreatedEvent e) {
        setUpIsland(e.getIsland());
    }

    /**
     * Sets up a Gusher island again after a reset.
     * @param e the event
     */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onNewIsland(IslandResettedEvent e) {
        setUpIsland(e.getIsland());
    }

    /**
     * Audit the cube when someone enters an island - the entity may have been
     * lost while chunks were unloaded, fallen into the void, etc.
     * @param e the event
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onIslandEnter(IslandEnterEvent e) {
        if (addon.inWorld(e.getIsland().getWorld())) {
            ensureCube(e.getIsland());
        }
    }

    /**
     * Post-paste setup: quieten the vanilla geyser, fill the starter chest and
     * spawn the island's cube.
     * @param island the island
     */
    private void setUpIsland(Island island) {
        if (!addon.inWorld(island.getWorld())) {
            return;
        }
        addon.getDebug().log(() -> "Setting up Gusher island " + island.getUniqueId() + " at " + island.getCenter());
        // Delay by 2 ticks so the blueprint paste has definitely completed.
        Bukkit.getScheduler().runTaskLater(addon.getPlugin(), () -> {
            Location geyserBase = findGeyserBase(island);
            if (geyserBase == null) {
                addon.logError("Could not find geyser (POTENT_SULFUR) near center of island " + island.getUniqueId()
                        + " - blueprint may be broken");
                return;
            }
            setDormant(geyserBase);
            fillStarterChest(geyserBase);
            removeStrayCubes(island, geyserBase);
            spawnCube(island, geyserBase);
        }, 2L);
    }

    /**
     * Locate the potent sulfur block of the island's geyser by scanning a small
     * column region around the island center. Robust to blueprint edits.
     *
     * @param island the island
     * @return location of the POTENT_SULFUR block, or null if not found
     */
    @Nullable
    public Location findGeyserBase(Island island) {
        World world = island.getWorld();
        Location center = island.getProtectionCenter();
        if (world == null || center == null) {
            return null;
        }
        int cx = center.getBlockX();
        int cy = center.getBlockY();
        int cz = center.getBlockZ();
        // Scan the center column first (fast path), then a small box around it.
        for (int y = cy - GEYSER_SEARCH_RANGE; y <= cy + GEYSER_SEARCH_RANGE; y++) {
            if (world.getBlockAt(cx, y, cz).getType() == Material.POTENT_SULFUR) {
                return new Location(world, cx, y, cz);
            }
        }
        for (int x = cx - GEYSER_SEARCH_RANGE; x <= cx + GEYSER_SEARCH_RANGE; x++) {
            for (int z = cz - GEYSER_SEARCH_RANGE; z <= cz + GEYSER_SEARCH_RANGE; z++) {
                for (int y = cy - GEYSER_SEARCH_RANGE; y <= cy + GEYSER_SEARCH_RANGE; y++) {
                    if (world.getBlockAt(x, y, z).getType() == Material.POTENT_SULFUR) {
                        return new Location(world, x, y, z);
                    }
                }
            }
        }
        return null;
    }

    /**
     * Hold the vanilla geyser dormant so it never self-triggers; all eruptions
     * are plugin-driven (API_VERIFICATION.md Q3). Watch the debug log in-game to
     * confirm DORMANT actually suppresses vanilla eruptions.
     *
     * @param geyserBase location of the POTENT_SULFUR block
     */
    public void setDormant(Location geyserBase) {
        Block block = geyserBase.getBlock();
        BlockData data = block.getBlockData();
        if (data instanceof PotentSulfur ps) {
            PotentSulfur.State old = ps.getPotentSulfurState();
            ps.setPotentSulfurState(PotentSulfur.State.DORMANT);
            block.setBlockData(ps, false);
            addon.getDebug().log(() -> "Geyser at " + geyserBase.toVector() + " state " + old + " -> DORMANT");
        } else {
            addon.logError("Block at " + geyserBase.toVector() + " is not potent sulfur - cannot set dormant");
        }
    }

    /**
     * Fallback starter kit for custom blueprints whose chest is empty. The
     * bundled {@code full-island} blueprint already stocks the chest (the guide
     * book, the sacrifice-tension kit and the tools), so this only fires when a
     * server ships a bare chest, and never overwrites an already-stocked one.
     *
     * @param geyserBase location of the POTENT_SULFUR block
     */
    private void fillStarterChest(Location geyserBase) {
        World world = geyserBase.getWorld();
        int gx = geyserBase.getBlockX();
        int gy = geyserBase.getBlockY();
        int gz = geyserBase.getBlockZ();
        for (int x = gx - 5; x <= gx + 5; x++) {
            for (int z = gz - 5; z <= gz + 5; z++) {
                for (int y = gy - 3; y <= gy + 3; y++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (block.getType() == Material.CHEST && block.getState() instanceof Chest chest) {
                        if (!chest.getBlockInventory().isEmpty()) {
                            // Blueprint already stocked it - leave it be
                            addon.getDebug().log(() -> "Starter chest already stocked at "
                                    + block.getLocation().toVector() + " - skipping fallback kit");
                            return;
                        }
                        chest.getBlockInventory().addItem(
                                new ItemStack(Material.SHEARS),
                                new ItemStack(Material.NAME_TAG),
                                new ItemStack(Material.OAK_PLANKS, 4));
                        addon.getDebug().log(() -> "Starter chest fallback kit added at "
                                + block.getLocation().toVector());
                        return;
                    }
                }
            }
        }
        addon.getDebug().log("No starter chest found near geyser - skipping kit");
    }

    /**
     * Remove any unbound sulfur cubes near the geyser before spawning the
     * island's own. The bundled blueprint carries no cube (it is spawned and
     * bound here), but a custom blueprint might, and an unbound blueprint cube
     * would leave the island with two. Cubes already bound to an island (our
     * PDC tag) are left untouched.
     *
     * @param island the island
     * @param geyserBase location of the POTENT_SULFUR block
     */
    private void removeStrayCubes(Island island, Location geyserBase) {
        BoundingBox box = BoundingBox.of(geyserBase, GEYSER_SEARCH_RANGE, GEYSER_SEARCH_RANGE, GEYSER_SEARCH_RANGE);
        for (Entity entity : geyserBase.getWorld().getNearbyEntities(box)) {
            if (entity instanceof SulfurCube && getBoundIslandId(entity) == null) {
                addon.getDebug().log(() -> "Removing stray unbound cube " + entity.getUniqueId() + " near geyser of "
                        + island.getUniqueId());
                entity.remove();
            }
        }
    }

    // ---------------------------------------------------------------------
    // Cube lifecycle
    // ---------------------------------------------------------------------

    /**
     * Spawn a brand-new cube for an island and bind it.
     *
     * @param island the island
     * @param geyserBase the geyser base location
     * @return the spawned cube, or null on failure
     */
    @Nullable
    public SulfurCube spawnCube(Island island, Location geyserBase) {
        World world = geyserBase.getWorld();
        Location spawnLoc = geyserBase.clone().add(CUBE_SPAWN_OFFSET_X + 0.5, 1.0, 0.5);
        Entity entity = world.spawnEntity(spawnLoc, EntityType.SULFUR_CUBE);
        if (!(entity instanceof SulfurCube cube)) {
            addon.logError("Spawning SULFUR_CUBE at " + spawnLoc + " produced " + entity.getType() + " - cannot bind");
            entity.remove();
            return null;
        }
        bind(island, cube);
        addon.getDebug().log(() -> "Cube " + cube.getUniqueId() + " spawned for island " + island.getUniqueId()
                + " at " + spawnLoc.toVector());
        return cube;
    }

    /**
     * Bind a cube entity to an island: persistence flags, PDC tag, stored UUID
     * and restored name.
     *
     * @param island the island
     * @param cube the cube
     */
    public void bind(Island island, SulfurCube cube) {
        cube.setRemoveWhenFarAway(false);
        cube.setPersistent(true);
        cube.getPersistentDataContainer().set(GusherPdc.ISLAND_CUBE, PersistentDataType.STRING,
                island.getUniqueId());
        GusherIslandData data = addon.getIslandData(island);
        data.setCubeId(cube.getUniqueId());
        data.setCubeRespawnAt(0);
        if (!data.getCubeName().isEmpty()) {
            cube.customName(Component.text(data.getCubeName()));
            cube.setCustomNameVisible(true);
        }
        addon.getIslandDataManager().save(island);
    }

    /**
     * Keep the cube on the island. Sulfur cubes hop with slime AI and no cliff
     * awareness, so an unattended cube bounces into the void within seconds.
     * Called once per second per active island from the geyser engine tick:
     * if the cube has strayed beyond {@code cube.tether-radius} of the geyser
     * or fallen below the platform, plop it back beside the vent. Also runs
     * the loss audit ({@link #ensureCube(Island)}) so a lost cube respawns
     * while players are on the island, not only on re-entry.
     *
     * @param island the island
     * @param geyserBase the island geyser's potent sulfur block location
     */
    public void tetherCube(Island island, Location geyserBase) {
        SulfurCube cube = getCube(island);
        if (cube == null) {
            ensureCube(island);
            return;
        }
        Location loc = cube.getLocation();
        if (!geyserBase.getWorld().equals(loc.getWorld())) {
            return;
        }
        double dx = loc.getX() - (geyserBase.getBlockX() + 0.5);
        double dz = loc.getZ() - (geyserBase.getBlockZ() + 0.5);
        double radius = addon.getSettings().getCubeTetherRadius();
        boolean tooFar = dx * dx + dz * dz > radius * radius;
        boolean fellOff = loc.getY() < geyserBase.getY() - FELL_OFF_DEPTH;
        if (tooFar || fellOff) {
            Location home = geyserBase.clone().add(CUBE_SPAWN_OFFSET_X + 0.5, 1.0, 0.5);
            cube.teleport(home);
            cube.setVelocity(new Vector(0, 0, 0));
            geyserBase.getWorld().playSound(home, Sound.ENTITY_SULFUR_CUBE_BOUNCE, 1.0f, 1.0f);
            addon.getDebug().log(() -> "Tethered cube on island " + island.getUniqueId() + " back to vent (was "
                    + (tooFar ? "beyond radius " + radius : "below platform") + " at " + loc.toVector() + ")");
        }
    }

    /**
     * Audit that the island's cube still exists; if it is lost and the respawn
     * delay has elapsed, respawn it at the geyser ("your cube crawls back out
     * of the vent").
     *
     * @param island the island
     */
    public void ensureCube(Island island) {
        GusherIslandData data = addon.getIslandData(island);
        UUID cubeId = data.getCubeId();
        if (cubeId != null) {
            Entity entity = Bukkit.getEntity(cubeId);
            if (entity instanceof SulfurCube && entity.isValid()) {
                return; // All good
            }
        }
        long now = System.currentTimeMillis();
        if (data.getCubeRespawnAt() == 0) {
            // Newly detected loss: start the respawn clock
            long respawnAt = now + addon.getSettings().getCubeRespawnSeconds() * 1000L;
            data.setCubeRespawnAt(respawnAt);
            addon.getIslandDataManager().save(island);
            addon.getDebug().log(() -> "Cube missing on island " + island.getUniqueId() + "; respawn at epoch "
                    + respawnAt);
            return;
        }
        if (now < data.getCubeRespawnAt()) {
            return; // Still waiting
        }
        Location geyserBase = findGeyserBase(island);
        if (geyserBase == null) {
            addon.getDebug().log(() -> "Cube respawn due but no geyser found on island " + island.getUniqueId());
            return;
        }
        SulfurCube cube = spawnCube(island, geyserBase);
        if (cube != null) {
            island.getMemberSet().stream().map(User::getInstance).filter(Objects::nonNull).filter(User::isOnline)
                    .forEach(user -> user.sendMessage("gusher.cube.respawned"));
        }
    }

    // ---------------------------------------------------------------------
    // Cube protection
    // ---------------------------------------------------------------------

    /**
     * Bound cubes are invulnerable - except the explicit TNT gamble (spec
     * §4.4): while explosive, fire/lava/explosion damage follows vanilla
     * rules, so an ignited armed cube dies in the blast.
     * @param e the event
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCubeDamage(EntityDamageEvent e) {
        String islandId = getBoundIslandId(e.getEntity());
        if (islandId == null) {
            return;
        }
        boolean explosive = addon.getIslands().getIslandById(islandId)
                .map(island -> CubeArchetype.fromId(addon.getIslandData(island).getCubeArchetype()))
                .orElse(CubeArchetype.NONE) == CubeArchetype.EXPLOSIVE;
        if (explosive && GAMBLE_DAMAGE.contains(e.getCause())) {
            addon.getDebug().log(() -> "Allowing " + e.getCause() + " damage to EXPLOSIVE cube "
                    + e.getEntity().getUniqueId() + " - the gamble is live");
            return;
        }
        //addon.getDebug().log(() -> "Cancelled " + e.getCause() + " damage to bound cube " + e.getEntity().getUniqueId());
        e.setCancelled(true);
    }

    /**
     * If a bound cube somehow dies (void, /kill, future TNT gamble), start the
     * respawn timer and tell the island.
     * @param e the event
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCubeDeath(EntityDeathEvent e) {
        String islandId = getBoundIslandId(e.getEntity());
        if (islandId == null) {
            return;
        }
        addon.getIslands().getIslandById(islandId).ifPresent(island -> {
            GusherIslandData data = addon.getIslandData(island);
            // The TNT gamble lost (spec §4.4): long respawn, stash and bonuses gone
            boolean jackpotBlast = CubeArchetype.fromId(data.getCubeArchetype()) == CubeArchetype.EXPLOSIVE;
            long respawnAt = System.currentTimeMillis() + (jackpotBlast
                    ? addon.getSettings().getCubeDeathRespawnHours() * 3600_000L
                    : addon.getSettings().getCubeRespawnSeconds() * 1000L);
            data.setCubeId(null);
            data.setCubeRespawnAt(respawnAt);
            data.setCubeArchetype("");
            data.setJackpotArmed(false);
            if (jackpotBlast) {
                data.getStickyStash().clear();
            }
            addon.getIslandDataManager().save(island);
            Bukkit.getPluginManager().callEvent(new CubeDeathEvent(island, jackpotBlast, respawnAt));
            addon.getDebug().log(() -> "Bound cube died on island " + islandId + " cause "
                    + (e.getEntity().getLastDamageCause() == null ? "unknown" : e.getEntity().getLastDamageCause().getCause())
                    + (jackpotBlast ? " - JACKPOT BLAST, respawn in " + addon.getSettings().getCubeDeathRespawnHours() + "h" : ""));
            island.getMemberSet().stream().map(User::getInstance).filter(Objects::nonNull).filter(User::isOnline)
                    .forEach(user -> {
                        if (jackpotBlast) {
                            user.sendMessage("gusher.cube.died-blast", TextVariables.NUMBER,
                                    String.valueOf(addon.getSettings().getCubeDeathRespawnHours()));
                        } else {
                            user.sendMessage("gusher.cube.died", TextVariables.NUMBER,
                                    String.valueOf(addon.getSettings().getCubeRespawnSeconds()));
                        }
                    });
        });
    }

    /**
     * @param entity any entity
     * @return true if this entity is a cube bound to some island
     */
    public boolean isBoundCube(@NonNull Entity entity) {
        return getBoundIslandId(entity) != null;
    }

    /**
     * @param entity any entity
     * @return the island id this cube is bound to, or null
     */
    @Nullable
    public String getBoundIslandId(@NonNull Entity entity) {
        if (!(entity instanceof SulfurCube)) {
            return null;
        }
        return entity.getPersistentDataContainer().get(GusherPdc.ISLAND_CUBE, PersistentDataType.STRING);
    }

    /**
     * Immediately (re)spawn the island's cube, removing any existing one
     * (admin command).
     *
     * @param island the island
     * @return true if a cube was spawned
     */
    public boolean forceRespawn(Island island) {
        SulfurCube existing = getCube(island);
        if (existing != null) {
            existing.remove();
        }
        Location geyserBase = findGeyserBase(island);
        if (geyserBase == null) {
            return false;
        }
        GusherIslandData data = addon.getIslandData(island);
        data.setCubeRespawnAt(0);
        return spawnCube(island, geyserBase) != null;
    }

    /**
     * The island cube's current plugin-side archetype. NONE while the cube is
     * unfed, lost or dead - a lost cube confers no bonuses (spec §4.4).
     *
     * @param island the island
     * @return the archetype
     */
    @NonNull
    public CubeArchetype getArchetype(Island island) {
        if (getCube(island) == null) {
            return CubeArchetype.NONE;
        }
        return CubeArchetype.fromId(addon.getIslandData(island).getCubeArchetype());
    }

    /**
     * The loot channel the island's cube currently selects (spec §4.3).
     *
     * @param island the island
     * @return active channel name (mineral/forestry/husbandry/gems/nether) or null
     */
    @Nullable
    public String getActiveChannel(Island island) {
        return getArchetype(island).getChannel();
    }

    /**
     * Sticky auto-collect (spec §4.3): landed loot within
     * {@code cube.sticky-radius} of a sticky cube is absorbed into the
     * island's virtual stash. Called once per second from the geyser tick.
     *
     * @param island the island
     */
    public void collectSticky(Island island) {
        if (getArchetype(island) != CubeArchetype.STICKY) {
            return;
        }
        SulfurCube cube = getCube(island);
        if (cube == null) {
            return;
        }
        double radius = addon.getSettings().getStickyRadius();
        BoundingBox box = cube.getBoundingBox().expand(radius);
        GusherIslandData data = addon.getIslandData(island);
        boolean changed = false;
        for (Entity entity : cube.getWorld().getNearbyEntities(box)) {
            if (entity instanceof Item item && item.isOnGround()
                    && item.getPersistentDataContainer().has(GusherPdc.LOOT, PersistentDataType.BYTE)) {
                addToStash(data.getStickyStash(), item.getItemStack());
                item.remove();
                cube.getWorld().playSound(cube.getLocation(), Sound.ENTITY_SULFUR_CUBE_ABSORB, 0.6f, 1.4f);
                changed = true;
                addon.getDebug().log(() -> "Sticky cube absorbed " + item.getItemStack().getType() + " x"
                        + item.getItemStack().getAmount() + " on island " + island.getUniqueId());
            }
        }
        if (changed) {
            addon.getIslandDataManager().save(island);
        }
    }

    /**
     * Merge a stack into the stash, topping up same-type stacks first.
     */
    private void addToStash(List<ItemStack> stash, ItemStack stack) {
        ItemStack remaining = stack.clone();
        for (ItemStack existing : stash) {
            if (existing.isSimilar(remaining) && existing.getAmount() < existing.getMaxStackSize()) {
                int space = existing.getMaxStackSize() - existing.getAmount();
                int move = Math.min(space, remaining.getAmount());
                existing.setAmount(existing.getAmount() + move);
                remaining.setAmount(remaining.getAmount() - move);
                if (remaining.getAmount() <= 0) {
                    return;
                }
            }
        }
        stash.add(remaining);
    }

    /**
     * Eject the sticky stash as item entities at a location (shear behavior).
     *
     * @param island the island
     * @param location where to drop the items
     * @return number of stacks ejected
     */
    public int ejectStash(Island island, Location location) {
        GusherIslandData data = addon.getIslandData(island);
        int count = 0;
        Iterator<ItemStack> it = data.getStickyStash().iterator();
        while (it.hasNext()) {
            location.getWorld().dropItemNaturally(location, it.next());
            it.remove();
            count++;
        }
        if (count > 0) {
            location.getWorld().playSound(location, Sound.ENTITY_SULFUR_CUBE_EJECT, 1.0f, 1.0f);
            addon.getIslandDataManager().save(island);
        }
        return count;
    }

    /**
     * After the jackpot eruption the cube ejects the TNT safely (spec §4.4):
     * plugin-side archetype reset; the vanilla absorbed block is removed by
     * shearing the entity and deleting the ejected TNT item.
     *
     * @param island the island
     */
    public void ejectTnt(Island island) {
        GusherIslandData data = addon.getIslandData(island);
        data.setCubeArchetype("");
        SulfurCube cube = getCube(island);
        if (cube != null) {
            cube.shear();
            // Remove the ejected TNT item so it cannot be re-fed for free
            for (Entity entity : cube.getWorld().getNearbyEntities(cube.getBoundingBox().expand(2))) {
                if (entity instanceof Item item && item.getItemStack().getType() == Material.TNT) {
                    item.remove();
                }
            }
        }
        addon.getIslandDataManager().save(island);
        addon.getDebug().log(() -> "TNT ejected after jackpot on island " + island.getUniqueId());
    }

    /**
     * Get the island's live cube entity if it exists.
     * @param island the island
     * @return the cube or null
     */
    @Nullable
    public SulfurCube getCube(Island island) {
        UUID cubeId = addon.getIslandData(island).getCubeId();
        if (cubeId == null) {
            return null;
        }
        return Bukkit.getEntity(cubeId) instanceof SulfurCube cube && cube.isValid() ? cube : null;
    }
}
