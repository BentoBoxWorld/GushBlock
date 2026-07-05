package world.bentobox.gusher.commands.island;

import world.bentobox.bentobox.api.commands.island.DefaultPlayerCommand;
import world.bentobox.gusher.Gusher;
import world.bentobox.gusher.Settings;

/**
 * The /gush player command. Inherits the standard island command set;
 * Gusher-specific sub-commands (status, stash) are added in later milestones.
 *
 * @author tastybento
 */
public class PlayerCommand extends DefaultPlayerCommand {

    public PlayerCommand(Gusher addon) {
        super(addon);
    }

    @Override
    public void setup() {
        super.setup();
        Settings settings = this.<Gusher>getAddon().getSettings();
        // Status
        new IslandStatusCommand(this,
                settings.getStatusCommand().split(" ")[0],
                settings.getStatusCommand().split(" "));
        // Stash
        new IslandStashCommand(this,
                settings.getStashCommand().split(" ")[0],
                settings.getStashCommand().split(" "));
    }
}
