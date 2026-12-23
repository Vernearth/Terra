package com.dfsek.terra.addons.feature.distributor;

import org.junit.jupiter.api.Test;

import com.dfsek.terra.addons.feature.distributor.distributors.DensityDistributor;
import com.dfsek.terra.api.noise.NoiseSampler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


class DensityDistributorTest {
    private static NoiseSampler constant(double v) {
        return new NoiseSampler() {
            public double noise(long seed, double x, double y) { return v; }
            public double noise(long seed, double x, double y, double z) { return v; }
        };
    }
    
    private static int count(DensityDistributor d) {
        int n = 0;
        for(int x = -300; x < 300; x++) for(int z = -300; z < 300; z++) if(d.matches(x, z, 42)) n++;
        return n;
    }
    
    @Test
    void oneSpacedPointPerCellAndDensityScales() {
        int cells = (600 / 6) * (600 / 6);
        assertEquals(cells, count(new DensityDistributor(6, 2, constant(1), 0, 1, 7)), "full density: one point per cell");
        assertEquals(0, count(new DensityDistributor(6, 2, constant(0), 0, 1, 7)), "zero density: clearing");
        int half = count(new DensityDistributor(6, 2, constant(0.5), 0, 1, 7));
        assertTrue(Math.abs(half - cells / 2) < cells / 20, "half density gave " + half + " of " + cells);
        // margin 2 in a 6 cell: points only at offsets 0..3, so two neighbours are at least 3 blocks apart
        DensityDistributor d = new DensityDistributor(6, 2, constant(1), 0, 1, 7);
        for(int x = 0; x < 60; x++) for(int z = 0; z < 60; z++) {
            if(d.matches(x, z, 42)) assertTrue(Math.floorMod(x, 6) <= 3 && Math.floorMod(z, 6) <= 3);
        }
    }
}
