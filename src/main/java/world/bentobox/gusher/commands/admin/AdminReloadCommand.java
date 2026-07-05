package world.bentobox.gusher.commands.admin;

import java.util.List;

import world.bentobox.bentobox.api.commands.CompositeCommand;
import world.bentobox.bentobox.api.localization.TextVariables;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.gusher.Gusher;

/**
 * /gushadmin reload - hot-reload the phase files (spec §5).
 *
 * @author tastybento
 */
public class AdminReloadCommand extends CompositeCommand {

    private Gusher addon;

    public AdminReloadCommand(CompositeCommand parent) {
        super(parent, "reload");
    }

    @Override
    public void setup() {
        setDescription("gusher.commands.admin.reload.description");
        setPermission("admin.reload");
        addon = getAddon();
    }

    @Override
    public boolean execute(User user, String label, List<String> args) {
        if (addon.getPhasesManager().load()) {
            user.sendMessage("gusher.commands.admin.reload.success", TextVariables.NUMBER,
                    String.valueOf(addon.getPhasesManager().getPhases().size()));
            return true;
        }
        user.sendMessage("gusher.commands.admin.reload.failure");
        return false;
    }
}
