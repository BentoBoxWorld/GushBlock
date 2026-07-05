package world.bentobox.gusher.commands.island;

import world.bentobox.bentobox.api.commands.island.DefaultPlayerCommand;
import world.bentobox.gusher.Gusher;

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
        // M2: status command; M3: stash command
    }
}
