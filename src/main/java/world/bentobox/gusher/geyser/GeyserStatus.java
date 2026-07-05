package world.bentobox.gusher.geyser;

import org.bukkit.Location;
import org.eclipse.jdt.annotation.Nullable;

/**
 * Transient runtime state of one island's geyser. Not persisted - islands
 * re-enter IDLE with a fresh random interval when the server restarts or the
 * island becomes active again.
 *
 * @author tastybento
 */
public class GeyserStatus {

    private GeyserState state = GeyserState.IDLE;

    /**
     * Seconds remaining in the current state.
     */
    private int counter;

    /**
     * Cached location of the island geyser's potent sulfur block.
     */
    @Nullable
    private Location geyserBase;

    /**
     * The phase whose loot the current eruption pays out. Set when the
     * eruption fires; consumed when the plume settles and loot launches.
     */
    @Nullable
    private Phase pendingLootPhase;

    /**
     * @return the current state
     */
    public GeyserState getState() {
        return state;
    }

    /**
     * Move to a new state lasting the given number of seconds.
     *
     * @param state new state
     * @param seconds seconds the state should last
     */
    public void setState(GeyserState state, int seconds) {
        this.state = state;
        this.counter = seconds;
    }

    /**
     * @return seconds remaining in the current state
     */
    public int getCounter() {
        return counter;
    }

    /**
     * Decrement the state timer by one second.
     *
     * @return seconds remaining after the decrement
     */
    public int countDown() {
        return --counter;
    }

    /**
     * @return the cached geyser base location, or null if not yet located
     */
    @Nullable
    public Location getGeyserBase() {
        return geyserBase;
    }

    /**
     * @param geyserBase the geyser base location to cache
     */
    public void setGeyserBase(@Nullable Location geyserBase) {
        this.geyserBase = geyserBase;
    }

    /**
     * @return the phase whose loot the current eruption pays, or null
     */
    @Nullable
    public Phase getPendingLootPhase() {
        return pendingLootPhase;
    }

    /**
     * @param pendingLootPhase the phase whose loot the current eruption pays
     */
    public void setPendingLootPhase(@Nullable Phase pendingLootPhase) {
        this.pendingLootPhase = pendingLootPhase;
    }
}
