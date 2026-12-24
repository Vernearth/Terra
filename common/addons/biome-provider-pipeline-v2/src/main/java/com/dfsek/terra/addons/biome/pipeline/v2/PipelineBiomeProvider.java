package com.dfsek.terra.addons.biome.pipeline.v2;

import com.dfsek.terra.api.world.biome.generation.BiomeAreas;
import com.dfsek.terra.api.util.cache.Once;
import com.dfsek.terra.api.util.cache.SeededVector2Key;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Cache;

import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import java.util.stream.StreamSupport;

import com.dfsek.terra.addons.biome.pipeline.v2.api.BiomeChunk;
import com.dfsek.terra.addons.biome.pipeline.v2.api.Pipeline;
import com.dfsek.terra.addons.biome.pipeline.v2.api.Stage;
import com.dfsek.terra.addons.biome.pipeline.v2.api.biome.PipelineBiome;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.registry.key.StringIdentifiable;
import com.dfsek.terra.api.util.Column;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;


public class PipelineBiomeProvider implements BiomeProvider, BiomeAreas {

    private final Cache<SeededVector2Key, Once<BiomeChunk>> biomeChunkCache;
    private final Pipeline pipeline;
    private final int chunkSize;
    private final int resolution;
    private final NoiseSampler mutator;
    private final double noiseAmp;
    private final Set<Biome> biomes;

    public PipelineBiomeProvider(Pipeline pipeline, int resolution, NoiseSampler mutator, double noiseAmp) {
        this.pipeline = pipeline;
        this.resolution = resolution;
        this.mutator = mutator;
        this.noiseAmp = noiseAmp;
        this.chunkSize = pipeline.getChunkSize();
        this.biomeChunkCache = Caffeine.newBuilder()
            .maximumSize(256)
            .build();

        Set<PipelineBiome> biomeSet = new ObjectOpenHashSet<>();
        pipeline.getSource().getBiomes().forEach(biomeSet::add);
        Iterable<PipelineBiome> result = biomeSet;
        for(Stage stage : pipeline.getStages()) {
            result = stage.getBiomes(result);
        }
        this.biomes = new ObjectOpenHashSet<>();
        Iterable<PipelineBiome> finalResult = result;
        result.forEach(pipelineBiome -> {
            if(pipelineBiome.isPlaceholder()) {

                StringBuilder biomeList = new StringBuilder("\n");
                StreamSupport.stream(finalResult.spliterator(), false)
                    .sorted(Comparator.comparing(StringIdentifiable::getID))
                    .forEach(delegate -> biomeList
                        .append("    - ")
                        .append(delegate.getID())
                        .append(':')
                        .append(delegate.getClass().getCanonicalName())
                        .append('\n'));
                throw new IllegalArgumentException("Biome Pipeline leaks placeholder biomes: " + leaked(finalResult) +
                                                   ". Ensure there is a stage to guarantee replacement of the placeholder biome. " +
                                                   "Biomes: " +
                                                   biomeList);
            }
            this.biomes.add(pipelineBiome.getBiome());
        });
    }

    @Override
    public Biome getBiome(int x, int y, int z, long seed) {
        return getBiome(x, z, seed);
    }

    public Biome getBiome(int x, int z, long seed) {

        x += mutator.noise(seed + 1, x, z) * noiseAmp;
        z += mutator.noise(seed + 2, x, z) * noiseAmp;

        x /= resolution;
        z /= resolution;

        int chunkX = Math.floorDiv(x, chunkSize);
        int chunkZ = Math.floorDiv(z, chunkSize);

        int chunkWorldX = chunkX * chunkSize;
        int chunkWorldZ = chunkZ * chunkSize;

        int xInChunk = x - chunkWorldX;
        int zInChunk = z - chunkWorldZ;

        SeededVector2Key key = new SeededVector2Key(chunkWorldX, chunkWorldZ, seed);
        // The cache itself is only held for a moment: it would stop those that want other chunks too
        return biomeChunkCache.get(key, k -> new Once<>()).get(() -> pipeline.generateChunk(key)).get(xInChunk, zInChunk).getBiome();
    }

    @Override
    public Iterable<Biome> getBiomes() {
        return biomes;
    }

    @Override
    public Optional<Biome> getBaseBiome(int x, int z, long seed) {
        return Optional.of(getBiome(x, z, seed));
    }

    @Override
    public Column<Biome> getColumn(int x, int z, long seed, int min, int max) {
        return new BiomePipelineColumn(this, min, max, x, z, seed);
    }

    @Override
    public int resolution() {
        return resolution;
    }
    
    /** Every biome left without replacement, quoted: fixing them one by one would take a reload each. */
    private static String leaked(Iterable<PipelineBiome> biomes) {
        return StreamSupport.stream(biomes.spliterator(), false).filter(PipelineBiome::isPlaceholder).map(StringIdentifiable::getID)
            .distinct().sorted().map(id -> "\"" + id + "\"").collect(java.util.stream.Collectors.joining(", "));
    }

    // ---- looking for biomes

    private static final int OPEN_SIZE = 512, OPEN_STEP = 16;

    @Override
    public int areaSize() {
        return pipeline.getStages().isEmpty() ? OPEN_SIZE : chunkSize * resolution;
    }

    @Override
    public int areaStep() {
        return pipeline.getStages().isEmpty() ? OPEN_STEP : Math.max(1, 8 / resolution) * resolution;
    }

    @Override
    public Biome[] area(int areaX, int areaZ, long seed) {
        int size = areaSize(), step = areaStep(), n = (size + step - 1) / step;
        Biome[] found = new Biome[n * n];
        if(pipeline.getStages().isEmpty()) {
            // Without stages each place only depends on the source: the ones between are never calculated.
            for(int i = 0; i < n; i++) for(int j = 0; j < n; j++) {
                found[i * n + j] = pipeline.getSource().get(seed, areaX * size + i * step, areaZ * size + j * step).getBiome();
            }
            return found;
        }
        BiomeChunk chunk = pipeline.generateChunk(new SeededVector2Key(areaX * chunkSize, areaZ * chunkSize, seed));
        int cells = step / resolution;
        for(int i = 0; i < n; i++) for(int j = 0; j < n; j++) found[i * n + j] = chunk.get(i * cells, j * cells).getBiome();
        return found;
    }
}
