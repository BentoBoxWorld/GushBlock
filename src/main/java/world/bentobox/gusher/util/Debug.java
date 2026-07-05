package world.bentobox.gusher.util;

import java.util.function.Supplier;

import world.bentobox.gusher.Gusher;

/**
 * Debug logger for Gusher. Gated by the {@code debug} config flag so in-game
 * testers can flip it on and share logs around the risky areas flagged in
 * docs/API_VERIFICATION.md (geyser scheduling, vanilla eruption suppression,
 * loot cleanup, cube persistence and feeding).
 *
 * @author tastybento
 */
public class Debug {

    private final Gusher addon;

    public Debug(Gusher addon) {
        this.addon = addon;
    }

    /**
     * @return true if debug logging is enabled in config
     */
    public boolean isEnabled() {
        return addon.getSettings() != null && addon.getSettings().isDebug();
    }

    /**
     * Log a debug line if debugging is enabled.
     * @param message message to log
     */
    public void log(String message) {
        if (isEnabled()) {
            addon.log("[Gusher DEBUG] " + message);
        }
    }

    /**
     * Log a lazily-built debug line if debugging is enabled. Use when building
     * the message is itself costly (e.g. per-tick paths).
     * @param message message supplier
     */
    public void log(Supplier<String> message) {
        if (isEnabled()) {
            addon.log("[Gusher DEBUG] " + message.get());
        }
    }
}
