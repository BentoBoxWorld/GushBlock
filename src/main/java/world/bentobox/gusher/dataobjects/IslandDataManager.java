package world.bentobox.gusher.dataobjects;

import java.util.HashMap;
import java.util.Map;

import org.eclipse.jdt.annotation.NonNull;

import world.bentobox.bentobox.database.Database;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.gusher.Gusher;

/**
 * Loads, caches and saves {@link GusherIslandData}. One record per island,
 * keyed by island id, mirroring AOneBlock's cache-in-front-of-Database pattern.
 *
 * @author tastybento
 */
public class IslandDataManager {

    private final Gusher addon;

    /**
     * Gusher island data database handler.
     */
    private final Database<GusherIslandData> handler;

    /**
     * In-memory cache to avoid database lookups on the hot path (geyser tick).
     */
    private final Map<String, GusherIslandData> cache = new HashMap<>();

    public IslandDataManager(Gusher addon) {
        this.addon = addon;
        handler = new Database<>(addon, GusherIslandData.class);
    }

    /**
     * Get (loading or creating as needed) the Gusher data for an island.
     * @param island island
     * @return island data
     */
    @NonNull
    public GusherIslandData get(@NonNull Island island) {
        return cache.computeIfAbsent(island.getUniqueId(), this::loadOrCreate);
    }

    private GusherIslandData loadOrCreate(String islandId) {
        if (handler.objectExists(islandId)) {
            GusherIslandData data = handler.loadObject(islandId);
            if (data != null) {
                return data;
            }
            addon.logError("Could not load Gusher data for island " + islandId + " - creating fresh record");
        }
        GusherIslandData data = new GusherIslandData(islandId);
        handler.saveObjectAsync(data);
        return data;
    }

    /**
     * Save one island's data asynchronously.
     * @param island island
     */
    public void save(@NonNull Island island) {
        GusherIslandData data = cache.get(island.getUniqueId());
        if (data != null) {
            handler.saveObjectAsync(data);
        }
    }

    /**
     * Save the whole cache asynchronously. Called on disable/reload.
     */
    public void saveAll() {
        cache.values().forEach(handler::saveObjectAsync);
    }

    /**
     * Remove an island's record entirely (island deleted).
     * @param islandId island id
     */
    public void delete(@NonNull String islandId) {
        cache.remove(islandId);
        handler.deleteID(islandId);
    }

    /**
     * @return true if data for this island id is currently cached
     */
    public boolean isCached(@NonNull String islandId) {
        return cache.containsKey(islandId);
    }
}
