package world.bentobox.gusher.commands.admin;

import java.util.List;
import java.util.UUID;

import world.bentobox.bentobox.api.commands.CompositeCommand;
import world.bentobox.bentobox.api.localization.TextVariables;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.bentobox.util.Util;
import world.bentobox.gusher.Gusher;
import world.bentobox.gusher.dataobjects.GusherIslandData;

/**
 * /gushadmin setcount &lt;player&gt; &lt;count&gt; - set an island's eruption
 * count (and therefore its phase).
 *
 * @author tastybento
 */
public class AdminSetCountCommand extends CompositeCommand {

    private Gusher addon;

    public AdminSetCountCommand(CompositeCommand parent) {
        super(parent, "setcount");
    }

    @Override
    public void setup() {
        setParametersHelp("gusher.commands.admin.setcount.parameters");
        setDescription("gusher.commands.admin.setcount.description");
        setPermission("admin.setphase");
        addon = getAddon();
    }

    @Override
    public boolean execute(User user, String label, List<String> args) {
        if (args.size() != 2) {
            showHelp(this, user);
            return false;
        }
        if (!Util.isInteger(args.get(1), true) || Integer.parseInt(args.get(1)) < 0) {
            user.sendMessage("general.errors.must-be-positive-number", TextVariables.NUMBER, args.get(1));
            return false;
        }
        long count = Long.parseLong(args.get(1));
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
        GusherIslandData data = addon.getIslandData(island);
        data.setEruptionCount(count);
        data.setPhaseIndex(addon.getPhasesManager().getPhaseIndex(count));
        addon.getIslandDataManager().save(island);
        user.sendMessage("gusher.commands.admin.setcount.success", TextVariables.NAME, args.get(0),
                TextVariables.NUMBER, String.valueOf(count), "[phase]",
                addon.getPhasesManager().getPhase(count).getName());
        return true;
    }
}
