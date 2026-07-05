package world.bentobox.gusher;

import world.bentobox.bentobox.api.addons.Addon;
import world.bentobox.bentobox.api.addons.Pladdon;

/**
 * Pladdon wrapper so Gusher can load as a standard Bukkit plugin.
 */
public class GusherPladdon extends Pladdon {

    private Addon addon;

    @Override
    public Addon getAddon() {
        if (addon == null) {
            addon = new Gusher();
        }
        return addon;
    }
}
