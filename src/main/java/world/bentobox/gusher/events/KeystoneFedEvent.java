package world.bentobox.gusher.events;

import java.util.UUID;

import org.bukkit.Material;
import org.bukkit.event.HandlerList;
import org.eclipse.jdt.annotation.NonNull;

import world.bentobox.bentobox.api.events.BentoBoxEvent;
import world.bentobox.bentobox.database.objects.Island;

/**
 * Fired when a player feeds the island cube a keystone block that unlocks a
 * loot channel: obsidian opens the {@code nether} channel, purpur the
 * {@code end} channel (Gusher onboarding/keystone progression). Informational -
 * the unlock is already applied - so the ecosystem (e.g. a Challenges hook that
 * grants a permission) can react.
 *
 * @author tastybento
 */
public class KeystoneFedEvent extends BentoBoxEvent {

    private static final HandlerList handlers = new HandlerList();

    private final Island island;
    private final UUID playerUUID;
    private final Material material;
    private final String channel;

    /**
     * @param island - island owning the cube
     * @param playerUUID - the feeding player
     * @param material - the keystone block (obsidian/purpur)
     * @param channel - the loot channel unlocked ({@code nether} or {@code end})
     */
    public KeystoneFedEvent(@NonNull Island island, @NonNull UUID playerUUID, @NonNull Material material,
            @NonNull String channel) {
        this.island = island;
        this.playerUUID = playerUUID;
        this.material = material;
        this.channel = channel;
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

    /**
     * @return the keystone block fed (obsidian or purpur)
     */
    @NonNull
    public Material getMaterial() {
        return material;
    }

    /**
     * @return the loot channel unlocked, {@code nether} or {@code end}
     */
    @NonNull
    public String getChannel() {
        return channel;
    }
}
