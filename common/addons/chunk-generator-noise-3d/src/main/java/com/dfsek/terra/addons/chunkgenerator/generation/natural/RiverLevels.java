package com.dfsek.terra.addons.chunkgenerator.generation.natural;

import java.util.List;

import com.dfsek.terra.api.block.state.BlockState;
import com.dfsek.terra.api.noise.NoiseSampler;


/**
 * Stepped rivers ("river-levels"). The river runs where {@code |path(x, z)| < width} (the same noise the pack uses to
 * place its river biomes). Its water level follows the surrounding terrain in steps:
 * {@code L = max(seaLevel, floor(smoothedHeight / step) * step)}, so every stretch is flat and a waterfall appears
 * where L drops a step. Above {@code sourceHeight} there is no river, and below it the channel narrows over
 * {@code sourceFade} blocks: that is the spring.
 * <p>
 * Each column gets a {@link Profile}: channel columns are solid up to the bed, water from bed+1 to L and air above;
 * bank columns are solid at least up to L (so water never touches air at its side) and capped by 1-block terraces
 * that rise from L towards the natural terrain.
 *
 * @param biomeTag     only columns whose biome has this tag get a river
 * @param step         height of each level step, in blocks
 * @param path         2D sampler; the river centre is where it crosses 0
 * @param width        channel edge, in units of |path|
 * @param height       2D sampler giving the terrain height around the river
 * @param smoothRadius radius in blocks of the 9-point average of {@code height} before stepping
 * @param seaLevel     lowest water level (rivers end in the sea)
 * @param sourceHeight no river at or above this smoothed height
 * @param sourceFade   blocks below {@code sourceHeight} over which the channel narrows to nothing
 * @param depth        bed depth below L at the channel centre
 * @param bankWidth    width in blocks of the terraced banks outside the channel (at least 2)
 * @param terraceWidth width in blocks of each 1-block bank terrace
 * @param bedBlocks    blocks of the river bed (picked per block by hash); empty = the biome's own palette
 */
public record RiverLevels(String biomeTag, int step, NoiseSampler path, double width, NoiseSampler height, int smoothRadius,
                          int seaLevel, int sourceHeight, int sourceFade, int depth, int bankWidth, int terraceWidth,
                          List<BlockState> bedBlocks) {

    /** What one column looks like. {@link #NONE} for columns outside the river and its banks. */
    public record Profile(boolean channel, int level, int bed, int cap, int centreX, int centreZ) {
        public static final Profile NONE = new Profile(false, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, 0, 0);

        public boolean active() {
            return level != Integer.MIN_VALUE;
        }

        /** Highest y that must be solid: the bed in the channel, the water level on the banks. */
        public int solidTop() {
            return channel ? bed : level;
        }

        public boolean water(int y) {
            return channel && y > bed && y <= level;
        }

        /** Must this y be air (above the water in the channel, or above the bank terrace)? */
        public boolean forcedAir(int y) {
            return channel ? y > level : y > cap;
        }
    }

    public double smoothedHeight(long seed, int x, int z) {
        int r = smoothRadius;
        if(r <= 0) return height.noise(seed, x, z);
        double sum = 0;
        for(int dx = -r; dx <= r; dx += r) {
            for(int dz = -r; dz <= r; dz += r) {
                sum += height.noise(seed, x + dx, z + dz);
            }
        }
        return sum / 9;
    }

    public int waterLevel(double smoothedHeight) {
        return Math.max(seaLevel, (int) Math.floor(smoothedHeight / step) * step);
    }

    /** Channel edge at this height: narrows to 0 approaching the source. */
    public double widthAt(double smoothedHeight) {
        if(smoothedHeight >= sourceHeight) return 0;
        double fade = sourceFade <= 0 ? 1 : (sourceHeight - smoothedHeight) / sourceFade;
        return width * Math.min(1, fade);
    }

    public Profile profile(long seed, int x, int z) {
        return profile(seed, x, z, true);
    }
    
    private Profile profile(long seed, int x, int z, boolean checkNeighbours) {
        double signed = path.noise(seed, x, z);
        double p = Math.abs(signed);
        // Gradient of the signed path, per block: turns path units into blocks and points across the river.
        double gx = (path.noise(seed, x + 1, z) - path.noise(seed, x - 1, z)) * 0.5;
        double gz = (path.noise(seed, x, z + 1) - path.noise(seed, x, z - 1)) * 0.5;
        double g2 = gx * gx + gz * gz;
        double gradient = Math.max(1e-9, Math.sqrt(g2));
        // Cheap reject before sampling the height: farther than the widest possible channel plus its banks.
        if((p - width) / gradient >= Math.max(2, bankWidth)) return Profile.NONE;
        
        // The level is taken at the river centre line (one Newton step from this column), so a whole cross-section
        // - channel and both banks - shares one water level and the steps only happen along the river.
        int centreX = x, centreZ = z;
        if(g2 > 1e-18) {
            centreX = (int) Math.round(x - signed * gx / g2);
            centreZ = (int) Math.round(z - signed * gz / g2);
        }
        double h = smoothedHeight(seed, centreX, centreZ);
        double w = widthAt(h);
        if(w <= 0) return Profile.NONE;
        int level = waterLevel(h);

        if(p < w) {
            double t = NaturalMath.smoothstep(1 - p / w); // 0 at the edge, 1 in the centre
            int bed = level - 1 - (int) Math.round((depth - 1) * t);
            return new Profile(true, level, bed, level, centreX, centreZ);
        }
        double distance = (p - w) / gradient; // blocks outside the channel edge
        int banks = Math.max(2, bankWidth);
        if(distance >= banks) return Profile.NONE;
        int fill = level;
        if(checkNeighbours && distance < 3) {
            // Where a level step crosses the river, a bank column can touch channel water of the upper level:
            // fill it up to the highest level among the channels next to it.
            int[][] sides = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };
            for(int[] side : sides) {
                Profile neighbour = profile(seed, x + side[0], z + side[1], false);
                if(neighbour.channel()) fill = Math.max(fill, neighbour.level());
            }
        }
        int cap = Math.max(fill + 1, level + 1 + (int) Math.floor(distance / Math.max(1, terraceWidth)));
        return new Profile(false, fill, fill, cap, centreX, centreZ);
    }

    /** Bed block at a position, or null to use the biome palette. */
    public BlockState bedBlock(int x, int y, int z) {
        if(bedBlocks.isEmpty()) return null;
        long h = (x * 3129871L) ^ (z * 116129781L) ^ (long) y * 0x9E3779B97F4A7C15L;
        h ^= h >>> 29;
        return bedBlocks.get((int) Math.floorMod(h, (long) bedBlocks.size()));
    }
}
