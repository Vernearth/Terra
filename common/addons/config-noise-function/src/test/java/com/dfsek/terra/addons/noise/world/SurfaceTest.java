/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import com.dfsek.terra.addons.noise.paralithic.noise.SeedContext;
import com.dfsek.terra.api.world.landscape.Landscape;
import com.dfsek.terra.api.world.landscape.Relief;
import org.junit.jupiter.api.Test;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;


/** The words that say how a place is, on lands where the answer is known. South is where z grows. */
class SurfaceTest {
    private interface Land {
        int at(int x, int z);
    }

    private static Surface on(Land ground, Land water) {
        Landscape landscape = new Landscape(null, -64, 320);
        landscape.relief(new Relief() {
            @Override
            public int[] surfaces(long seed, int chunkX, int chunkZ) {
                return chunk(ground, chunkX, chunkZ);
            }

            @Override
            public int[] waters(long seed, int chunkX, int chunkZ, int[] surfaces) {
                return chunk(water, chunkX, chunkZ);
            }
        });
        return new Surface(landscape);
    }

    private static Surface on(Land ground) {
        return on(ground, (x, z) -> Relief.DRY);
    }

    private static int[] chunk(Land land, int chunkX, int chunkZ) {
        int[] all = new int[256];
        for(int x = 0; x < 16; x++) for(int z = 0; z < 16; z++) all[x << 4 | z] = land.at((chunkX << 4) + x, (chunkZ << 4) + z);
        return all;
    }

    private static double at(PlaceFunction word, int x, int z) {
        return word.eval(new SeedContext(1), x, z);
    }

    @Test
    void aPlainIsInTheMiddleOfEverything() {
        Surface plain = on((x, z) -> 80);
        assertEquals(0, at(plain.shade, 5, -7));
        assertEquals(0.5, at(plain.wind, 5, -7), 1e-9);
        assertEquals(99, at(plain.overWater, 5, -7));
        assertEquals(0, at(plain.slope, 5, -7));
    }

    @Test
    void theNorthSideOfAWallIsDarkAndTheSouthSideIsNot() {
        Surface wall = on((x, z) -> Math.abs(z) <= 4 ? 110 : 80);
        double north = at(wall.shade, 0, -6), south = at(wall.shade, 0, 6);
        assertTrue(north > 0.7, "north " + north);
        assertTrue(south < 0.15, "south " + south);
        assertTrue(at(wall.shade, 0, -40) < north, "darkest next to the wall");
        assertEquals(0, at(wall.shade, 0, 0), "nothing makes shade on the top");
    }

    @Test
    void eastAndWestGetTheSameShade() {
        Surface wall = on((x, z) -> Math.abs(x) <= 4 ? 110 : 80);
        assertEquals(at(wall.shade, -6, 0), at(wall.shade, 6, 0), 1e-9);
    }

    @Test
    void aCrestIsWindyAndAGullyIsCalm() {
        Surface ridge = on((x, z) -> 140 - Math.min(60, Math.abs(x))), gully = on((x, z) -> 80 + Math.min(60, Math.abs(x)));
        double crest = at(ridge.wind, 0, 0), bottom = at(gully.wind, 0, 0);
        assertTrue(crest > 0.8, "crest " + crest);
        assertTrue(bottom < 0.2, "gully " + bottom);
        assertTrue(at(ridge.wind, 20, 0) < crest, "less wind on the side");
    }

    @Test
    void waterIsFeltNearItAndNotAboveIt() {
        // A lake up to x 0, a beach that rises a block every 4, and a cliff on the other side.
        Land ground = (x, z) -> x <= 0 && x > -40 ? 60 : x > 0 ? 64 + x / 4 : 90, water = (x, z) -> x <= 0 && x > -40 ? 63 : Relief.DRY;
        Surface lake = on(ground, water);
        assertEquals(1, at(lake.overWater, 1, 0));
        assertEquals(-3, at(lake.overWater, -5, 0));
        assertEquals(27, at(lake.overWater, -41, 0));
        assertEquals(99, at(lake.overWater, 40, 0));
        assertEquals(1, at(lake.waterDistance, 1, 0), 0.01);
        double edge = at(lake.moisture, 1, 0), near = at(lake.moisture, 8, 0), far = at(lake.moisture, 60, 0), cliff = at(lake.moisture, -41, 0);
        assertTrue(edge > 0.9 && edge > near && near > far, edge + " " + near + " " + far);
        assertTrue(cliff < near, "the top of a cliff stays dry: " + cliff);
    }

    @Test
    void everythingIsFromZeroToOneAndTheSameInAnyOrder() {
        Land hills = (x, z) -> (int) (100 + 40 * Math.sin(x / 31.0) * Math.cos(z / 23.0) + 15 * Math.sin((x - z) / 9.0));
        Land lakes = (x, z) -> hills.at(x, z) < 80 ? 80 : Relief.DRY;
        Surface first = on(hills, lakes), second = on(hills, lakes);
        int side = 120;
        PlaceFunction[] one = { first.shade, first.wind, first.moisture, first.overWater }, two = { second.shade, second.wind, second.moisture, second.overWater };
        for(int k = 0; k < one.length; k++) {
            PlaceFunction a = one[k], b = two[k];
            double[] forwards = new double[side * side], backwards = new double[side * side];
            IntStream.range(0, side * side).parallel().forEach(i -> forwards[i] = at(a, i % side - 60, i / side - 60));
            for(int i = side * side - 1; i >= 0; i--) backwards[i] = at(b, i % side - 60, i / side - 60);
            assertArrayEquals(forwards, backwards);
            if(k < 3) for(double value : forwards) assertTrue(value >= 0 && value <= 1, a.written() + " " + value);
        }
    }
}
