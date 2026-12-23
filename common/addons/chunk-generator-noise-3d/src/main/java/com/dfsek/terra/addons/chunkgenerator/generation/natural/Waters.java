package com.dfsek.terra.addons.chunkgenerator.generation.natural;

import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.noise.NoiseSampler;
import org.jetbrains.annotations.Nullable;


/**
 * Lakes and rivers at any height, with falls between them.
 * <p>
 * The sampler gives the height of the water of each column, or anything below the world where there is none. A pool is still water; in the
 * column in front of a higher one the first block is flowing water and the ones below it falling water, and a dry column next to water rises
 * to hold it. No water ever has air at its side or under it.
 * <p>
 * With layers, a river goes down an eighth of a block at a time: its surface is still water, then the 7 lower heights of flowing water, then
 * still water again a block below. Only a difference of a whole block is a fall. The game would not leave these heights as they are when it
 * looks at them again, so the platform has to hold them ({@link com.dfsek.terra.api.world.landscape.Relief#layers}). Without layers two pools
 * that touch must be at least 2 blocks apart, or the game would join them.
 */
public final class Waters {
    public static final int NONE = Integer.MIN_VALUE;
    /** Blocks from the surface of the water down that no cave opens: more than any lake is deep. */
    private static final int SHELL = 26;

    private final NoiseSampler level;
    private final boolean layered;
    private final BlockState still, falling;
    /** By how many eighths they are lower than a full block. */
    private final BlockState[] flowing = new BlockState[8];

    public Waters(NoiseSampler level, boolean layered, Platform platform) {
        this.level = level;
        this.layered = layered;
        this.still = platform.getWorldHandle().createBlockState("minecraft:water[level=0]");
        this.falling = platform.getWorldHandle().createBlockState("minecraft:water[level=8]");
        for(int i = 0; i < 8; i++) flowing[i] = platform.getWorldHandle().createBlockState("minecraft:water[level=" + i + "]");
    }

    /** The height of the water of a column in eighths of a block, or {@link #NONE}. */
    public int layers(long seed, int x, int z, int minY) {
        double height = level.noise(seed, x, z);
        return height > minY + SHELL ? layered ? (int) Math.round(height * 8) : (int) Math.floor(height) * 8 : NONE;
    }

    /** The highest block of water of a column, or {@link #NONE}. */
    public int level(long seed, int x, int z, int minY) {
        return block(layers(seed, x, z, minY));
    }

    private static int block(int layers) {
        return layers == NONE ? NONE : -Math.floorDiv(-layers, 8);
    }

    /** The columns of a chunk that have to do with water, or null when it has none. */
    public @Nullable Chunk chunk(long seed, int minX, int minZ, int minY) {
        int[] levels = new int[18 * 18];
        boolean any = false;
        for(int x = 0; x < 18; x++) for(int z = 0; z < 18; z++) {
            int layers = levels[x * 18 + z] = layers(seed, minX + x - 1, minZ + z - 1, minY);
            any |= layers != NONE;
        }
        return any ? new Chunk(levels) : null;
    }

    public final class Chunk {
        /** In eighths of a block. */
        private final int[] levels;
        private int own, lower, lip, lowest;
        private BlockState edge;

        private Chunk(int[] levels) {
            this.levels = levels;
        }

        /** Goes to a column. False when there is no water in it nor next to it. */
        public boolean column(int x, int z) {
            int at = (x + 1) * 18 + z + 1, layers = levels[at];
            int highest = Math.max(Math.max(levels[at - 1], levels[at + 1]), Math.max(levels[at - 18], levels[at + 18]));
            own = block(layers);
            lower = layers == NONE ? 0 : own * 8 - layers;
            lip = block(highest);
            // Less than a block is a step of a river, not a fall
            if(own != NONE && lip != NONE && highest - layers < 8) lip = own;
            edge = lip == NONE ? still : flowing[Math.min(7, lip * 8 - highest + 1) & 7];
            if(own != NONE && lip > own) lower = 0;
            lowest = Integer.MAX_VALUE;
            for(int dx = -18; dx <= 18; dx += 18) for(int dz = -1; dz <= 1; dz++) {
                int near = levels[at + dx + dz];
                if(near != NONE) lowest = Math.min(lowest, block(near));
            }
            return lowest != Integer.MAX_VALUE;
        }

        /** The highest block that is not left as the terrain has it. */
        public int top() {
            return Math.max(own, lip);
        }

        /** Above the water of a pool there is nothing. */
        public boolean air(int y) {
            return own != NONE && y > top();
        }

        /** Water over the pool, that comes from a higher one. */
        public @Nullable BlockState fall(int y) {
            if(own == NONE || y <= own || y > lip) return null;
            return y == lip ? edge : falling;
        }

        /** Water of the pool itself. The surface always is, whatever the terrain says. */
        public boolean pool(int y, boolean solid) {
            return own != NONE && y <= own && (y == own || !solid);
        }

        /** What the block of the pool is when the biome puts this one there: in layers, if it is water and the highest. */
        public BlockState surface(int y, BlockState block) {
            return y == own && lower > 0 && block.matches(still) ? flowing[lower] : block;
        }

        /** Holds the water next to it: rock down to the ground, whatever the terrain says. The sea holds what is not higher than it. */
        public boolean dam(int y, int sea) {
            return own == NONE && y <= lip && lip > sea;
        }

        /** How high the ground has to be to hold the water next to it, or {@link #NONE}. */
        public int dam(int sea) {
            return own == NONE && lip > sea ? lip : NONE;
        }

        /** Whether a cave can open here. */
        public boolean caves(int y) {
            return y < lowest - SHELL;
        }

        public int level() {
            return own;
        }
    }
}
