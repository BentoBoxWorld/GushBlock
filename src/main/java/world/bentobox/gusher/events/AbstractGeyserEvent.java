package world.bentobox.gusher.events;

import org.bukkit.Location;
import org.eclipse.jdt.annotation.NonNull;

import world.bentobox.bentobox.api.events.BentoBoxEvent;
import world.bentobox.bentobox.database.objects.Island;

/**
 * Base class for Gusher geyser events.
 *
 * @author tastybento
 */
public abstract class AbstractGeyserEvent extends BentoBoxEvent {

    protected final Island island;
    protected final Location geyserBase;

    /**
     * @param island - island whose geyser is involved
     * @param geyserBase - location of the geyser's potent sulfur block
     */
    protected AbstractGeyserEvent(@NonNull Island island, @NonNull Location geyserBase) {
        super();
        this.island = island;
        this.geyserBase = geyserBase;
    }

    /**
     * @return the island where this is happening
     */
    @NonNull
    public Island getIsland() {
        return island;
    }

    /**
     * @return location of the geyser's potent sulfur block
     */
    @NonNull
    public Location getGeyserBase() {
        return geyserBase;
    }
}
