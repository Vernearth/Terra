package com.dfsek.terra.bukkit.structure.feature;

import com.dfsek.tectonic.api.config.template.annotations.Default;
import com.dfsek.tectonic.api.config.template.annotations.Final;
import com.dfsek.tectonic.api.config.template.annotations.Value;
import net.minecraft.resources.Identifier;

import com.dfsek.terra.api.config.AbstractableTemplate;


/** {@code type: VANILLA_FEATURE}: a feature of the game (or of a data pack) to use like any other structure. */
public class VanillaFeatureTemplate implements AbstractableTemplate {
    @Value("id")
    @Final
    private String id;
    
    /** Id in the {@code worldgen/feature} registry, such as {@code minecraft:birch}. */
    @Value("feature")
    private Identifier feature;
    
    @Value("offset")
    @Default
    private int offset = 0;
    
    @Override
    public String getID() {
        return id;
    }
    
    public Identifier getFeature() {
        return feature;
    }
    
    public int getOffset() {
        return offset;
    }
}
