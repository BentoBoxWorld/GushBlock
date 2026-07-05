package world.bentobox.gusher.geyser;

/**
 * The per-island geyser state machine (spec §3.1):
 * IDLE → TELEGRAPH → ERUPTING → COOLDOWN → IDLE …
 *
 * @author tastybento
 */
public enum GeyserState {
    /** Waiting for the next eruption time. */
    IDLE,
    /** Rumbling and smoking; eruption imminent. */
    TELEGRAPH,
    /** Actively erupting: impulse, loot, plume. */
    ERUPTING,
    /** Brief quiet period after an eruption before rescheduling. */
    COOLDOWN
}
