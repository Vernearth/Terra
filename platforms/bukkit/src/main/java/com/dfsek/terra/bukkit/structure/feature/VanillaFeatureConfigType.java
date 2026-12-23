package com.dfsek.terra.bukkit.structure.feature;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;

import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.config.ConfigFactory;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.api.config.ConfigType;
import com.dfsek.terra.api.structure.Structure;
import com.dfsek.terra.api.util.reflection.TypeKey;


public class VanillaFeatureConfigType implements ConfigType<VanillaFeatureTemplate, Structure> {
    private static final TypeKey<Structure> TYPE = new TypeKey<>() {
    };
    
    @Override
    public VanillaFeatureTemplate getTemplate(ConfigPack pack, Platform platform) {
        return new VanillaFeatureTemplate();
    }
    
    @Override
    public ConfigFactory<VanillaFeatureTemplate, Structure> getFactory() {
        return (template, platform, pack, id) -> {
            var features = MinecraftServer.getServer().registryAccess().lookupOrThrow(Registries.FEATURE);
            if (!features.containsKey(template.getFeature())) {
                throw new IllegalArgumentException("No such feature in the game: " + template.getFeature() + " (" + template.getID() + ")");
            }
            return new VanillaFeature(template.getFeature(), template.getOffset());
        };
    }
    
    @Override
    public TypeKey<Structure> getTypeKey() {
        return TYPE;
    }
}
