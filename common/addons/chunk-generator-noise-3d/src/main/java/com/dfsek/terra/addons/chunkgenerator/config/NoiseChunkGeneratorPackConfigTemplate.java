package com.dfsek.terra.addons.chunkgenerator.config;

import com.dfsek.tectonic.api.config.template.ConfigTemplate;
import com.dfsek.tectonic.api.config.template.annotations.Default;
import com.dfsek.tectonic.api.config.template.annotations.Value;

import com.dfsek.terra.addons.chunkgenerator.generation.math.SlantCalculationMethod;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.AquiferSettings;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.NaturalSettings;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.RiverLevels;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.RiverSettings;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.Storeys;
import com.dfsek.terra.addons.chunkgenerator.generation.natural.Tunnels;
import com.dfsek.terra.api.block.state.BlockState;

import java.util.List;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.noise.NoiseSampler;
import com.dfsek.terra.api.properties.Properties;


public class NoiseChunkGeneratorPackConfigTemplate implements ConfigTemplate, Properties {
    @Value("blend.terrain.elevation")
    @Default
    private @Meta int elevationBlend = 4;

    @Value("carving.resolution.horizontal")
    @Default
    private @Meta int horizontalRes = 4;

    @Value("carving.resolution.vertical")
    @Default
    private @Meta int verticalRes = 2;

    @Value("slant.calculation-method")
    @Default
    private @Meta SlantCalculationMethod slantCalculationMethod = SlantCalculationMethod.Derivative;

    @Value("slant.disable-palettes")
    @Default
    private @Meta boolean disableSlantPalettes = false;

    @Value("natural.interpolation.smooth")
    @Default
    private @Meta boolean smoothInterpolation = false;

    @Value("natural.blend.gaussian")
    @Default
    private @Meta boolean gaussianBlend = false;

    @Value("natural.blend.warp.sampler")
    @Default
    private @Meta NoiseSampler blendWarp = null;

    @Value("natural.blend.warp.amplitude")
    @Default
    private @Meta double blendWarpAmplitude = 8;

    /** Blocks over which the ground of two biomes mixes at their border, instead of a straight line (0 = off). */
    @Value("natural.palette-blend")
    @Default
    private @Meta int paletteBlend = 0;
    
    @Value("natural.palette-depth.sampler")
    @Default
    private @Meta NoiseSampler paletteDepth = null;

    @Value("natural.palette-depth.amount")
    @Default
    private @Meta double paletteDepthAmount = 0.5;

    /** Height of the water of each column, or -1000 where there is none: see Waters. */
    @Value("natural.waters")
    @Default
    private @Meta NoiseSampler waters = null;

    /** Whether the part after the point of that height counts: water then goes down in layers of an eighth of a block. */
    @Value("natural.water-layers")
    @Default
    private @Meta boolean waterLayers = false;

    /** The floor and the roof of a tunnel in each column, or -1000 for the roof where there is none: see Tunnels. */
    @Value("natural.tunnels.floor")
    @Default
    private @Meta NoiseSampler tunnelFloor = null;

    @Value("natural.tunnels.roof")
    @Default
    private @Meta NoiseSampler tunnelRoof = null;

    /** Caves one over the other: the floors, the roofs and the heights of the water of each storey. See Storeys. */
    @Value("natural.storeys.floors")
    @Default
    private @Meta List<@Meta NoiseSampler> storeyFloors = List.of();

    @Value("natural.storeys.roofs")
    @Default
    private @Meta List<@Meta NoiseSampler> storeyRoofs = List.of();

    @Value("natural.storeys.fluids")
    @Default
    private @Meta List<@Meta NoiseSampler> storeyFluids = List.of();

    /** Which storey has the block of "molten" instead of water, counted from 0. -1 is none. */
    @Value("natural.storeys.lava")
    @Default
    private @Meta int storeyLava = -1;

    @Value("natural.storeys.molten")
    @Default
    private @Meta BlockState storeyMolten = null;

    @Value("natural.erosion.sampler")
    @Default
    private @Meta NoiseSampler erosion = null;

    @Value("natural.erosion.strength")
    @Default
    private @Meta double erosionStrength = 0.1;

    @Value("natural.aquifers.enabled")
    @Default
    private @Meta boolean aquifers = false;

    @Value("natural.aquifers.base-level")
    @Default
    private @Meta int aquiferBaseLevel = 30;

    @Value("natural.aquifers.level.sampler")
    @Default
    private @Meta NoiseSampler aquiferLevel = NoiseSampler.zero();

    @Value("natural.aquifers.level.amplitude")
    @Default
    private @Meta double aquiferLevelAmplitude = 24;

    @Value("natural.aquifers.presence.sampler")
    @Default
    private @Meta NoiseSampler aquiferPresence = NoiseSampler.zero();

    @Value("natural.aquifers.presence.threshold")
    @Default
    private @Meta double aquiferThreshold = -1;

    @Value("natural.aquifers.min-cover")
    @Default
    private @Meta int aquiferMinCover = 4;

    @Value("natural.carver-edge.sampler")
    @Default
    private @Meta NoiseSampler carverEdge = null;

    @Value("natural.carver-edge.width")
    @Default
    private @Meta double carverEdgeWidth = 0.15;

    @Value("natural.rivers.enabled")
    @Default
    private @Meta boolean rivers = false;

    @Value("natural.rivers.path")
    @Default
    private @Meta NoiseSampler riverPath = NoiseSampler.zero();

    @Value("natural.rivers.width")
    @Default
    private @Meta double riverWidth = 0.02;

    @Value("natural.rivers.valley-width")
    @Default
    private @Meta double riverValleyWidth = 0.08;

    @Value("natural.rivers.depth")
    @Default
    private @Meta double riverDepth = 4;

    @Value("natural.rivers.valley-slope")
    @Default
    private @Meta double riverValleySlope = 0.05;

    @Value("natural.rivers.water-level")
    @Default
    private @Meta int riverWaterLevel = 62;

    @Value("natural.rivers.water-level-warp.sampler")
    @Default
    private @Meta NoiseSampler riverLevelWarp = null;

    @Value("natural.rivers.water-level-warp.amplitude")
    @Default
    private @Meta double riverLevelWarpAmplitude = 0;

    @Value("natural.rivers.meander.sampler")
    @Default
    private @Meta NoiseSampler riverMeander = null;

    @Value("natural.rivers.meander.amplitude")
    @Default
    private @Meta double riverMeanderAmplitude = 24;

    public int getElevationBlend() {
        return elevationBlend;
    }

    public int getHorizontalRes() {
        return horizontalRes;
    }

    public int getVerticalRes() {
        return verticalRes;
    }

    public SlantCalculationMethod getSlantCalculationMethod() {
        return slantCalculationMethod;
    }

    public boolean isSlantPalettesEnabled() {
        return !disableSlantPalettes;
    }

    @Value("natural.river-levels.enabled")
    @Default
    private @Meta boolean riverLevelsEnabled = false;

    @Value("natural.river-levels.biome-tag")
    @Default
    private @Meta String riverLevelsTag = "RIVER_LEVELS";

    @Value("natural.river-levels.step")
    @Default
    private @Meta int riverLevelsStep = 4;

    @Value("natural.river-levels.path")
    @Default
    private @Meta NoiseSampler riverLevelsPath = NoiseSampler.zero();

    @Value("natural.river-levels.width")
    @Default
    private @Meta double riverLevelsWidth = 0.04;

    @Value("natural.river-levels.height")
    @Default
    private @Meta NoiseSampler riverLevelsHeight = NoiseSampler.zero();

    @Value("natural.river-levels.smooth-radius")
    @Default
    private @Meta int riverLevelsSmooth = 6;

    @Value("natural.river-levels.sea-level")
    @Default
    private @Meta int riverLevelsSea = 62;

    @Value("natural.river-levels.source-height")
    @Default
    private @Meta int riverLevelsSource = 150;

    @Value("natural.river-levels.source-fade")
    @Default
    private @Meta int riverLevelsFade = 24;

    @Value("natural.river-levels.depth")
    @Default
    private @Meta int riverLevelsDepth = 4;

    @Value("natural.river-levels.bank-width")
    @Default
    private @Meta int riverLevelsBank = 8;

    @Value("natural.river-levels.terrace-width")
    @Default
    private @Meta int riverLevelsTerrace = 3;

    @Value("natural.river-levels.bed-blocks")
    @Default
    private @Meta List<BlockState> riverLevelsBed = List.of();

    /** Natural terrain features; everything off (vanilla, bit-identical) unless configured under "natural". */
    public NaturalSettings getNatural() {
        AquiferSettings aquiferSettings = aquifers
            ? new AquiferSettings(aquiferBaseLevel, aquiferLevel, aquiferLevelAmplitude, aquiferPresence, aquiferThreshold,
                aquiferMinCover)
            : null;
        RiverSettings riverSettings = rivers
            ? new RiverSettings(riverPath, riverWidth, riverValleyWidth, riverDepth, riverValleySlope, riverWaterLevel,
                riverLevelWarp, riverLevelWarpAmplitude, riverMeander, riverMeanderAmplitude)
            : null;
        NaturalSettings settings = new NaturalSettings(smoothInterpolation, gaussianBlend, blendWarp, blendWarpAmplitude,
            paletteDepth, paletteDepthAmount, erosion, erosionStrength, aquiferSettings, carverEdge, carverEdgeWidth,
            riverSettings, riverLevelsEnabled
                           ? new RiverLevels(riverLevelsTag, Math.max(1, riverLevelsStep), riverLevelsPath, riverLevelsWidth,
                riverLevelsHeight, riverLevelsSmooth, riverLevelsSea, riverLevelsSource, riverLevelsFade, Math.max(1, riverLevelsDepth),
                riverLevelsBank, riverLevelsTerrace, riverLevelsBed)
                           : null, Math.max(0, Math.min(16, paletteBlend)), waters, waterLayers,
            tunnelFloor == null || tunnelRoof == null ? null : new Tunnels(tunnelFloor, tunnelRoof),
            storeyFloors.isEmpty() ? null : new Storeys(storeyFloors, storeyRoofs, storeyFluids, storeyMolten == null ? -1 : storeyLava, storeyMolten));
        return settings.any() ? settings : NaturalSettings.OFF;
    }
}
