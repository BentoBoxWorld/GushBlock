package world.bentobox.gusher.commands.island;

import java.util.List;

import world.bentobox.bentobox.api.commands.CompositeCommand;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.gusher.Gusher;

/**
 * /gush stash - open the sticky stash GUI (spec §7), the alternative to
 * shearing the cube.
 *
 * @author tastybento
 */
public class IslandStashCommand extends CompositeCommand {

    private Gusher addon;

    public IslandStashCommand(CompositeCommand islandCommand, String label, String[] aliases) {
        super(islandCommand, label, aliases);
    }

    @Override
    public void setup() {
        setDescription("gusher.commands.stash.description");
        setOnlyPlayer(true);
        setPermission("island.stash");
        addon = getAddon();
    }

    @Override
    public boolean canExecute(User user, String label, List<String> args) {
        return getIslands().getIsland(getWorld(), user) != null;
    }

    @Override
    public boolean execute(User user, String label, List<String> args) {
        var island = getIslands().getIsland(getWorld(), user);
        if (island == null) {
            user.sendMessage("general.errors.no-island");
            return false;
        }
        addon.getStashGui().open(user.getPlayer(), island);
        return true;
    }
}
