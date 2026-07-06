package world.bentobox.gusher.commands.island;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import world.bentobox.bentobox.api.commands.CompositeCommand;
import world.bentobox.bentobox.api.localization.TextVariables;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.util.Util;
import world.bentobox.gusher.Gusher;
import world.bentobox.gusher.dataobjects.GusherIslandData;
import world.bentobox.gusher.geyser.Phase;

/**
 * /gush status - phase, countdown, eruption count, bias, cube state (spec §7).
 *
 * @author tastybento
 */
public class IslandStatusCommand extends CompositeCommand {

    private Gusher addon;

    public IslandStatusCommand(CompositeCommand islandCommand, String label, String[] aliases) {
        super(islandCommand, label, aliases);
    }

    @Override
    public void setup() {
        setDescription("gusher.commands.status.description");
        setOnlyPlayer(true);
        setPermission("island.status");
        addon = getAddon();
    }

    @Override
    public boolean canExecute(User user, String label, List<String> args) {
        if (!Util.sameWorld(getWorld(), user.getWorld())) {
            user.sendMessage("general.errors.wrong-world");
            return false;
        }
        return true;
    }

    @Override
    public boolean execute(User user, String label, List<String> args) {
        getIslands().getProtectedIslandAt(Objects.requireNonNull(user.getLocation())).ifPresentOrElse(island -> {
            GusherIslandData data = addon.getIslandData(island);
            Phase phase = addon.getPhasesManager().getPhase(data.getEruptionCount());
            user.sendMessage("gusher.commands.status.phase", TextVariables.NAME, phase.getName(),
                    TextVariables.NUMBER, String.valueOf(data.getEruptionCount()));
            int countdown = addon.getGeyserEngine().getSecondsUntilEruption(island);
            if (countdown >= 0) {
                user.sendMessage("gusher.commands.status.countdown", TextVariables.NUMBER,
                        String.valueOf(countdown));
            }
            if (!data.getPendingBias().isEmpty()) {
                user.sendMessage("gusher.commands.status.bias", TextVariables.DESCRIPTION,
                        data.getPendingBias().entrySet().stream().map(e -> e.getKey() + " +" + e.getValue())
                                .collect(Collectors.joining(", ")));
            }
            // Cube state
            boolean alive = addon.getCubeManager().getCube(island) != null;
            String cubeName = data.getCubeName().isEmpty()
                    ? user.getTranslation("gusher.commands.status.cube-unnamed")
                    : data.getCubeName();
            if (alive) {
                String archetype = data.getCubeArchetype().isEmpty()
                        ? user.getTranslation("gusher.commands.status.cube-unfed")
                        : data.getCubeArchetype();
                user.sendMessage("gusher.commands.status.cube", TextVariables.NAME, cubeName,
                        TextVariables.DESCRIPTION, archetype);
            } else {
                long secondsLeft = Math.max(0, (data.getCubeRespawnAt() - System.currentTimeMillis()) / 1000);
                user.sendMessage("gusher.commands.status.cube-lost", TextVariables.NUMBER,
                        String.valueOf(secondsLeft));
            }
            // Keystone channels (obsidian -> Nether, purpur -> End)
            user.sendMessage("gusher.commands.status.keystones",
                    "[nether]", user.getTranslation(data.isNetherUnlocked()
                            ? "gusher.status.channel-open" : "gusher.status.channel-locked"),
                    "[end]", user.getTranslation(data.isEndUnlocked()
                            ? "gusher.status.channel-open" : "gusher.status.channel-locked"));
        }, () -> user.sendMessage("general.errors.no-island"));
        return true;
    }
}
