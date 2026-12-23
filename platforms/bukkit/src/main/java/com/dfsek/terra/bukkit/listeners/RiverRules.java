package com.dfsek.terra.bukkit.listeners;

import com.dfsek.terra.api.world.landscape.Relief;


/**
 * What water may do where the pack made a river that goes down in layers. It only knows numbers, so that the preview can let the water of
 * the game run against it without a server.
 */
public final class RiverRules {
    /** The game decides. */
    public static final int FREE = -1;
    /** The block stays as it is. */
    public static final int KEEP = -2;
    private static final int[][] SIDES = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };

    private final Relief relief;
    private final long seed;

    public RiverRules(Relief relief, long seed) {
        this.relief = relief;
        this.seed = seed;
    }

    private int layers(int x, int z) {
        return relief.layers(seed, x, z);
    }

    private static int top(int layers) {
        return -Math.floorDiv(-layers, 8);
    }

    /** The level that the water has in this place of the surface, or {@link #FREE} where the surface is not. */
    public int surface(int x, int y, int z) {
        int own = layers(x, z);
        return own != Relief.DRY && y == top(own) ? top(own) * 8 - own : FREE;
    }

    /** The highest block of water of a column, with the fall that comes down in it from the one next to it. */
    private int fall(int x, int z, int own) {
        int highest = own;
        for(int[] side : SIDES) {
            int near = layers(x + side[0], z + side[1]);
            if(near != Relief.DRY && near - own >= 8) highest = Math.max(highest, near);
        }
        return top(highest);
    }

    /** The game wants another level in a block of water, or none: the level it gets, {@link #KEEP} or {@link #FREE}. */
    public int change(int x, int y, int z, int level) {
        int own = layers(x, z);
        if(own == Relief.DRY) return FREE;
        int top = top(own);
        if(y < top || y > top && y > fall(x, z, own)) return FREE;
        // In the surface only the height that belongs there stays. What was put there by hand goes back to it.
        if(y == top && level != top * 8 - own) return top * 8 - own;
        return KEEP;
    }

    /** Whether water may run from a block to the one next to it or under it. */
    public boolean flows(int fromX, int fromY, int fromZ, int x, int y, int z) {
        int own = layers(x, z), source = layers(fromX, fromZ);
        if(own == Relief.DRY || source == Relief.DRY) return true;
        int top = top(own);
        if(y < top) return true;
        // The step to the next layer: the air over the river stays air
        return y != top && (fromY > top(source) || y <= fall(x, z, own));
    }
}
