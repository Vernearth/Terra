/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.chunkgenerator.generation.math.interpolation;

import com.dfsek.terra.addons.chunkgenerator.config.noise.BiomeNoiseProperties;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.NaturalBlend;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.NaturalMath;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.NaturalSettings;
import com.dfsek.terra.api.properties.PropertyKey;
import com.dfsek.terra.api.util.Column;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;


/**
 * Class to abstract away the Interpolators needed to generate a chunk.<br>
 * Contains method to get interpolated noise at a coordinate within the chunk.
 */
public class ChunkInterpolator {
    private static final int MEMO_SIZE = 8;
    private final Interpolator3[][][] interpGrid;
    private final double[][][] corners;

    private final int min;
    private final int max;
    private final boolean smooth;

    /**
     * Instantiates a 3D ChunkInterpolator3D at a pair of chunk coordinates.
     *
     * @param chunkX   X coordinate of the chunk.
     * @param chunkZ   Z coordinate of the chunk.
     * @param provider Biome Provider to use for biome fetching.
     * @param min
     * @param max
     */
    public ChunkInterpolator(long seed, int chunkX, int chunkZ, BiomeProvider provider, int min, int max,
                             PropertyKey<BiomeNoiseProperties> noisePropertiesKey, int maxBlend) {
        this(seed, chunkX, chunkZ, provider, min, max, noisePropertiesKey, maxBlend, NaturalSettings.OFF);
    }

    /**
     * @param natural optional natural features; with {@link NaturalSettings#OFF} this is exactly the vanilla code path.
     */
    public ChunkInterpolator(long seed, int chunkX, int chunkZ, BiomeProvider provider, int min, int max,
                             PropertyKey<BiomeNoiseProperties> noisePropertiesKey, int maxBlend, NaturalSettings natural) {
        this.min = min;
        this.max = max;
        this.smooth = natural.smoothInterpolation();
        boolean naturalBlend = natural.gaussianBlend() || natural.blendWarp() != null;

        int xOrigin = chunkX << 4;
        int zOrigin = chunkZ << 4;

        int range = this.max - this.min + 1;

        int size = range >> 2;

        interpGrid = new Interpolator3[4][size][4];

        double[][][] noiseStorage = corners = new double[5][5][size + 1];

        int maxBlendAndChunk = 17 + 2 * maxBlend;

        @SuppressWarnings("unchecked")
        Column<Biome>[] columns = new Column[maxBlendAndChunk * maxBlendAndChunk];

        BiomeNoiseProperties[] memoProperties = new BiomeNoiseProperties[MEMO_SIZE];
        double[] memoSamples = new double[MEMO_SIZE];
        BiomeNoiseProperties[][] known = new BiomeNoiseProperties[columns.length][];

        for(int x = 0; x < 5; x++) {
            int scaledX = x << 2;
            int absoluteX = xOrigin + scaledX;
            for(int z = 0; z < 5; z++) {
                int scaledZ = z << 2;
                int absoluteZ = zOrigin + scaledZ;

                int index = (scaledX + maxBlend) + maxBlendAndChunk * (scaledZ + maxBlend);
                Column<Biome> biomeColumn = columns[index];

                if(biomeColumn == null) {
                    biomeColumn = provider.getColumn(absoluteX, absoluteZ, seed, min, max);
                    columns[index] = biomeColumn;
                }

                for(int y = 0; y < size; y++) {
                    int scaledY = (y << 2) + min;
                    BiomeNoiseProperties generationSettings = biomeColumn.get(scaledY)
                        .getContext()
                        .get(noisePropertiesKey);

                    int step = generationSettings.blendStep();
                    int blend = generationSettings.blendDistance();

                    if(naturalBlend) { // (2) gaussian kernel and (3) warped borders
                        double noise = NaturalBlend.blend(provider, natural, noisePropertiesKey, absoluteX, scaledY, absoluteZ,
                            seed, step, blend);
                        noiseStorage[x][z][y] = noise;
                        if(y == size - 1) {
                            noiseStorage[x][z][size] = noise;
                        }
                        continue;
                    }

                    double runningNoise = 0;
                    double runningDiv = 0;
                    // Every neighbour of this cell samples its base noise at the SAME point, so the value depends only on
                    // the properties instance. Memoise it per cell instead of going through the ThreadLocal holder for
                    // each of the (2*blend+1)^2 neighbours. Summation order is unchanged, so results are bit-identical.
                    int seen = 0;

                    for(int xi = -blend; xi <= blend; xi++) {
                        for(int zi = -blend; zi <= blend; zi++) {
                            int blendX = (xi * step);
                            int blendZ = (zi * step);

                            int localIndex = (scaledX + maxBlend + blendX) + maxBlendAndChunk * (scaledZ + maxBlend + blendZ);
                            Column<Biome> column = columns[localIndex];

                            if(column == null) {
                                column = provider.getColumn(absoluteX + blendX, absoluteZ + blendZ, seed, min, max);
                                columns[localIndex] = column;
                            }

                            // The same place is around several cells, and asking for its biome runs the noises of the caves.
                            BiomeNoiseProperties[] heights = known[localIndex];
                            if(heights == null) known[localIndex] = heights = new BiomeNoiseProperties[size];
                            BiomeNoiseProperties properties = heights[y];
                            if(properties == null) heights[y] = properties = column.get(scaledY).getContext().get(noisePropertiesKey);
                            double sample;
                            int found = -1;
                            for(int i = 0; i < seen; i++) {
                                if(memoProperties[i] == properties) {
                                    found = i;
                                    break;
                                }
                            }
                            if(found >= 0) {
                                sample = memoSamples[found];
                            } else {
                                sample = properties.noiseHolder().getNoise(properties.base(), absoluteX, scaledY, absoluteZ, seed);
                                if(seen < MEMO_SIZE) {
                                    memoProperties[seen] = properties;
                                    memoSamples[seen] = sample;
                                    seen++;
                                }
                            }
                            runningNoise += sample * properties.blendWeight();
                            runningDiv += properties.blendWeight();
                        }
                    }

                    double noise = runningNoise / runningDiv;

                    noiseStorage[x][z][y] = noise;
                    if(y == size - 1) {
                        noiseStorage[x][z][size] = noise;
                    }
                }
            }
        }

        for(int x = 0; x < 4; x++) {
            for(int z = 0; z < 4; z++) {
                for(int y = 0; y < size; y++) {
                    interpGrid[x][y][z] = new Interpolator3(
                        noiseStorage[x][z][y],
                        noiseStorage[x + 1][z][y],
                        noiseStorage[x][z][y + 1],
                        noiseStorage[x + 1][z][y + 1],
                        noiseStorage[x][z + 1][y],
                        noiseStorage[x + 1][z + 1][y],
                        noiseStorage[x][z + 1][y + 1],
                        noiseStorage[x + 1][z + 1][y + 1]);
                }
            }
        }
    }

    /**
     * The first height with only air above it in a column, when this is added to its noise. A value between the corners of a cell is never
     * more than the largest of them.
     */
    public int top(int x, int z, double added) {
        int cx = x / 4, cz = z / 4;
        double[] a = corners[cx][cz], b = corners[cx + 1][cz], c = corners[cx][cz + 1], d = corners[cx + 1][cz + 1];
        double enough = -added - 1e-6;
        for(int y = a.length - 1; y >= 0; y--) {
            if(a[y] > enough || b[y] > enough || c[y] > enough || d[y] > enough) return min + Math.min(y + 1, a.length - 1) * 4;
        }
        return min;
    }

    private static int reRange(int value, int high) {
        return Math.max(Math.min(value, high), 0);
    }

    /**
     * Gets the noise at a pair of internal chunk coordinates.
     *
     * @param x The internal X coordinate (0-15).
     * @param z The internal Z coordinate (0-15).
     *
     * @return double - The interpolated noise at the coordinates.
     */
    public double getNoise(double x, double y, double z) {
        Interpolator3 cell = interpGrid[reRange(((int) x) / 4, 3)][(Math.max(Math.min(((int) y), max), min) - min) / 4][reRange(
            ((int) z) / 4, 3)];
        if(smooth) { // (1) smoothstep weights: no creases on the 4x4x4 grid
            return cell.trilerp(NaturalMath.smoothstep((x % 4) / 4), NaturalMath.smoothstep((y % 4) / 4),
                NaturalMath.smoothstep((z % 4) / 4));
        }
        return cell.trilerp((x % 4) / 4, (y % 4) / 4, (z % 4) / 4);
    }

    public double getNoise(int x, int y, int z) {
        if(smooth) {
            return interpGrid[x / 4][(y - min) / 4][z / 4].trilerp(
                NaturalMath.smoothstep((double) (x & 3) / 4),
                NaturalMath.smoothstep((double) (y & 3) / 4),
                NaturalMath.smoothstep((double) (z & 3) / 4));
        }
        return interpGrid[x / 4][(y - min) / 4][z / 4].trilerp(
            (double) (x & 3) / 4, // x & 3 == x % 4
            (double) (y & 3) / 4, // x & 3 == x % 4
            (double) (z & 3) / 4  // x & 3 == x % 4
        );
    }
}
