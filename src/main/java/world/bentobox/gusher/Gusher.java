package world.bentobox.gusher;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.World.Environment;
import org.bukkit.WorldCreator;
import org.bukkit.entity.SpawnCategory;
import org.bukkit.generator.ChunkGenerator;
import org.eclipse.jdt.annotation.NonNull;
import org.eclipse.jdt.annotation.Nullable;

import world.bentobox.bentobox.api.addons.GameModeAddon;
import world.bentobox.bentobox.api.configuration.Config;
import world.bentobox.bentobox.api.configuration.WorldSettings;
import world.bentobox.bentobox.api.flags.Flag;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.bentobox.managers.RanksManager;
import world.bentobox.gusher.commands.admin.AdminCommand;
import world.bentobox.gusher.commands.island.PlayerCommand;
import world.bentobox.gusher.cube.CubeListener;
import world.bentobox.gusher.cube.CubeManager;
import world.bentobox.gusher.cube.StashGui;
import world.bentobox.gusher.dataobjects.GusherIslandData;
import world.bentobox.gusher.dataobjects.IslandDataManager;
import world.bentobox.gusher.generators.VoidChunkGenerator;
import world.bentobox.gusher.geyser.GeyserEngine;
import world.bentobox.gusher.geyser.PhasesManager;
import world.bentobox.gusher.listeners.CatchListener;
import world.bentobox.gusher.util.Debug;

/**
 * Main Gusher class - a geyser-and-cube island game mode over the void.
 *
 * @author tastybento
 */
public class Gusher extends GameModeAddon {

    /** Suffix for the nether world */
    private static final String NETHER = "_nether";
    /** Suffix for the end world */
    private static final String THE_END = "_the_end";

    /** The addon settings */
    private Settings settings;
    /** The custom chunk generator for the Gusher void world */
    private VoidChunkGenerator chunkGenerator;
    /** The configuration object for settings */
    private final Config<Settings> configObject = new Config<>(this, Settings.class);
    /** Per-island Gusher data */
    private IslandDataManager islandDataManager;
    /** The island cube manager */
    private CubeManager cubeManager;
    /** The geyser engine */
    private GeyserEngine geyserEngine;
    /** The phases manager */
    private PhasesManager phasesManager;
    /** Debug logger */
    private Debug debug;
    /** Placeholder manager */
    private GusherPlaceholders placeholders;
    /** The sticky stash GUI */
    private StashGui stashGui;
    /** Catch streak tracker */
    private CatchListener catchListener;

    /**
     * Who may feed and shear the island cube (spec §4.1).
     */
    public final Flag CUBE_FEED = new Flag.Builder("GUSHER_CUBE_FEED", Material.SULFUR_CUBE_SPAWN_EGG)
            .mode(Flag.Mode.BASIC)
            .type(Flag.Type.PROTECTION)
            .defaultRank(RanksManager.MEMBER_RANK)
            .build();

    /**
     * Who may sacrifice items into the geyser pool (spec §4.1).
     */
    public final Flag SACRIFICE = new Flag.Builder("GUSHER_SACRIFICE", Material.POTENT_SULFUR)
            .mode(Flag.Mode.BASIC)
            .type(Flag.Type.PROTECTION)
            .defaultRank(RanksManager.MEMBER_RANK)
            .build();

    @Override
    public void onLoad() {
        // Save the default config from config.yml
        saveDefaultConfig();
        // Load settings from config.yml. This checks for issues with it too.
        if (loadSettings()) {
            // Chunk generator
            chunkGenerator = settings.isUseOwnGenerator() ? null : new VoidChunkGenerator(this);
            // Register commands
            playerCommand = new PlayerCommand(this);
            adminCommand = new AdminCommand(this);
            // Register protection flags
            getPlugin().getFlagsManager().registerFlag(this, CUBE_FEED);
            getPlugin().getFlagsManager().registerFlag(this, SACRIFICE);
        }
    }

    /**
     * Loads the settings from the config file.
     * @return true if settings were loaded successfully, false otherwise.
     */
    private boolean loadSettings() {
        settings = configObject.loadConfigObject();
        if (settings == null) {
            // Disable
            logError("Gusher settings could not load! Addon disabled.");
            setState(State.DISABLED);
            return false;
        }
        // Save the settings
        configObject.saveConfigObject(settings);
        return true;
    }

    @Override
    public void onEnable() {
        debug = new Debug(this);
        islandDataManager = new IslandDataManager(this);
        phasesManager = new PhasesManager(this);
        if (!phasesManager.load()) {
            logError("Gusher phases could not load! Addon disabled.");
            setState(State.DISABLED);
            return;
        }
        cubeManager = new CubeManager(this);
        registerListener(cubeManager);
        registerListener(new CubeListener(this));
        stashGui = new StashGui(this);
        registerListener(stashGui);
        geyserEngine = new GeyserEngine(this);
        registerListener(geyserEngine);
        geyserEngine.start();
        catchListener = new CatchListener(this);
        registerListener(catchListener);
        catchListener.start();
        // Register placeholders
        placeholders = new GusherPlaceholders(this, getPlugin().getPlaceholdersManager());
    }

    @Override
    public void onDisable() {
        if (catchListener != null) {
            catchListener.stop();
        }
        if (geyserEngine != null) {
            geyserEngine.stop();
        }
        if (islandDataManager != null) {
            islandDataManager.saveAll();
        }
    }

    @Override
    public void onReload() {
        if (islandDataManager != null) {
            islandDataManager.saveAll();
        }
        if (loadSettings()) {
            log("Reloaded Gusher settings");
        }
        if (phasesManager != null) {
            phasesManager.load();
        }
    }

    /**
     * @return the settings
     */
    public Settings getSettings() {
        return settings;
    }

    @Override
    public void createWorlds() {
        String worldName = settings.getWorldName().toLowerCase();
        if (getServer().getWorld(worldName) == null) {
            log("Creating Gusher world ...");
        }

        // Create the world if it does not exist
        islandWorld = getWorld(worldName, World.Environment.NORMAL, chunkGenerator);
        // Make the nether if it does not exist
        if (settings.isNetherGenerate()) {
            if (getServer().getWorld(worldName + NETHER) == null) {
                log("Creating Gusher's Nether...");
            }
            netherWorld = settings.isNetherIslands() ? getWorld(worldName, World.Environment.NETHER, chunkGenerator)
                    : getWorld(worldName, World.Environment.NETHER, null);
        }
        // Make the end if it does not exist
        if (settings.isEndGenerate()) {
            if (getServer().getWorld(worldName + THE_END) == null) {
                log("Creating Gusher's End World...");
            }
            endWorld = settings.isEndIslands() ? getWorld(worldName, World.Environment.THE_END, chunkGenerator)
                    : getWorld(worldName, World.Environment.THE_END, null);
        }
    }

    /**
     * Gets a world or generates a new world if it does not exist
     *
     * @param worldName2      - the overworld name
     * @param env             - the environment
     * @param chunkGenerator2 - the chunk generator. If <tt>null</tt> then the
     *                        generator will not be specified
     * @return world loaded or generated
     */
    private World getWorld(String worldName2, Environment env, VoidChunkGenerator chunkGenerator2) {
        // Set world name
        worldName2 = env.equals(World.Environment.NETHER) ? worldName2 + NETHER : worldName2;
        worldName2 = env.equals(World.Environment.THE_END) ? worldName2 + THE_END : worldName2;
        WorldCreator wc = WorldCreator.name(worldName2).environment(env);
        // Use custom generator if configured, otherwise default
        World w = settings.isUseOwnGenerator() ? wc.createWorld() : wc.generator(chunkGenerator2).createWorld();
        // Set spawn rates
        if (w != null) {
            setSpawnRates(w);
        }
        return w;
    }

    /**
     * Sets the spawn rates for a given world based on the addon's settings.
     * @param w The world to set spawn rates for.
     */
    private void setSpawnRates(World w) {
        if (getSettings().getSpawnLimitMonsters() > 0) {
            w.setSpawnLimit(SpawnCategory.MONSTER, getSettings().getSpawnLimitMonsters());
        }
        if (getSettings().getSpawnLimitAmbient() > 0) {
            w.setSpawnLimit(SpawnCategory.AMBIENT, getSettings().getSpawnLimitAmbient());
        }
        if (getSettings().getSpawnLimitAnimals() > 0) {
            w.setSpawnLimit(SpawnCategory.ANIMAL, getSettings().getSpawnLimitAnimals());
        }
        if (getSettings().getSpawnLimitWaterAnimals() > 0) {
            w.setSpawnLimit(SpawnCategory.WATER_ANIMAL, getSettings().getSpawnLimitWaterAnimals());
        }
        if (getSettings().getTicksPerAnimalSpawns() > 0) {
            w.setTicksPerSpawns(SpawnCategory.ANIMAL, getSettings().getTicksPerAnimalSpawns());
        }
        if (getSettings().getTicksPerMonsterSpawns() > 0) {
            w.setTicksPerSpawns(SpawnCategory.MONSTER, getSettings().getTicksPerMonsterSpawns());
        }
    }

    @Override
    public WorldSettings getWorldSettings() {
        return getSettings();
    }

    @Override
    public @Nullable ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
        return chunkGenerator;
    }

    @Override
    public void saveWorldSettings() {
        if (settings != null) {
            configObject.saveConfigObject(settings);
        }
    }

    /*
     * (non-Javadoc)
     *
     * @see world.bentobox.bentobox.api.addons.Addon#allLoaded()
     */
    @Override
    public void allLoaded() {
        // save settings. This will occur after all addons have loaded
        this.saveWorldSettings();
    }

    /**
     * Convenience access to an island's Gusher data.
     * @param island - island
     * @return Gusher island data
     */
    @NonNull
    public GusherIslandData getIslandData(@NonNull Island island) {
        return islandDataManager.get(island);
    }

    /**
     * @return the island data manager
     */
    public IslandDataManager getIslandDataManager() {
        return islandDataManager;
    }

    /**
     * @return the cube manager
     */
    public CubeManager getCubeManager() {
        return cubeManager;
    }

    /**
     * @return the geyser engine
     */
    public GeyserEngine getGeyserEngine() {
        return geyserEngine;
    }

    /**
     * @return the phases manager
     */
    public PhasesManager getPhasesManager() {
        return phasesManager;
    }

    /**
     * @return the placeholders manager
     */
    public GusherPlaceholders getGusherPlaceholders() {
        return placeholders;
    }

    /**
     * @return the stash GUI
     */
    public StashGui getStashGui() {
        return stashGui;
    }

    /**
     * @return the catch streak tracker
     */
    public CatchListener getCatchListener() {
        return catchListener;
    }

    /**
     * @return the debug logger
     */
    public Debug getDebug() {
        return debug;
    }

    /**
     * Set the addon's world. Used only for testing.
     * @param world world
     */
    public void setIslandWorld(World world) {
        this.islandWorld = world;
    }

    /**
     * Sets the addon's settings. Used only for testing.
     * @param settings The settings to set.
     */
    public void setSettings(Settings settings) {
        this.settings = settings;
    }
}
