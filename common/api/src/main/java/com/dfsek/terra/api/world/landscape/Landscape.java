/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra API is licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in the common/api directory.
 */

package com.dfsek.terra.api.world.landscape;

import com.dfsek.terra.api.world.WritableWorld;

import com.dfsek.terra.api.properties.Properties;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import java.util.List;
import java.util.Map;


/**
 * What the {@code world} file of a pack decides, for the parts of Terra that generate it. It is in the context of a pack that has
 * one. What the file leaves out is null, and stays as the configs of the pack say.
 */
public final class Landscape implements Properties {
    private BiomeSection biomes;
    private GroundSection ground, caves;
    private final Map<String, PlantSection> plants = new Object2ObjectLinkedOpenHashMap<>();
    private final Overview overview;
    private final int minHeight, maxHeight;
    private final Map<String, Sites> sites = new Object2ObjectLinkedOpenHashMap<>();
    private volatile List<Sites.Builder> builders = List.of();
    private volatile Relief relief;

    /** @param minHeight and maxHeight the ones of the dimension of the pack */
    public Landscape(Overview overview, int minHeight, int maxHeight) {
        this.overview = overview;
        this.minHeight = minHeight;
        this.maxHeight = maxHeight;
    }

    public int minHeight() {
        return minHeight;
    }

    public int maxHeight() {
        return maxHeight;
    }

    public Overview overview() {
        return overview;
    }

    public BiomeSection biomes() {
        return biomes;
    }

    public void biomes(BiomeSection biomes) {
        this.biomes = biomes;
    }

    /** The first blocks of the ground, below the sky or an overhang. */
    public GroundSection ground() {
        return ground;
    }

    public void ground(GroundSection ground) {
        this.ground = ground;
    }

    /** The first blocks of the floor of the caves. */
    public GroundSection caves() {
        return caves;
    }

    public void caves(GroundSection caves) {
        this.caves = caves;
    }

    /** The plants of a stage, or null. */
    public PlantSection plants(String stage) {
        return plants.get(stage);
    }

    public void plants(String stage, PlantSection section) {
        plants.put(stage, section);
    }

    /** The places where the land is ready for something to be built, by the name they have in the file. */
    public Map<String, Sites> sites() {
        return sites;
    }

    /** Who builds on the sites. */
    public List<Sites.Builder> builders() {
        return builders;
    }

    /** Whether something is built on a site in a column at a height, or no further than some blocks from it. */
    public boolean isBuilt(WritableWorld world, int x, int y, int z, int margin) {
        for(Sites.Builder builder : builders) if(builder.isBuilt(world, x, y, z, margin)) return true;
        return false;
    }

    public void builders(List<Sites.Builder> builders) {
        this.builders = List.copyOf(builders);
    }

    /** The shape of the land, from the generator of the pack. Null before there is one. */
    public Relief relief() {
        return relief;
    }

    public void relief(Relief relief) {
        this.relief = relief;
    }
}
