package world.bentobox.gusher.events;

import org.bukkit.event.HandlerList;
import org.eclipse.jdt.annotation.NonNull;

import world.bentobox.bentobox.api.events.BentoBoxEvent;
import world.bentobox.bentobox.database.objects.Island;

/**
 * Fired when an island's bound cube dies (spec §7). {@code jackpotBlast} is
 * true for the TNT-gamble death, which carries the long respawn penalty and
 * loses the sticky stash.
 *
 * @author tastybento
 */
public class CubeDeathEvent extends BentoBoxEvent {

    private static final HandlerList handlers = new HandlerList();

    private final Island island;
    private final boolean jackpotBlast;
    private final long respawnAt;

    /**
     * @param island - island that lost its cube
     * @param jackpotBlast - true if the cube died in a TNT-gamble explosion
     * @param respawnAt - epoch millis when the cube may respawn
     */
    public CubeDeathEvent(@NonNull Island island, boolean jackpotBlast, long respawnAt) {
        this.island = island;
        this.jackpotBlast = jackpotBlast;
        this.respawnAt = respawnAt;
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

    /**
     * @return true if the cube died in a TNT-gamble explosion
     */
    public boolean isJackpotBlast() {
        return jackpotBlast;
    }

    /**
     * @return epoch millis when the cube may respawn
     */
    public long getRespawnAt() {
        return respawnAt;
    }
}
