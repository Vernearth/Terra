package com.dfsek.terra.addons.biome.pipeline.v2.stable;

/** A part of the pipeline that picks biomes by weight. */
public interface Weighted {
    /** Before it is used: the biomes keep the places they had before the pack changed. */
    void keepPlaces(StableWeights places);
}
