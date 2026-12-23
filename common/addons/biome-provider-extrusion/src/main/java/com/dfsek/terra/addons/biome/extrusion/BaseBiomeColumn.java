package com.dfsek.terra.addons.biome.extrusion;

import com.dfsek.terra.addons.biome.extrusion.api.Extrusion;
import com.dfsek.terra.api.util.Column;
import com.dfsek.terra.api.world.biome.Biome;


class BaseBiomeColumn implements Column<Biome> {
    private final BiomeExtrusionProvider biomeProvider;
    private final Biome base;
    private final int min;
    private final int max;

    private final int x;
    private final int z;
    private final long seed;
    private Extrusion.InColumn[] extrusions;
    /** From and to which height the biome is the last one. */
    private int from = 1, to = 0;
    private Biome last;

    protected BaseBiomeColumn(BiomeExtrusionProvider biomeProvider, Biome base, int min, int max, int x, int z, long seed) {
        this.biomeProvider = biomeProvider;
        this.base = base;
        this.min = min;
        this.max = max;
        this.x = x;
        this.z = z;
        this.seed = seed;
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
        if(y >= from && y <= to) return last;
        if(extrusions == null) extrusions = biomeProvider.inColumn(x, z, seed);
        Biome biome = base;
        int low = Integer.MIN_VALUE, high = Integer.MAX_VALUE;
        for(Extrusion.InColumn extrusion : extrusions) {
            biome = extrusion.extrude(biome, y);
            low = Math.max(low, extrusion.from());
            high = Math.min(high, extrusion.to());
        }
        from = low;
        to = high;
        return last = biome;
    }
}
