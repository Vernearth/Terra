package com.dfsek.terra.addons.chunkgenerator.generation.math.interpolation;

import com.dfsek.terra.addons.chunkgenerator.config.noise.BiomeNoiseProperties;
import com.dfsek.terra.api.properties.PropertyKey;
import com.dfsek.terra.api.util.MathUtil;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;


public class LazilyEvaluatedInterpolator {
    private final double[] samples;
    private final boolean[] computed;

    private final int chunkX;
    private final int chunkZ;

    private final int horizontalRes;
    private final int verticalRes;

    private final BiomeProvider biomeProvider;
    private final PropertyKey<BiomeNoiseProperties> noisePropertiesKey;

    private final long seed;
    private final int min, max;

    private final int zMul, yMul;

    /** What is between the corners below and above a cell in one column. The blocks of a column are asked one after the other. */
    private int columnX = -1, columnY, columnZ;
    private boolean hasBottom, hasTop, alwaysCorner;
    /** The cell of each height and how far it is in it. */
    private final int[] yIndexes;
    private final double[] yFracs;
    private double bottom, top;

    public LazilyEvaluatedInterpolator(BiomeProvider biomeProvider, int cx, int cz, int max,
                                       PropertyKey<BiomeNoiseProperties> noisePropertiesKey, int min, int horizontalRes, int verticalRes,
                                       long seed) {
        this.noisePropertiesKey = noisePropertiesKey;
        int hSamples = (int) Math.ceil(16.0 / horizontalRes);
        int vSamples = (int) Math.ceil((double) (max - min) / verticalRes);
        this.zMul = (hSamples + 1);
        this.yMul = zMul * zMul;
        samples = new double[yMul * (vSamples + 1)];
        computed = new boolean[samples.length];
        this.chunkX = cx << 4;
        this.chunkZ = cz << 4;
        this.horizontalRes = horizontalRes;
        this.verticalRes = verticalRes;
        this.biomeProvider = biomeProvider;
        this.seed = seed;
        this.min = min;
        this.max = max - 1;
        yIndexes = new int[max - min];
        yFracs = new double[max - min];
        for(int y = min; y < max; y++) {
            yIndexes[y - min] = (y - min) / verticalRes;
            yFracs[y - min] = (double) Math.floorMod(y, verticalRes) / verticalRes;
        }
    }

    private double sample(int xIndex, int yIndex, int zIndex, int ox, int oy, int oz) {
        int index = xIndex + (zIndex * zMul) + (yIndex * yMul);
        if(computed[index]) {
            return samples[index];
        }
        int xi = ox + chunkX;
        int zi = oz + chunkZ;

        int y = Math.min(max, oy);

        double sample = biomeProvider
            .getBiome(xi, y, zi, seed)
            .getContext()
            .get(noisePropertiesKey)
            .carving()
            .noise(seed, xi, y, zi);
        samples[index] = sample;
        computed[index] = true;
        return sample;
    }

    public double sample(int x, int y, int z) {
        int yIndex = yIndexes[y - min];
        if(x == columnX && z == columnZ && yIndex == columnY && hasBottom && hasTop && !alwaysCorner) {
            double yFrac = yFracs[y - min];
            return yFrac == 0 ? bottom : MathUtil.lerp(yFrac, bottom, top);
        }
        int xIndex = x / horizontalRes;
        int zIndex = z / horizontalRes;

        // Corners are made at the place that asks for them first: the order in which they are made must stay as it is.
        boolean yRange = y % verticalRes == 0;
        if(x % horizontalRes == 0 && yRange && z % horizontalRes == 0) { // we're at the sampling point
            return sample(xIndex, yIndex, zIndex, x, y, z);
        }

        if(x != columnX || z != columnZ || yIndex != columnY) {
            columnX = x;
            columnZ = z;
            columnY = yIndex;
            alwaysCorner = x % horizontalRes == 0 && z % horizontalRes == 0;
            hasBottom = hasTop = false;
        }
        if(!hasBottom) {
            bottom = between(xIndex, yIndex, zIndex, x, y, z);
            hasBottom = true;
        }
        if(yRange) { // we can do bilerp
            return bottom;
        }
        if(!hasTop) {
            top = between(xIndex, yIndex + 1, zIndex, x, y + verticalRes, z);
            hasTop = true;
        }
        return MathUtil.lerp(yFracs[y - min], bottom, top);
    }

    /** The value between four corners of the same height. */
    private double between(int xIndex, int yIndex, int zIndex, int x, int y, int z) {
        double sample_0_0 = sample(xIndex, yIndex, zIndex, x, y, z);
        double sample_0_1 = sample(xIndex, yIndex, zIndex + 1, x, y, z + horizontalRes);
        double sample_1_0 = sample(xIndex + 1, yIndex, zIndex, x + horizontalRes, y, z);
        double sample_1_1 = sample(xIndex + 1, yIndex, zIndex + 1, x + horizontalRes, y, z + horizontalRes);

        double zFrac = (double) (z % horizontalRes) / horizontalRes;
        return MathUtil.lerp((double) (x % horizontalRes) / horizontalRes, MathUtil.lerp(zFrac, sample_0_0, sample_0_1),
            MathUtil.lerp(zFrac, sample_1_0, sample_1_1));
    }
}
