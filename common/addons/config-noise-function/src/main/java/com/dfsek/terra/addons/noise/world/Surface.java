/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise.world;

import com.dfsek.terra.addons.noise.world.Staged.Stage;
import com.dfsek.terra.api.world.landscape.Landscape;
import com.dfsek.terra.api.world.landscape.Relief;


/** The land as it is calculated: how high it is, where it goes down to, and where the water is. */
final class Surface {
    /** How far waterDistance looks. */
    static final int NEAR = 16;
    private static final int REACH = 2;

    private final Landscape landscape;
    private final Tiles<int[]> heights = new Tiles<>(12, (seed, x, z) -> relief().surfaces(seed, x, z));
    private final Tiles<int[]> waters = new Tiles<>(12, (seed, x, z) -> relief().waters(seed, x, z, heights(seed, x, z)));
    private final Tiles<Shore> shores = new Tiles<>(11, this::shore);

    private record Shore(float[] distance, int[] level) {
    }


    private final Kept shades = new Kept(this::shadeOf);

    final PlaceFunction surface = function("surface", (seed, x, z) -> height(seed, x, z));
    final PlaceFunction slope = kept("slope", (seed, x, z) -> Math.hypot(eastward(seed, x, z), southward(seed, x, z)));
    final PlaceFunction facing = kept("facing", (seed, x, z) -> {
        double east = -eastward(seed, x, z), south = -southward(seed, x, z);
        if(east == 0 && south == 0) return 0;
        double degrees = Math.toDegrees(Math.atan2(east, -south));
        return degrees < 0 ? degrees + 360 : degrees;
    });
    final PlaceFunction waterLevel = function("waterLevel", (seed, x, z) -> waters.get(seed, x >> 4, z >> 4)[(x & 15) << 4 | z & 15]);
    final PlaceFunction waterDistance = function("waterDistance", (seed, x, z) -> shores.get(seed, x >> 4, z >> 4).distance[(x & 15) << 4 | z & 15]);
    /** Blocks from the water that is next to it up to the ground: 0 where the ground is as high as the water, below 0 under it. */
    final PlaceFunction overWater = function("overWater", (seed, x, z) -> {
        int level = shores.get(seed, x >> 4, z >> 4).level[(x & 15) << 4 | z & 15];
        return level == Relief.DRY ? 99 : height(seed, x, z) - level;
    });

    final PlaceFunction shade = function("shade", this::shade);
    final PlaceFunction wind = kept("wind", this::wind);
    final PlaceFunction moisture = kept("moisture", this::moisture);

    /** Where the sun is during a day, how high it stands there in degrees, and how much of the light of the day comes from there. */
    private static final double[][] SUN = { { 1, 0, 18, 0.12 }, { 0.71, 0.71, 38, 0.22 }, { 0, 1, 52, 0.32 }, { -0.71, 0.71, 38, 0.22 }, { -1, 0, 18, 0.12 } };
    private static final int[] FAR = { 3, 6, 10, 16, 24, 36, 48 };
    private static final double[][] AROUND = { { 1, 0 }, { 0.71, 0.71 }, { 0, 1 }, { -0.71, 0.71 }, { -1, 0 }, { -0.71, -0.71 }, { 0, -1 }, { 0.71, -0.71 } };

    Surface(Landscape landscape) {
        this.landscape = landscape;
    }

    private interface OfColumn {
        double at(long seed, int x, int z);
    }

    private static PlaceFunction function(String name, OfColumn of) {
        return PlaceFunction.column(name, Stage.RELIEF, (context, args) -> of.at(context.world(), (int) Math.floor(args[0]), (int) Math.floor(args[1])));
    }

    /** One that takes a while, and that the ground and every stage of plants ask for the same column. */
    private static PlaceFunction kept(String name, OfColumn of) {
        return function(name, new Kept(of));
    }

    private static final class Kept extends ColumnValues implements OfColumn {
        private final OfColumn of;

        private Kept(OfColumn of) {
            this.of = of;
        }

        @Override
        double make(long seed, int x, int z) {
            return of.at(seed, x, z);
        }

        @Override
        public double at(long seed, int x, int z) {
            return super.at(seed, x, z);
        }
    }

    private Relief relief() {
        Relief relief = landscape.relief();
        if(relief == null) throw new IllegalStateException("surface, slope, facing, shade, wind, moisture, overWater, waterLevel and waterDistance need the shape of the land, and there is none yet.");
        return relief;
    }

    private int[] heights(long seed, int chunkX, int chunkZ) {
        return heights.get(seed, chunkX, chunkZ);
    }

    int height(long seed, int x, int z) {
        return heights.get(seed, x >> 4, z >> 4)[(x & 15) << 4 | z & 15];
    }

    private double eastward(long seed, int x, int z) {
        return (height(seed, x + REACH, z) - height(seed, x - REACH, z)) / (REACH * 2.0);
    }

    private double southward(long seed, int x, int z) {
        return (height(seed, x, z + REACH) - height(seed, x, z - REACH)) / (REACH * 2.0);
    }

    private int height(long seed, int x, int z, double[] side, int far) {
        return height(seed, x + (int) Math.round(side[0] * far), z + (int) Math.round(side[1] * far));
    }

    private static double smooth(double from, double to, double value) {
        double t = Math.clamp((value - from) / (to - from), 0.0, 1.0);
        return t * t * (3 - 2 * t);
    }

    /** From 0, in the sun all day, to 1, behind a wall or at the foot of a slope that looks north. */
    private double shade(long seed, int x, int z) {
        return shades.at(seed, x, z);
    }

    private double shadeOf(long seed, int x, int z) {
        double here = height(seed, x, z), dark = 0;
        for(double[] sun : SUN) {
            double most = 0;
            for(int far : FAR) most = Math.max(most, (height(seed, x, z, sun, far) - here) / far);
            dark += sun[3] * smooth(sun[2] - 14, sun[2] + 14, Math.toDegrees(Math.atan(most)));
        }
        return dark;
    }

    /** From 0, in a gully or behind a hill, to 1, on a crest with nothing around it. A plain is in the middle. */
    private double wind(long seed, int x, int z) {
        double here = height(seed, x, z), over = 0, shelter = 0;
        for(double[] side : AROUND) {
            double near = height(seed, x, z, side, 10), middle = height(seed, x, z, side, 24), far = height(seed, x, z, side, 48);
            over += (here - near) * 0.5 + (here - middle) * 0.3 + (here - far) * 0.2;
            shelter += Math.max(0, Math.max(near - here, Math.max((middle - here) / 2.4, (far - here) / 4.8)) - 1);
        }
        return Math.clamp(0.5 + over / 8 / 14 - shelter / 8 / 10, 0.0, 1.0);
    }

    /** From 0, on a dry crest, to 1, at the edge of the water. Hollows and the shade keep some of the rain. */
    private double moisture(long seed, int x, int z) {
        double here = height(seed, x, z), wet = 0, hollow = 0;
        for(double[] side : AROUND) {
            for(int far = 0; far <= 16; far += far < 4 ? 2 : 4) {
                int wx = x + (int) Math.round(side[0] * far), wz = z + (int) Math.round(side[1] * far);
                int level = waters.get(seed, wx >> 4, wz >> 4)[(wx & 15) << 4 | wz & 15];
                if(level == Relief.DRY) continue;
                wet = Math.max(wet, (1 - far / 20.0) * Math.clamp(1 - (here - level - 1) / 7, 0.0, 1.0));
                break;
            }
            hollow += height(seed, x, z, side, 8) * 0.6 + height(seed, x, z, side, 20) * 0.4 - here;
        }
        return Math.clamp(wet + (1 - wet) * (0.2 + Math.clamp(hollow / 8 / 9, -0.2, 0.4) + 0.25 * shade(seed, x, z)), 0.0, 1.0);
    }

    /** From each column of a chunk to the nearest one with water, with the chunks around it, and how high that water is. */
    private Shore shore(long seed, int cx, int cz) {
        int[] level = new int[48 * 48];
        for(int i = 0; i < 9; i++) {
            int[] chunk = waters.get(seed, cx + i / 3 - 1, cz + i % 3 - 1);
            for(int x = 0; x < 16; x++) System.arraycopy(chunk, x << 4, level, (i / 3 * 16 + x) * 48 + i % 3 * 16, 16);
        }
        // First along z, then across x with what is known of every line.
        int[] nearest = new int[48 * 48];
        for(int x = 0; x < 48; x++) {
            int last = -99;
            for(int z = 0; z < 48; z++) nearest[x * 48 + z] = last = level[x * 48 + z] != Relief.DRY ? z : last;
            last = 199;
            for(int z = 47; z >= 0; z--) {
                last = level[x * 48 + z] != Relief.DRY ? z : last;
                if(last - z < z - nearest[x * 48 + z]) nearest[x * 48 + z] = last;
            }
        }
        float[] out = new float[256];
        int[] found = new int[256];
        for(int x = 0; x < 16; x++) for(int z = 0; z < 16; z++) {
            int best = NEAR * NEAR, height = Relief.DRY;
            for(int dx = -NEAR; dx <= NEAR; dx++) {
                int nz = nearest[(16 + x + dx) * 48 + 16 + z], along = nz - 16 - z, far = dx * dx + along * along;
                if(far >= best) continue;
                best = far;
                height = level[(16 + x + dx) * 48 + nz];
            }
            out[x << 4 | z] = (float) Math.sqrt(best);
            found[x << 4 | z] = height;
        }
        return new Shore(out, found);
    }
}
