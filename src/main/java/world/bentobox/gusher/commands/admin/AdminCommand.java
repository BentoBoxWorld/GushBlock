package world.bentobox.gusher.commands.admin;

import world.bentobox.bentobox.api.commands.admin.DefaultAdminCommand;
import world.bentobox.gusher.Gusher;

/**
 * The /gushadmin command. Inherits the standard admin command set;
 * Gusher-specific sub-commands (reload, setphase, forceerupt, respawncube)
 * are added in later milestones.
 *
 * @author tastybento
 */
public class AdminCommand extends DefaultAdminCommand {

    public AdminCommand(Gusher addon) {
        super(addon);
    }

    @Override
    public void setup() {
        super.setup();
        new AdminReloadCommand(this);
        new AdminSetCountCommand(this);
        new AdminForceEruptCommand(this);
        new AdminRespawnCubeCommand(this);
    }
}
