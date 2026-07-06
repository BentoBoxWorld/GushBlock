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
 * {@code %gusher_bias_summary%}, {@code %gusher_streak%},
 * {@code %gusher_nether_unlocked%}, {@code %gusher_end_unlocked%}.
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
        placeholdersManager.registerPlaceholder(addon, "streak", this::getStreak);
        placeholdersManager.registerPlaceholder(addon, "nether_unlocked", this::getNetherUnlocked);
        placeholdersManager.registerPlaceholder(addon, "end_unlocked", this::getEndUnlocked);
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

    String getStreak(@Nullable User user) {
        if (user == null || !user.isPlayer() || addon.getCatchListener() == null) {
            return "0";
        }
        return String.valueOf(addon.getCatchListener().getStreak(user.getUniqueId()));
    }

    String getNetherUnlocked(@Nullable User user) {
        return channelState(user, true);
    }

    String getEndUnlocked(@Nullable User user) {
        return channelState(user, false);
    }

    private String channelState(@Nullable User user, boolean nether) {
        Island island = getIsland(user);
        if (island == null || user == null) {
            return "";
        }
        GusherIslandData data = addon.getIslandData(island);
        boolean unlocked = nether ? data.isNetherUnlocked() : data.isEndUnlocked();
        return user.getTranslation(unlocked ? "gusher.status.channel-open" : "gusher.status.channel-locked");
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
