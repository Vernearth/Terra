package com.dfsek.terra.addons.biome.extrusion.extrusions;

import java.util.Collection;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import com.dfsek.terra.addons.biome.extrusion.api.Extrusion;
import com.dfsek.terra.addons.biome.extrusion.api.ReplaceableBiome;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.util.Range;
import com.dfsek.terra.api.util.collection.ProbabilityCollection;
import com.dfsek.terra.api.world.biome.Biome;


/**
 * Sets biomes at locations based on a sampler.
 */
public class SetExtrusion implements Extrusion {
    private final NoiseSampler sampler;

    private final Range range;

    private final ProbabilityCollection<ReplaceableBiome> biomes;

    public SetExtrusion(NoiseSampler sampler, Range range, ProbabilityCollection<ReplaceableBiome> biomes) {
        this.sampler = sampler;
        this.range = range;
        this.biomes = biomes;
    }

    @Override
    public Biome extrude(Biome original, int x, int y, int z, long seed) {
        return range.ifInRange(y, () -> biomes.get(sampler, x, y, z, seed).get(original), original);
    }

    @Override
    public InColumn inColumn(int x, int z, long seed) {
        return new InColumn() {
            private int from, to;
            
            @Override
            public Biome extrude(Biome original, int y) {
                if(range.isInRange(y)) {
                    from = to = y;
                    return biomes.get(sampler, x, y, z, seed).get(original);
                }
                boolean below = y < range.getMin(), above = y >= range.getMax();
                from = below ? Integer.MIN_VALUE : above ? range.getMax() : y;
                to = below ? range.getMin() - 1 : above ? Integer.MAX_VALUE : y;
                return original;
            }
            
            @Override
            public int from() {
                return from;
            }
            
            @Override
            public int to() {
                return to;
            }
        };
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
}
