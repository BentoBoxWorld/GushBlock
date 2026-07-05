package world.bentobox.gusher.events;

import org.bukkit.Location;
import org.bukkit.event.HandlerList;
import org.eclipse.jdt.annotation.NonNull;

import world.bentobox.bentobox.database.objects.Island;

/**
 * Fired when an island advances to a new phase (spec §5).
 *
 * @author tastybento
 */
public class GusherPhaseEvent extends AbstractGeyserEvent {

    private static final HandlerList handlers = new HandlerList();

    private final int oldPhaseIndex;
    private final int newPhaseIndex;
    private final String phaseName;
    private final long eruptionCount;

    /**
     * @param island - island advancing
     * @param geyserBase - location of the geyser's potent sulfur block
     * @param oldPhaseIndex - previous phase index
     * @param newPhaseIndex - new phase index
     * @param phaseName - new phase display name
     * @param eruptionCount - eruption count at which the advance happened
     */
    public GusherPhaseEvent(@NonNull Island island, @NonNull Location geyserBase, int oldPhaseIndex,
            int newPhaseIndex, @NonNull String phaseName, long eruptionCount) {
        super(island, geyserBase);
        this.oldPhaseIndex = oldPhaseIndex;
        this.newPhaseIndex = newPhaseIndex;
        this.phaseName = phaseName;
        this.eruptionCount = eruptionCount;
    }

    @Override
    public HandlerList getHandlers() {
        return getHandlerList();
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }

    /**
     * @return the previous phase index
     */
    public int getOldPhaseIndex() {
        return oldPhaseIndex;
    }

    /**
     * @return the new phase index
     */
    public int getNewPhaseIndex() {
        return newPhaseIndex;
    }

    /**
     * @return the new phase display name
     */
    @NonNull
    public String getPhaseName() {
        return phaseName;
    }

    /**
     * @return the eruption count at which the advance happened
     */
    public long getEruptionCount() {
        return eruptionCount;
    }
}
