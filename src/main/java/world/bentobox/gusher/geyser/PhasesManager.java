package world.bentobox.gusher.geyser;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.bukkit.configuration.file.YamlConfiguration;
import org.eclipse.jdt.annotation.NonNull;

import world.bentobox.gusher.Gusher;

/**
 * Loads and serves the phase list from {@code <data>/phases/*.yml}
 * (spec §5). Files are hot-reloadable via /gushadmin reload. Mirrors the
 * AOneBlock oneblocks.yml philosophy: one YAML per phase, server owners edit
 * freely.
 *
 * @author tastybento
 */
public class PhasesManager {

    /** Bundled default phase files, copied out on first run. */
    private static final List<String> DEFAULT_PHASES = List.of(
            "phases/0_fumarole.yml",
            "phases/1_hot_spring.yml",
            "phases/2_geyser.yml",
            "phases/3_caldera.yml",
            "phases/4_supervolcano.yml");

    private final Gusher addon;

    /** Phases sorted ascending by threshold. First entry has threshold 0. */
    private final List<Phase> phases = new ArrayList<>();

    public PhasesManager(Gusher addon) {
        this.addon = addon;
    }

    /**
     * Copy bundled defaults (never overwriting) and load all phase files.
     *
     * @return true if at least one phase loaded
     */
    public boolean load() {
        File dir = new File(addon.getDataFolder(), "phases");
        if (!dir.exists()) {
            DEFAULT_PHASES.forEach(res -> addon.saveResource(res, false));
        }
        phases.clear();
        File[] files = dir.listFiles((d, n) -> n.endsWith(".yml"));
        if (files != null) {
            for (File file : files) {
                YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
                Phase phase = Phase.parse(config);
                if (phase == null) {
                    addon.logError("Invalid phase file (needs name and threshold): " + file.getName());
                } else if (phase.getLoot().isEmpty()) {
                    addon.logError("Phase " + phase.getName() + " has no valid loot entries - skipping "
                            + file.getName());
                } else {
                    phases.add(phase);
                }
            }
        }
        phases.sort(Comparator.comparingLong(Phase::getThreshold));
        if (phases.isEmpty()) {
            addon.logError("No phases loaded from " + dir.getPath() + " - geyser loot will be empty!");
            return false;
        }
        if (phases.get(0).getThreshold() > 0) {
            addon.logWarning("First phase " + phases.get(0).getName() + " has threshold "
                    + phases.get(0).getThreshold() + " > 0; islands below it use it anyway");
        }
        addon.log("Loaded " + phases.size() + " phases: "
                + phases.stream().map(p -> p.getName() + "@" + p.getThreshold()).toList());
        return true;
    }

    /**
     * The phase an island with the given eruption count is in.
     *
     * @param eruptionCount the island's lifetime eruption count
     * @return the active phase
     */
    @NonNull
    public Phase getPhase(long eruptionCount) {
        Phase result = phases.get(0);
        for (Phase phase : phases) {
            if (phase.getThreshold() <= eruptionCount) {
                result = phase;
            } else {
                break;
            }
        }
        return result;
    }

    /**
     * Index of the active phase for an eruption count (0-based).
     *
     * @param eruptionCount the island's lifetime eruption count
     * @return phase index
     */
    public int getPhaseIndex(long eruptionCount) {
        int index = 0;
        for (int i = 0; i < phases.size(); i++) {
            if (phases.get(i).getThreshold() <= eruptionCount) {
                index = i;
            } else {
                break;
            }
        }
        return index;
    }

    /**
     * @return the loaded phases, ascending by threshold (do not mutate)
     */
    @NonNull
    public List<Phase> getPhases() {
        return phases;
    }
}
