package world.bentobox.gusher.commands.admin;

import java.util.List;
import java.util.UUID;

import world.bentobox.bentobox.api.commands.CompositeCommand;
import world.bentobox.bentobox.api.localization.TextVariables;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.gusher.Gusher;

/**
 * /gushadmin forceerupt &lt;player&gt; - trigger an eruption on the player's
 * island now.
 *
 * @author tastybento
 */
public class AdminForceEruptCommand extends CompositeCommand {

    private Gusher addon;

    public AdminForceEruptCommand(CompositeCommand parent) {
        super(parent, "forceerupt");
    }

    @Override
    public void setup() {
        setParametersHelp("gusher.commands.admin.forceerupt.parameters");
        setDescription("gusher.commands.admin.forceerupt.description");
        setPermission("admin.forceerupt");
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
        if (addon.getGeyserEngine().forceErupt(island)) {
            user.sendMessage("gusher.commands.admin.forceerupt.success", TextVariables.NAME, args.get(0));
            return true;
        }
        user.sendMessage("gusher.commands.admin.forceerupt.failure");
        return false;
    }
}
