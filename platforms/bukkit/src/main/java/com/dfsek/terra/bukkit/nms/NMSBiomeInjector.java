package com.dfsek.terra.bukkit.nms;

import com.dfsek.terra.bukkit.nms.config.BiomeAttributes;
import net.minecraft.util.ARGB;
import net.minecraft.world.attribute.modifier.MobSpawnSettingsModifier;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.joml.Vector4fc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.dfsek.terra.api.config.ConfigPack;
import com.dfsek.terra.bukkit.nms.config.VanillaBiomeProperties;
import net.minecraft.core.*;
import net.minecraft.resources.*;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.attribute.*;
import net.minecraft.world.level.biome.*;

import java.util.*;


public class NMSBiomeInjector {
    private static final Logger LOGGER = LoggerFactory.getLogger(NMSBiomeInjector.class);
    
    public static <T> Optional<Holder.Reference<T>> getEntry(MappedRegistry<T> registry, Identifier identifier) {
        ResourceKey<T> key = ResourceKey.create(registry.key(), identifier);
        return registry.get(key);
    }
    
    public static Biome createBiome(Biome vanilla, VanillaBiomeProperties props, BiomeAttributes attributes, String pack, String id) throws NoSuchFieldException, SecurityException, IllegalArgumentException, IllegalAccessException {
        Biome.BiomeBuilder builder = new Biome.BiomeBuilder();
        
        builder.putAttributes(vanilla.getAttributes());
        
        BiomeSpecialEffects.Builder effects = new BiomeSpecialEffects.Builder();
        
        effects.waterColor(Objects.requireNonNullElse(props.getWaterColor(), vanilla.getSpecialEffects().waterColor()));
        
        if (props.getGrassColor() != null) {
            effects.grassColorOverride(props.getGrassColor());
        }
        
        if (props.getFoliageColor() != null) {
            effects.foliageColorOverride(props.getFoliageColor());
        }
        
        if (props.dryFoliageColor != null) {
            effects.dryFoliageColorOverride(props.dryFoliageColor);
        }
        
        if (props.getGrassColorModifier() != null) {
            effects.grassColorModifier(props.getGrassColorModifier());
        }
        
        if (props.getParticleConfig() != null) {
            builder.setAttribute(EnvironmentAttributes.AMBIENT_PARTICLES, props.getParticleConfig());
        }
        
        if (props.getFogColor() != null) {
            builder.setAttribute(EnvironmentAttributes.FOG_COLOR, ARGB.vector3fFromRGB24(props.getFogColor()));
        }
        
        if (props.getSkyColor() != null) {
            builder.setAttribute(EnvironmentAttributes.SKY_COLOR, ARGB.vector3fFromRGB24(props.getSkyColor()));
        }
        
        if (props.skyLightColor != null) {
            builder.setAttribute(EnvironmentAttributes.SKY_LIGHT_COLOR, ARGB.vector3fFromRGB24(props.skyLightColor));
        }
        
        if (props.getWaterFogColor() != null) {
            builder.setAttribute(EnvironmentAttributes.WATER_FOG_COLOR, ARGB.vector3fFromRGB24(props.getWaterFogColor()));
        }
        
        if (props.cloudColor != null) {
            builder.setAttribute(EnvironmentAttributes.CLOUD_COLOR, translucent(props.cloudColor));
        }
        
        if (props.sunsetColor != null) {
            builder.setAttribute(EnvironmentAttributes.SUNRISE_SUNSET_COLOR, translucent(props.sunsetColor));
        }
        
      
        if (props.ambientColor != null) {
            builder.setAttribute(EnvironmentAttributes.AMBIENT_LIGHT_COLOR, ARGB.vector3fFromRGB24(props.ambientColor));
        }
        
        if (props.blockLightColor != null) {
            builder.setAttribute(EnvironmentAttributes.BLOCK_LIGHT_TINT, ARGB.vector3fFromRGB24(props.blockLightColor));
        }
        
        if (props.nightVisionColor != null) {
            builder.setAttribute(EnvironmentAttributes.NIGHT_VISION_COLOR, ARGB.vector3fFromRGB24(props.nightVisionColor));
        }
        
        if (props.fastlava != null) {
            com.dfsek.terra.config.diagnostic.PackReports.warn(pack, report -> report.refused("BIOME", id, "attributes.fastlava", "Attribute not allowed in a biome: fastlava",
                "The game only accepts it in a dimension. Move it to dimension.attributes in the pack.yml", java.util.List.of()));
        }
        
        if (props.cloudHeight != null) {
            builder.setAttribute(EnvironmentAttributes.CLOUD_HEIGHT, props.cloudHeight);
        }
        
        setIfPresent(builder, EnvironmentAttributes.FOG_START_DISTANCE, props.fogStart);
        setIfPresent(builder, EnvironmentAttributes.FOG_END_DISTANCE, props.fogEnd);
        setIfPresent(builder, EnvironmentAttributes.SKY_FOG_END_DISTANCE, props.skyFogEnd);
        setIfPresent(builder, EnvironmentAttributes.CLOUD_FOG_END_DISTANCE, props.cloudFogEnd);
        setIfPresent(builder, EnvironmentAttributes.WATER_FOG_START_DISTANCE, props.waterFogStart);
        setIfPresent(builder, EnvironmentAttributes.WATER_FOG_END_DISTANCE, props.waterFogEnd);
        setIfPresent(builder, EnvironmentAttributes.SKY_LIGHT_FACTOR, props.skyLightFactor);
        setIfPresent(builder, EnvironmentAttributes.STAR_BRIGHTNESS, props.starBrightness);
        setIfPresent(builder, EnvironmentAttributes.MUSIC_VOLUME, props.musicVolume);
        
        var loopSound = props.getLoopSound();
        var moodSound = props.getMoodSound();
        var additionsSound = props.getAdditionsSound();
        
        if (loopSound != null || moodSound != null || additionsSound != null) {
            var registry = RegistryFetcher.soundEventRegistry();
            Optional<Holder<SoundEvent>> loop = loopSound != null ? Optional.of(registry.wrapAsHolder(loopSound)) : Optional.empty();
            var mood = Optional.ofNullable(moodSound);
            var additions = additionsSound != null ? additionsSound : List.<AmbientAdditionsSettings>of();
            var ambientSounds = new AmbientSounds(loop, mood, additions);
            builder.setAttribute(EnvironmentAttributes.AMBIENT_SOUNDS, ambientSounds);
        }
        
        var music = props.getMusic();
        if (music != null || props.creativeMusic != null || props.underwaterMusic != null) {
            var base = vanilla.getAttributes().applyModifier(EnvironmentAttributes.BACKGROUND_MUSIC, BackgroundMusic.EMPTY);
            var normal = music != null ? Optional.of(music) : base.defaultMusic();
            var creative = props.creativeMusic != null ? Optional.of(props.creativeMusic) : music != null ? normal : base.creativeMusic();
            var underwater = props.underwaterMusic != null ? Optional.of(props.underwaterMusic) : music != null ? normal : base.underwaterMusic();
            builder.setAttribute(EnvironmentAttributes.BACKGROUND_MUSIC, new BackgroundMusic(normal, creative, underwater));
        }
        
        
        builder.hasPrecipitation(Objects.requireNonNullElse(props.getPrecipitation(), vanilla.hasPrecipitation()));
        builder.temperature(Objects.requireNonNullElse(props.getTemperature(), vanilla.getBaseTemperature()));
        builder.downfall(Objects.requireNonNullElse(props.getDownfall(), vanilla.climateSettings.downfall()));
        builder.temperatureAdjustment(Objects.requireNonNullElse(props.getTemperatureModifier(), vanilla.climateSettings.temperatureModifier()));
        
        // The vanilla spawns came with its attributes (putAttributes above).
        var spawns = props.getSpawnSettings();
        boolean inherit = Boolean.TRUE.equals(props.inheritSpawns);
        boolean empty = spawns != null && spawns.definedCategories().isEmpty() && spawns.allSpawnCosts().isEmpty();
        if (spawns != null && !(empty && (inherit || props.creatureProbability != null))) {
            var base = vanilla.getAttributes().applyModifier(EnvironmentAttributes.NATURAL_MOB_SPAWNS, MobSpawnSettings.EMPTY);
            builder.mobSpawnSettings(inherit ? MobSpawnSettingsModifier.overlay().apply(base, spawns) : spawns);
        }
        if (props.creatureProbability != null) {
            builder.setAttribute(EnvironmentAttributes.CREATURE_WORLD_GEN_SPAWN_PROBABILITY, Math.clamp(props.creatureProbability, 0.0F, 0.9999F));
        }
        
        // Last, so the game's own attribute names win over the options above.
        if (attributes != null) attributes.apply(builder, pack, id, net.minecraft.server.MinecraftServer.getServer().registryAccess());
        
        return builder.specialEffects(effects.build()).generationSettings(new BiomeGenerationSettings.PlainBuilder().build()).build();
    }
    
    /**
     * A color with transparency. 0xRRGGBB gets the transparency of the vanilla clouds: the game reads the missing
     * digits as fully transparent and draws no clouds at all. 0xAARRGGBB is used as it is.
     */
    private static Vector4fc translucent(int color) {
        return ARGB.vector4fFromARGB32((color >>> 24) == 0 ? 0xCC000000 | color : color);
    }
    
    /** Sets a float environment attribute only when configured and accepted on biomes (positional). */
    private static void setIfPresent(Biome.BiomeBuilder builder, EnvironmentAttribute<Float> attribute, Float value) {
        if (value != null && attribute.isPositional()) {
            builder.setAttribute(attribute, value);
        }
    }
    
    public static String createBiomeID(ConfigPack pack, com.dfsek.terra.api.registry.key.RegistryKey biomeID) {
        if (pack.isNamesMinimized()) {
            return biomeID.getID().toLowerCase(Locale.ROOT);
        }
        
        return pack.getID().toLowerCase() + "/" + biomeID.getNamespace().toLowerCase(Locale.ROOT) + "/" + biomeID.getID().toLowerCase(Locale.ROOT);
    }
}
