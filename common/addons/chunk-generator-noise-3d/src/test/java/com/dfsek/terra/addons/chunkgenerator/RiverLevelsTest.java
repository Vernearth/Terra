package com.dfsek.terra.addons.chunkgenerator;

import org.junit.jupiter.api.Test;

import java.util.List;

import com.dfsek.terra.addons.chunkgenerator.generation.natural.RiverLevels;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.RiverLevels.Profile;
import com.dfsek.terra.api.noise.NoiseSampler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;


class RiverLevelsTest {
    private static NoiseSampler of(java.util.function.DoubleBinaryOperator f) {
        return new NoiseSampler() {
            public double noise(long seed, double x, double y) { return f.applyAsDouble(x, y); }
            public double noise(long seed, double x, double y, double z) { return f.applyAsDouble(x, z); }
        };
    }

    /** A winding river along z = 40*sin(x/60); terrain rising from 50 at x=-400 to 200 at x=+400 with hills. */
    private static RiverLevels rivers() {
        NoiseSampler path = of((x, z) -> (z - 40 * Math.sin(x / 60)) * 0.004);
        NoiseSampler height = of((x, z) -> 125 + x * 0.19 + 6 * Math.sin(z / 23) * Math.cos(x / 31));
        return new RiverLevels("RIVER_LEVELS", 4, path, 0.04, height, 6, 62, 150, 24, 4, 8, 3, List.of());
    }

    @Test
    void levelsAreStepsAboveSea() {
        RiverLevels r = rivers();
        assertEquals(62, r.waterLevel(10));
        assertEquals(62, r.waterLevel(62.9));
        assertEquals(64, r.waterLevel(65.9));
        assertEquals(100, r.waterLevel(103.99));
        for(int x = -400; x < 400; x += 7) {
            Profile p = r.profile(1, x, (int) Math.round(40 * Math.sin(x / 60.0)));
            if(!p.active()) continue;
            assertTrue(p.level() >= 62 && (p.level() == 62 || p.level() % 4 == 0), "level " + p.level());
        }
    }

    @Test
    void channelProfileAndSource() {
        RiverLevels r = rivers();
        // centre is deepest, edge has at least 1 block of water
        Profile centre = r.profile(1, -300, (int) Math.round(40 * Math.sin(-300 / 60.0)));
        assertTrue(centre.channel());
        assertEquals(centre.level() - 4, centre.bed());
        for(int dz = -9; dz <= 9; dz++) {
            Profile p = r.profile(1, -300, (int) Math.round(40 * Math.sin(-300 / 60.0)) + dz);
            if(p.channel()) {
                assertTrue(p.bed() < p.level() && p.bed() >= p.level() - 4, "bed " + p.bed() + " level " + p.level());
            }
        }
        // spring: no river at or above source height (x ~ +130 gives ~150)
        for(int x = 140; x < 400; x += 5) {
            assertFalse(r.profile(1, x, (int) Math.round(40 * Math.sin(x / 60.0))).active(), "river above source at " + x);
        }
    }

    @Test
    void banksTerraceOneBlockAtATime() {
        RiverLevels r = rivers();
        int x = -250;
        int centre = (int) Math.round(40 * Math.sin(x / 60.0));
        int previousCap = Integer.MIN_VALUE;
        for(int dz = 0; dz < 30; dz++) {
            Profile p = r.profile(1, x, centre + dz);
            if(!p.active() || p.channel()) continue;
            assertTrue(p.cap() > p.level(), "bank must stay above the water");
            if(previousCap != Integer.MIN_VALUE) {
                assertTrue(p.cap() - previousCap <= 1, "terrace jumped " + previousCap + " -> " + p.cap());
            }
            previousCap = p.cap();
        }
    }

    /**
     * Every water block must have water or solid on its four sides and below. The only allowed exception is a
     * waterfall: the neighbour is also river, at a lower level.
     */
    @Test
    void waterIsContained() {
        RiverLevels r = rivers();
        int minX = -400, maxX = 400, minZ = -80, maxZ = 80;
        Profile[][] grid = new Profile[maxX - minX][maxZ - minZ];
        for(int x = minX; x < maxX; x++) for(int z = minZ; z < maxZ; z++) grid[x - minX][z - minZ] = r.profile(1, x, z);
        int water = 0, falls = 0;
        int[][] sides = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };
        for(int x = 1; x < grid.length - 1; x++) {
            for(int z = 1; z < grid[0].length - 1; z++) {
                Profile p = grid[x][z];
                if(!p.channel()) continue;
                assertTrue(p.bed() < p.level());
                for(int y = p.bed() + 1; y <= p.level(); y++) {
                    water++;
                    for(int[] s : sides) {
                        Profile n = grid[x + s[0]][z + s[1]];
                        boolean ok = n.water(y) || (n.active() && y <= n.solidTop());
                        if(!ok && n.channel() && n.level() < p.level()) {
                            falls++;
                            ok = true;
                        }
                        assertTrue(ok, "loose water at " + (x + minX) + "," + y + "," + (z + minZ) + " next to " + n);
                    }
                }
            }
        }
        assertTrue(water > 1000, "river too small: " + water);
        assertTrue(falls > 0, "expected waterfalls where the level steps down");
    }
}
