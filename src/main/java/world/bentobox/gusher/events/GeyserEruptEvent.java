package world.bentobox.gusher.events;

import org.bukkit.Location;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.eclipse.jdt.annotation.NonNull;

import world.bentobox.bentobox.database.objects.Island;

/**
 * Fired just before an island's geyser erupts. Cancel to skip this eruption;
 * the geyser reschedules as if it had erupted (without counting it).
 *
 * @author tastybento
 */
public class GeyserEruptEvent extends AbstractGeyserEvent implements Cancellable {

    private static final HandlerList handlers = new HandlerList();
    private boolean cancelled;

    /**
     * @param island - island whose geyser is about to erupt
     * @param geyserBase - location of the geyser's potent sulfur block
     */
    public GeyserEruptEvent(@NonNull Island island, @NonNull Location geyserBase) {
        super(island, geyserBase);
    }

    @Override
    public HandlerList getHandlers() {
        return getHandlerList();
    }

    public static HandlerList getHandlerList() {
        return handlers;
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
