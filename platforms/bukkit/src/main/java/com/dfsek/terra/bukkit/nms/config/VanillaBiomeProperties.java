package com.dfsek.terra.bukkit.nms.config;

import com.dfsek.tectonic.api.config.template.ConfigTemplate;
import com.dfsek.tectonic.api.config.template.annotations.*;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.properties.Properties;
import net.minecraft.sounds.*;
import net.minecraft.world.attribute.*;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.level.biome.Biome.TemperatureModifier;
import net.minecraft.world.level.biome.BiomeSpecialEffects.GrassColorModifier;
import net.minecraft.world.level.biome.MobSpawnSettings;

import java.util.List;


public class VanillaBiomeProperties implements ConfigTemplate, Properties {
    @Value("colors.grass")
    @Default
    private Integer grassColor = null;
    
    @Value("colors.fog")
    @Default
    private Integer fogColor = null;
    
    @Value("colors.water")
    @Default
    private Integer waterColor = null;
    
    @Value("colors.water-fog")
    @Default
    private Integer waterFogColor = null;
    
    @Value("colors.foliage")
    @Default
    private Integer foliageColor = null;
    
    @Value("colors.sky")
    @Default
    private Integer skyColor = null;
    
    @Value("colors.skylight")
    @Default
    public Integer skyLightColor = null;
    
    @Value("colors.cloud")
    @Default
    public Integer cloudColor = null;
    
    @Value("colors.sunset")
    @Default
    public Integer sunsetColor = null;
    
    @Value("colors.blocklight")
    @Default
    public Integer blockLightColor = null;
    
    @Value("colors.ambient")
    @Default
    public Integer ambientColor = null;
    
    @Value("colors.night-vision")
    @Default
    public Integer nightVisionColor = null;
    
    @Value("attributes.fastlava")
    @Default
    public Boolean fastlava = null;
    
    @Value("attributes.cloudheight")
    @Default
    public Float cloudHeight = null;
    
    @Value("colors.dry-foliage")
    @Default
    public Integer dryFoliageColor = null;
    
    @Value("attributes.fog-start")
    @Default
    public Float fogStart = null;
    
    @Value("attributes.fog-end")
    @Default
    public Float fogEnd = null;
    
    @Value("attributes.sky-fog-end")
    @Default
    public Float skyFogEnd = null;
    
    @Value("attributes.cloud-fog-end")
    @Default
    public Float cloudFogEnd = null;
    
    @Value("attributes.water-fog-start")
    @Default
    public Float waterFogStart = null;
    
    @Value("attributes.water-fog-end")
    @Default
    public Float waterFogEnd = null;
    
    @Value("attributes.sky-light-factor")
    @Default
    public Float skyLightFactor = null;
    
    @Value("attributes.star-brightness")
    @Default
    public Float starBrightness = null;
    
    @Value("attributes.music-volume")
    @Default
    public Float musicVolume = null;
    
    @Value("colors.modifier")
    @Default
    private GrassColorModifier grassColorModifier = null;
    
    @Value("particles")
    @Default
    private List<@Meta AmbientParticle> particleConfig = null;
    
    @Value("climate.precipitation")
    @Default
    private Boolean precipitation = null; // null = same as the base vanilla biome
    
    @Value("climate.temperature")
    @Default
    private Float temperature = null;
    
    @Value("climate.temperature-modifier")
    @Default
    private TemperatureModifier temperatureModifier = null;
    
    @Value("climate.downfall")
    @Default
    private Float downfall = null;
    
    @Value("sound.loop-sound.sound")
    @Default
    private SoundEvent loopSound = null;
    
    @Value("sound.mood-sound")
    @Default
    private AmbientMoodSettings moodSound = null;
    
    @Value("sound.additions-sound")
    @Default
    private List<@Meta AmbientAdditionsSettings> additionsSound = null;
    
    @Value("sound.music")
    @Default
    private Music music = null;
    
    /** Music in creative mode and under water. Without them, {@code sound.music} plays everywhere. */
    @Value("sound.music-creative")
    @Default
    public Music creativeMusic = null;
    
    @Value("sound.music-underwater")
    @Default
    public Music underwaterMusic = null;
    
    @Value("spawning")
    @Default
    private MobSpawnSettings spawnSettings = null;
    
    /** Chance (0 to 1) of groups of animals in new chunks. */
    @Value("spawning.probability")
    @Default
    public Float creatureProbability = null;
    
    /** true = categories that {@code spawning} does not list keep the spawns of the vanilla base, instead of none. */
    @Value("spawning.inherit")
    @Default
    public Boolean inheritSpawns = null;
    
    @Value("mythic-spawns")
    @Default
    private List<@Meta MythicSpawnTemplate> mythicSpawns = null;
    
    public List<MythicSpawnTemplate> getMythicSpawns() {
        return mythicSpawns;
    }
    
    @Value("villager-type")
    @Default
    private VillagerType villagerType = null;
    
    public Integer getFogColor() {
        return fogColor;
    }
    
    public Integer getFoliageColor() {
        return foliageColor;
    }
    
    public Integer getGrassColor() {
        return grassColor;
    }
    
    public Integer getWaterColor() {
        return waterColor;
    }
    
    public Integer getWaterFogColor() {
        return waterFogColor;
    }
    
    public Integer getSkyColor() {
        return skyColor;
    }
    
    public GrassColorModifier getGrassColorModifier() {
        return grassColorModifier;
    }
    
    public List<AmbientParticle> getParticleConfig() {
        return particleConfig;
    }
    
    public Boolean getPrecipitation() {
        return precipitation;
    }
    
    public Float getTemperature() {
        return temperature;
    }
    
    public TemperatureModifier getTemperatureModifier() {
        return temperatureModifier;
    }
    
    public Float getDownfall() {
        return downfall;
    }
    
    public SoundEvent getLoopSound() {
        return loopSound;
    }
    
    public AmbientMoodSettings getMoodSound() {
        return moodSound;
    }
    
    public List<@Meta AmbientAdditionsSettings> getAdditionsSound() {
        return additionsSound;
    }
    
    public Music getMusic() {
        return music;
    }
    
    public MobSpawnSettings getSpawnSettings() {
        return spawnSettings;
    }
    
    public VillagerType getVillagerType() {
        return villagerType;
    }
}
