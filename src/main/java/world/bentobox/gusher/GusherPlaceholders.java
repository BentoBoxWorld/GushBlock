package world.bentobox.gusher;

import java.util.stream.Collectors;

import org.eclipse.jdt.annotation.Nullable;

import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.bentobox.managers.PlaceholdersManager;
import world.bentobox.gusher.dataobjects.GusherIslandData;

/**
 * Gusher placeholders (spec §7):
 * {@code %gusher_eruption_countdown%}, {@code %gusher_phase_name%},
 * {@code %gusher_eruption_count%}, {@code %gusher_cube_archetype%},
 * {@code %gusher_bias_summary%}, {@code %gusher_streak%}.
 *
 * @author tastybento
 */
public class GusherPlaceholders {

    private final Gusher addon;

    public GusherPlaceholders(Gusher addon, PlaceholdersManager placeholdersManager) {
        this.addon = addon;
        placeholdersManager.registerPlaceholder(addon, "eruption_countdown", this::getCountdown);
        placeholdersManager.registerPlaceholder(addon, "phase_name", this::getPhaseName);
        placeholdersManager.registerPlaceholder(addon, "eruption_count", this::getEruptionCount);
        placeholdersManager.registerPlaceholder(addon, "cube_archetype", this::getCubeArchetype);
        placeholdersManager.registerPlaceholder(addon, "bias_summary", this::getBiasSummary);
        // Streaks are M4; return 0 until then
        placeholdersManager.registerPlaceholder(addon, "streak", user -> "0");
    }

    @Nullable
    private Island getIsland(@Nullable User user) {
        if (user == null || !user.isPlayer()) {
            return null;
        }
        return addon.getIslands().getIsland(addon.getOverWorld(), user);
    }

    String getCountdown(@Nullable User user) {
        Island island = getIsland(user);
        if (island == null) {
            return "";
        }
        int seconds = addon.getGeyserEngine().getSecondsUntilEruption(island);
        return seconds < 0 ? "" : String.valueOf(seconds);
    }

    String getPhaseName(@Nullable User user) {
        Island island = getIsland(user);
        if (island == null) {
            return "";
        }
        return addon.getPhasesManager().getPhase(addon.getIslandData(island).getEruptionCount()).getName();
    }

    String getEruptionCount(@Nullable User user) {
        Island island = getIsland(user);
        if (island == null) {
            return "";
        }
        return String.valueOf(addon.getIslandData(island).getEruptionCount());
    }

    String getCubeArchetype(@Nullable User user) {
        Island island = getIsland(user);
        if (island == null) {
            return "";
        }
        return addon.getIslandData(island).getCubeArchetype();
    }

    String getBiasSummary(@Nullable User user) {
        Island island = getIsland(user);
        if (island == null) {
            return "";
        }
        GusherIslandData data = addon.getIslandData(island);
        if (data.getPendingBias().isEmpty()) {
            return "";
        }
        return data.getPendingBias().entrySet().stream()
                .map(e -> e.getKey() + " +" + e.getValue())
                .collect(Collectors.joining(", "));
    }
}
