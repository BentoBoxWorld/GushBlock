package world.bentobox.gusher.commands.admin;

import java.util.List;
import java.util.UUID;

import world.bentobox.bentobox.api.commands.CompositeCommand;
import world.bentobox.bentobox.api.localization.TextVariables;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.gusher.Gusher;

/**
 * /gushadmin respawncube &lt;player&gt; - immediately respawn the island's
 * cube, replacing any existing one.
 *
 * @author tastybento
 */
public class AdminRespawnCubeCommand extends CompositeCommand {

    private Gusher addon;

    public AdminRespawnCubeCommand(CompositeCommand parent) {
        super(parent, "respawncube");
    }

    @Override
    public void setup() {
        setParametersHelp("gusher.commands.admin.respawncube.parameters");
        setDescription("gusher.commands.admin.respawncube.description");
        setPermission("admin.respawncube");
        addon = getAddon();
    }

    @Override
    public boolean execute(User user, String label, List<String> args) {
        if (args.size() != 1) {
            showHelp(this, user);
            return false;
        }
        UUID targetUUID = getPlayers().getUUID(args.get(0));
        if (targetUUID == null) {
            user.sendMessage("general.errors.unknown-player", TextVariables.NAME, args.get(0));
            return false;
        }
        Island island = getIslands().getIsland(getWorld(), targetUUID);
        if (island == null) {
            user.sendMessage("general.errors.player-has-no-island");
            return false;
        }
        if (addon.getCubeManager().forceRespawn(island)) {
            user.sendMessage("gusher.commands.admin.respawncube.success", TextVariables.NAME, args.get(0));
            return true;
        }
        user.sendMessage("gusher.commands.admin.respawncube.failure");
        return false;
    }
}
