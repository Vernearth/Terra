package com.dfsek.terra.addons.biome.pipeline.v2.config.source;

import com.dfsek.terra.addons.biome.pipeline.v2.api.Source;
import com.dfsek.terra.addons.biome.pipeline.v2.source.WorldSource;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.world.landscape.BiomeSection;
import com.dfsek.terra.api.world.landscape.Landscape;


public class WorldSourceTemplate extends SourceTemplate {
    private final ConfigPack pack;

    public WorldSourceTemplate(ConfigPack pack) {
        this.pack = pack;
    }

    @Override
    public Source get() {
        BiomeSection section = pack.getContext().has(Landscape.class) ? pack.getContext().get(Landscape.class).biomes() : null;
        if(section == null) {
            throw new IllegalArgumentException("A source of type WORLD takes the biomes from the world file of the pack: write 'world: math/world.math' " +
                                               "in the pack.yml, and a section 'biome { ... }' in that file.");
        }
        return new WorldSource(section);
    }
}
