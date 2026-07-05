package world.bentobox.gusher.events;

import java.util.List;

import org.bukkit.Location;
import org.bukkit.entity.Item;
import org.bukkit.event.HandlerList;
import org.eclipse.jdt.annotation.NonNull;

import world.bentobox.bentobox.database.objects.Island;

/**
 * Fired after an island's geyser has erupted, carrying the launched loot.
 *
 * @author tastybento
 */
public class GeyserEruptedEvent extends AbstractGeyserEvent {

    private static final HandlerList handlers = new HandlerList();

    private final List<Item> loot;
    private final long eruptionCount;

    /**
     * @param island - island whose geyser erupted
     * @param geyserBase - location of the geyser's potent sulfur block
     * @param loot - the loot item entities launched by this eruption
     * @param eruptionCount - the island's new lifetime eruption count
     */
    public GeyserEruptedEvent(@NonNull Island island, @NonNull Location geyserBase, @NonNull List<Item> loot,
            long eruptionCount) {
        super(island, geyserBase);
        this.loot = loot;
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
     * @return the loot item entities launched by this eruption
     */
    @NonNull
    public List<Item> getLoot() {
        return loot;
    }

    /**
     * @return the island's lifetime eruption count including this eruption
     */
    public long getEruptionCount() {
        return eruptionCount;
    }
}
