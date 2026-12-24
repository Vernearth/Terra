package com.dfsek.terra.addons.biome.extrusion;

import com.dfsek.terra.addons.biome.extrusion.api.Extrusion;
import com.dfsek.terra.api.util.Column;
import com.dfsek.terra.api.util.function.IntIntObjConsumer;
import com.dfsek.terra.api.world.biome.Biome;


/**
 * A column that is asked for by the terrain and then by every stage, in other threads too: what is in it is calculated once, the first
 * time that somebody wants it. Two threads can both do it, they find the same.
 */
class BaseBiomeColumn implements Column<Biome> {
    private final BiomeExtrusionProvider biomeProvider;
    private final Biome base;
    private final int min;
    private final int max;
    
    private final int x;
    private final int z;
    private final long seed;
    private Runs runs;
    
    /** Each biome with the first block above it. */
    private record Runs(int[] ends, Biome[] biomes) {
    }
    
    protected BaseBiomeColumn(BiomeExtrusionProvider biomeProvider, Biome base, int min, int max, int x, int z, long seed) {
        this.biomeProvider = biomeProvider;
        this.base = base;
        this.min = min;
        this.max = max;
        this.x = x;
        this.z = z;
        this.seed = seed;
    }
    
    private Runs runs() {
        Runs known = runs;
        return known == null ? runs = find() : known;
    }
    
    private Runs find() {
        Extrusion.InColumn[] extrusions = biomeProvider.inColumn(x, z, seed);
        int[] ends = new int[4];
        Biome[] biomes = new Biome[4];
        int count = 0;
        for(int y = min; y < max; ) {
            Biome biome = base;
            int to = Integer.MAX_VALUE;
            for(Extrusion.InColumn extrusion : extrusions) {
                biome = extrusion.extrude(biome, y);
                to = Math.min(to, extrusion.to());
            }
            y = to >= max ? max : to + 1;
            if(count > 0 && biomes[count - 1].equals(biome)) {
                ends[count - 1] = y;
                continue;
            }
            if(count == ends.length) {
                ends = java.util.Arrays.copyOf(ends, count * 2);
                biomes = java.util.Arrays.copyOf(biomes, count * 2);
            }
            ends[count] = y;
            biomes[count++] = biome;
        }
        return new Runs(java.util.Arrays.copyOf(ends, count), java.util.Arrays.copyOf(biomes, count));
    }
    
    boolean isFor(int min, int max) {
        return this.min == min && this.max == max;
    }
    
    @Override
    public int getMinY() {
        return min;
    }
    
    @Override
    public int getMaxY() {
        return max;
    }
    
    @Override
    public int getX() {
        return x;
    }
    
    @Override
    public int getZ() {
        return z;
    }
    
    @Override
    public Biome get(int y) {
        if(y < min || y >= max) return biomeProvider.extrude(base, x, y, z, seed);
        Runs runs = runs();
        int at = 0;
        while(y >= runs.ends[at]) at++;
        return runs.biomes[at];
    }
    
    @Override
    public void forRanges(int resolution, IntIntObjConsumer<Biome> consumer) {
        if(resolution != 1) {
            Column.super.forRanges(resolution, consumer);
            return;
        }
        Runs runs = runs();
        int from = min;
        for(int i = 0; i < runs.ends.length; i++) {
            consumer.accept(from, runs.ends[i], runs.biomes[i]);
            from = runs.ends[i];
        }
    }
}
