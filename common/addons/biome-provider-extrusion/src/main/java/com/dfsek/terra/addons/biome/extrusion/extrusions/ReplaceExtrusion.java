package com.dfsek.terra.addons.biome.extrusion.extrusions;

import java.util.Collection;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import com.dfsek.terra.addons.biome.extrusion.api.Extrusion;
import com.dfsek.terra.addons.biome.extrusion.api.ReplaceableBiome;
import com.dfsek.terra.addons.biome.query.api.BiomeQueries;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.util.Range;
import com.dfsek.terra.api.util.collection.ProbabilityCollection;
import com.dfsek.terra.api.world.biome.Biome;


/**
 * Sets biomes at locations based on a sampler.
 */
public class ReplaceExtrusion implements Extrusion {
    private final NoiseSampler sampler;

    private final Range range;

    private final ProbabilityCollection<ReplaceableBiome> biomes;

    private final Predicate<Biome> hasTag;

    private final Skip skip;

    /**
     * Where a stage surely changes nothing: above a value of a sampler that changes at most so much from one height to the next.
     *
     * @param uniform below that value the places are balls, each with one biome in all of it
     */
    public record Skip(NoiseSampler sampler, double above, double change, boolean uniform) {
    }

    public ReplaceExtrusion(NoiseSampler sampler, Range range, ProbabilityCollection<ReplaceableBiome> biomes, String tag, Skip skip) {
        this.skip = skip;
        this.sampler = sampler;
        this.range = range;
        this.biomes = biomes;
        this.hasTag = BiomeQueries.has(tag);
    }

    @Override
    public Biome extrude(Biome original, int x, int y, int z, long seed) {
        if(hasTag.test(original)) {
            if(skip != null && range.isInRange(y) && skip.sampler().noise(seed, x, y, z) > skip.above()) return original;
            return range.ifInRange(y, () -> biomes.get(sampler, x, y, z, seed).get(original), original);
        }
        return original;
    }

    @Override
    public Collection<Biome> getBiomes() {
        return biomes
            .getContents()
            .stream()
            .filter(Predicate.not(ReplaceableBiome::isSelf))
            .map(ReplaceableBiome::get)
            .collect(Collectors.toSet());
    }

    @Override
    public Extrusion.InColumn inColumn(int x, int z, long seed) {
        return new Remembering(x, z, seed);
    }

    /**
     * Remembers from which height to which the biome is surely the same, and does not calculate the noise there again. Nothing is guessed:
     * where the noise can't tell, every block is calculated.
     */
    private final class Remembering implements Extrusion.InColumn {
        private static final int LEAP = 64;

        private final int x, z;
        private final long seed;
        private final double slope = sampler.maxSlope();

        private int low = 1, high = 0;
        private int from, to;
        private ReplaceableBiome found;

        private int knownY = Integer.MIN_VALUE;
        private double known;
        private int skipReach = 0, reach = 0, previous = Integer.MIN_VALUE;

        private Remembering(int x, int z, long seed) {
            this.x = x;
            this.z = z;
            this.seed = seed;
        }

        @Override
        public Biome extrude(Biome original, int y) {
            if(!hasTag.test(original)) {
                from = Integer.MIN_VALUE;
                to = Integer.MAX_VALUE;
                return original;
            }
            int bottom = range.getMin(), end = range.getMax();
            if(!range.isInRange(y)) {
                // Outside of a normal range all is the same up to its border.
                from = y < bottom ? Integer.MIN_VALUE : y >= end ? end : y;
                to = y < bottom ? bottom - 1 : y >= end ? Integer.MAX_VALUE : y;
                return original;
            }
            if(y < low || y > high) find(y);
            from = Math.max(low, bottom);
            to = Math.min(high, end - 1);
            return found == null ? original : found.get(original);
        }

        @Override
        public int from() {
            return from;
        }

        @Override
        public int to() {
            return to;
        }

        /** Finds the biome at a height, and from where to where it is the same. */
        private void find(int y) {
            // Which way the column is being read: what is found should reach as far as possible there.
            boolean up = previous == Integer.MIN_VALUE ? y - range.getMin() < range.getMax() - y : y > previous;
            previous = y;
            if(skip != null) {
                // A place further on says as much about this one, and more about what comes next.
                int at = ahead(y, up, skipReach);
                double over = skip.sampler().noise(seed, x, at, z) - skip.above();
                if(!clear(y, at, over) && (at == y || !clear(y, y, over = skip.sampler().noise(seed, x, y, z) - skip.above()))) {
                    skipReach = 0;
                    if(skip.uniform() && over < 0) {
                        double value = sampler.noise(seed, x, y, z);
                        found = biomes.at(value);
                        low = high = y;
                        for(int leap = LEAP; leap >= 4; leap /= 4) {
                            int other = up ? y + leap : y - leap;
                            if(skip.sampler().noise(seed, x, other, z) < skip.above() && sampler.noise(seed, x, other, z) == value) {
                                low = Math.min(y, other);
                                high = Math.max(y, other);
                                break;
                            }
                        }
                        return;
                    }
                } else return;
            }
            if(slope != Double.POSITIVE_INFINITY) {
                int at = ahead(y, up, reach);
                if(!near(y, at) && at != y) near(y, y);
                return;
            }
            double value = y == knownY ? known : sampler.noise(seed, x, y, z);
            found = biomes.at(value);
            low = high = y;
            if(!sampler.sameBetween(y, y, value, value)) return;
            for(int leap = LEAP; leap >= 4; leap /= 4) {
                int other = up ? y + leap : y - leap;
                double end = sampler.noise(seed, x, other, z);
                if(sampler.sameBetween(y, other, value, end)) {
                    low = Math.min(y, other);
                    high = Math.max(y, other);
                    knownY = other;
                    known = end;
                    return;
                }
            }
        }

        private int ahead(int y, boolean up, int blocks) {
            return up ? Math.min(range.getMax() - 1, y + blocks) : Math.max(range.getMin(), y - blocks);
        }

        /** Whether the stage surely changes nothing from one height to another, and how far around the second one. */
        private boolean clear(int y, int at, double over) {
            if(!(over > 1e-9)) return false;
            int blocks = (int) Math.min(1000, (over - 1e-9) / skip.change());
            if(blocks < Math.abs(y - at)) return false;
            found = null;
            low = at - blocks;
            high = at + blocks;
            skipReach = blocks * 3 / 4;
            return true;
        }

        /** The same for a noise that changes slowly. */
        private boolean near(int y, int at) {
            double value = sampler.noise(seed, x, at, z);
            int blocks = Math.max(0, (int) Math.min(1000, (biomes.margin(value) - 1e-9) / slope));
            reach = blocks * 3 / 4;
            if(blocks < Math.abs(y - at)) return false;
            found = biomes.at(value);
            low = at - blocks;
            high = at + blocks;
            return true;
        }
    }
}
