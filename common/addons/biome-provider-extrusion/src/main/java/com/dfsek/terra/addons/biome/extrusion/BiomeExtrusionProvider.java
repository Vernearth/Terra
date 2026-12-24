package com.dfsek.terra.addons.biome.extrusion;

import com.dfsek.terra.api.world.biome.generation.BiomeAreas;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.stream.Collectors;

import com.dfsek.terra.addons.biome.extrusion.api.Extrusion;
import com.dfsek.terra.api.util.Column;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;


public class BiomeExtrusionProvider implements BiomeProvider, BiomeAreas {
    private final BiomeProvider delegate;
    private final BiomeAreas columns;
    private final Set<Biome> ofColumns;
    private final Set<Biome> biomes;
    private final List<Extrusion> extrusions;
    private final int resolution;
    
    /** The columns of the last chunks: those up to 34 chunks from each other never want the same place. */
    private static final int CHUNKS = 1024, TURN = 271;
    private final AtomicReferenceArray<Columns> columnsOf = new AtomicReferenceArray<>(CHUNKS);
    
    private record Columns(int x, int z, long seed, AtomicReferenceArray<BaseBiomeColumn> columns) {
    }

    public BiomeExtrusionProvider(BiomeProvider delegate, List<Extrusion> extrusions, int resolution) {
        this.delegate = delegate;
        this.columns = BiomeAreas.of(delegate);
        this.ofColumns = delegate.stream().collect(Collectors.toSet());
        this.biomes = delegate.stream().collect(Collectors.toSet());
        extrusions.forEach(e -> biomes.addAll(e.getBiomes()));
        this.extrusions = extrusions;
        this.resolution = resolution;
    }

    @Override
    public Biome getBiome(int x, int y, int z, long seed) {
        // Where a column was made, it is known already
        int cx = x >> 4, cz = z >> 4;
        Columns chunk = columnsOf.getAcquire(cx + cz * TURN & CHUNKS - 1);
        if(chunk != null && chunk.x == cx && chunk.z == cz && chunk.seed == seed) {
            BaseBiomeColumn column = chunk.columns.getAcquire((x & 15) << 4 | z & 15);
            if(column != null) return column.get(y);
        }
        return extrude(delegate.getBiome(x, y, z, seed), x, y, z, seed);
    }

    public Biome extrude(Biome original, int x, int y, int z, long seed) {
        for(Extrusion extrusion : extrusions) {
            original = extrusion.extrude(original, x, y, z, seed);
        }
        return original;
    }

    @Override
    public Column<Biome> getColumn(int x, int z, long seed, int min, int max) {
        int cx = x >> 4, cz = z >> 4, slot = cx + cz * TURN & CHUNKS - 1, at = (x & 15) << 4 | z & 15;
        Columns chunk = columnsOf.getAcquire(slot);
        if(chunk == null || chunk.x != cx || chunk.z != cz || chunk.seed != seed) {
            columnsOf.setRelease(slot, chunk = new Columns(cx, cz, seed, new AtomicReferenceArray<>(256)));
        }
        BaseBiomeColumn known = chunk.columns.getAcquire(at);
        if(known != null && known.isFor(min, max)) return known;
        Optional<Biome> base = delegate.getBaseBiome(x, z, seed);
        if(base.isEmpty()) return BiomeProvider.super.getColumn(x, z, seed, min, max);
        BaseBiomeColumn made = new BaseBiomeColumn(this, base.get(), min, max, x, z, seed);
        chunk.columns.setRelease(at, made);
        return made;
    }

    @Override
    public Optional<Biome> getBaseBiome(int x, int z, long seed) {
        return delegate.getBaseBiome(x, z, seed);
    }

    @Override
    public Iterable<Biome> getBiomes() {
        return biomes;
    }

    @Override
    public int resolution() {
        return resolution;
    }

    public BiomeProvider getDelegate() {
        return delegate;
    }

    Extrusion.InColumn[] inColumn(int x, int z, long seed) {
        Extrusion.InColumn[] column = new Extrusion.InColumn[extrusions.size()];
        for(int i = 0; i < column.length; i++) column[i] = extrusions.get(i).inColumn(x, z, seed);
        return column;
    }

    // ---- looking for biomes: the columns come from below, the rest is only known at each height

    @Override
    public int areaSize() {
        return columns.areaSize();
    }

    @Override
    public int areaStep() {
        return columns.areaStep();
    }

    @Override
    public Biome[] area(int areaX, int areaZ, long seed) {
        return columns.area(areaX, areaZ, seed);
    }

    @Override
    public Biome atHeight(Biome column, int x, int y, int z, long seed) {
        return extrude(column, x, y, z, seed);
    }

    @Override
    public boolean onlyAtHeight(Biome biome) {
        return !ofColumns.contains(biome);
    }
}
