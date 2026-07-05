package world.bentobox.gusher.generators;

import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.bukkit.World;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.ChunkGenerator;

import world.bentobox.gusher.Gusher;

/**
 * Generates the empty void world that Gusher islands live in.
 *
 * @author tastybento
 */
public class VoidChunkGenerator extends ChunkGenerator {

    /**
     * @param addon - addon
     */
    public VoidChunkGenerator(Gusher addon) {
        super();
    }

    @SuppressWarnings("deprecation")
    public ChunkData generateChunks(World world) {
        return createChunkData(world);
    }

    /**
     * @deprecated Paper 1.19+ uses the new ChunkGenerator API; override
     *     {@link #generateChunks(World)} instead.
     */
    @Override
    @Deprecated(since = "1.19", forRemoval = true)
    public ChunkData generateChunkData(World world, Random random, int chunkX, int chunkZ, BiomeGrid biomeGrid) {
        return generateChunks(world);
    }

    // This needs to be set to return true to override minecraft's default behavior
    @Override
    public boolean canSpawn(World world, int x, int z) {
        return true;
    }

    @Override
    public List<BlockPopulator> getDefaultPopulators(final World world) {
        return Collections.emptyList();
    }
}
