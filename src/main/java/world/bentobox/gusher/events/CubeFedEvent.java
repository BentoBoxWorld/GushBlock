package world.bentobox.gusher.events;

import java.util.UUID;

import org.bukkit.Material;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.eclipse.jdt.annotation.NonNull;

import world.bentobox.bentobox.api.events.BentoBoxEvent;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.gusher.cube.CubeArchetype;

/**
 * Fired when a player feeds the island cube a block (spec §7). Cancelling
 * blocks both the plugin effect and the vanilla absorb.
 *
 * @author tastybento
 */
public class CubeFedEvent extends BentoBoxEvent implements Cancellable {

    private static final HandlerList handlers = new HandlerList();

    private final Island island;
    private final UUID playerUUID;
    private final Material material;
    private final CubeArchetype archetype;
    private boolean cancelled;

    /**
     * @param island - island owning the cube
     * @param playerUUID - the feeding player
     * @param material - the fed block material
     * @param archetype - the archetype the feed produces
     */
    public CubeFedEvent(@NonNull Island island, @NonNull UUID playerUUID, @NonNull Material material,
            @NonNull CubeArchetype archetype) {
        this.island = island;
        this.playerUUID = playerUUID;
        this.material = material;
        this.archetype = archetype;
    }

    @Override
    public HandlerList getHandlers() {
        return getHandlerList();
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }

    @NonNull
    public Island getIsland() {
        return island;
    }

    @NonNull
    public UUID getPlayerUUID() {
        return playerUUID;
    }

    @NonNull
    public Material getMaterial() {
        return material;
    }

    @NonNull
    public CubeArchetype getArchetype() {
        return archetype;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }
}
