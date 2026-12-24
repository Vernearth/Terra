/*
 * Copyright (c) 2020-2025 Polyhedral Development
 *
 * The Terra Core Addons are licensed under the terms of the MIT License. For more details,
 * reference the LICENSE file in this module's root directory.
 */

package com.dfsek.terra.addons.noise;

import com.dfsek.terra.addons.noise.paralithic.ExpressionEnvironment;
import com.dfsek.terra.addons.noise.paralithic.WorldValues;
import com.dfsek.paralithic.eval.parser.Parser.ParseOptions;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import com.dfsek.terra.addons.manifest.api.AddonInitializer;
import com.dfsek.terra.addons.noise.config.*;
import com.dfsek.terra.addons.noise.config.templates.*;
import com.dfsek.terra.addons.noise.config.templates.noise.*;
import com.dfsek.terra.addons.noise.config.templates.noise.fractal.*;
import com.dfsek.terra.addons.noise.config.templates.normalizer.*;
import com.dfsek.terra.addons.noise.math.CubicSpline;
import com.dfsek.terra.addons.noise.samplers.arithmetic.*;
import com.dfsek.terra.addons.noise.samplers.noise.*;
import com.dfsek.terra.addons.noise.samplers.noise.random.*;
import com.dfsek.terra.addons.noise.samplers.noise.simplex.*;
import com.dfsek.terra.addons.noise.samplers.noise.value.*;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.addon.BaseAddon;
import com.dfsek.terra.api.event.events.config.pack.ConfigPackPostLoadEvent;
import com.dfsek.terra.api.event.events.config.pack.ConfigPackPreLoadEvent;
import com.dfsek.terra.addons.noise.world.WorldMath;
import com.dfsek.terra.addons.noise.world.WorldTemplate;
import com.dfsek.terra.api.event.functional.FunctionalEventHandler;
import com.dfsek.terra.api.inject.annotations.Inject;
import com.dfsek.terra.api.noise.*;
import com.dfsek.terra.api.registry.CheckedRegistry;
import com.dfsek.terra.api.util.reflection.TypeKey;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import java.util.*;
import java.util.function.Supplier;


public class NoiseAddon implements AddonInitializer {
  public static final TypeKey<Supplier<ObjectTemplate<NoiseSampler>>> NOISE_SAMPLER_TOKEN = new TypeKey<>() {
  };
  @Inject
  private Platform plugin;
  
  @Inject
  private BaseAddon addon;
  
  @Override
  public void initialize() {
    plugin.getEventManager().getHandler(FunctionalEventHandler.class).register(addon, ConfigPackPreLoadEvent.class).then(event -> {
      ParseOptions expressionParseOptions = event.getPack().getExpressionParseOptions();
      
      CheckedRegistry<Supplier<ObjectTemplate<NoiseSampler>>> noiseRegistry = event.getPack().getOrCreateRegistry(NOISE_SAMPLER_TOKEN);
      event.getPack().applyLoader(CellularSampler.DistanceFunction.class, (type, o, loader, depthTracker) -> CellularSampler.DistanceFunction.valueOf((String) o)).applyLoader(CellularSampler.ReturnType.class, (type, o, loader, depthTracker) -> CellularSampler.ReturnType.valueOf((String) o)).applyLoader(DistanceSampler.DistanceFunction.class, (type, o, loader, depthTracker) -> DistanceSampler.DistanceFunction.valueOf((String) o)).applyLoader(DimensionApplicableNoiseSampler.class, DimensionApplicableNoiseSampler::new).applyLoader(FunctionTemplate.class, () -> new FunctionTemplate(expressionParseOptions)).applyLoader(CubicSpline.Point.class, CubicSplinePointTemplate::new).applyLoader(DerivativeNoiseSampler.class, DerivativeNoiseSamplerTemplate::new);
      
      noiseRegistry.register(addon.key("LINEAR"), LinearNormalizerTemplate::new);
      noiseRegistry.register(addon.key("LINEAR_MAP"), LinearMapNormalizerTemplate::new);
      noiseRegistry.register(addon.key("NORMAL"), NormalNormalizerTemplate::new);
      noiseRegistry.register(addon.key("CLAMP"), ClampNormalizerTemplate::new);
      noiseRegistry.register(addon.key("PROBABILITY"), ProbabilityNormalizerTemplate::new);
      noiseRegistry.register(addon.key("SCALE"), ScaleNormalizerTemplate::new);
      noiseRegistry.register(addon.key("POSTERIZATION"), PosterizationNormalizerTemplate::new);
      noiseRegistry.register(addon.key("CUBIC_SPLINE"), CubicSplineNormalizerTemplate::new);
      noiseRegistry.register(addon.key("ABS"), AbsNormalizerTemplate::new);
      noiseRegistry.register(addon.key("INVERT"), InvertNormalizerTemplate::new);
      noiseRegistry.register(addon.key("POWER"), PowerNormalizerTemplate::new);
      noiseRegistry.register(addon.key("SMOOTHSTEP"), SmoothstepNormalizerTemplate::new);
      
      noiseRegistry.register(addon.key("IMAGE"), ImageSamplerTemplate::new);
      
      noiseRegistry.register(addon.key("DOMAIN_WARP"), DomainWarpTemplate::new);
      
      noiseRegistry.register(addon.key("FBM"), BrownianMotionTemplate::new);
      noiseRegistry.register(addon.key("PING_PONG"), PingPongTemplate::new);
      noiseRegistry.register(addon.key("RIDGED"), RidgedFractalTemplate::new);
      noiseRegistry.register(addon.key("PRISM"), PrismFractalTemplate::new);
      noiseRegistry.register(addon.key("PULSE"), PulseFractalTemplate::new);
      noiseRegistry.register(addon.key("SPIRAL"), SpiralFoldFractalTemplate::new);
      noiseRegistry.register(addon.key("TERRACE"), TerraceFractalTemplate::new);
      noiseRegistry.register(addon.key("BILLOW"), BillowFractalTemplate::new);
      noiseRegistry.register(addon.key("HYBRID_MULTI"), HybridMultiFractalTemplate::new);
      
      
      noiseRegistry.register(addon.key("OPEN_SIMPLEX_2"), () -> new SimpleNoiseTemplate(OpenSimplex2Sampler::new));
      noiseRegistry.register(addon.key("OPEN_SIMPLEX_2S"), () -> new SimpleNoiseTemplate(OpenSimplex2SSampler::new));
      noiseRegistry.register(addon.key("PERLIN"), () -> new SimpleNoiseTemplate(PerlinSampler::new));
      noiseRegistry.register(addon.key("SIMPLEX"), () -> new SimpleNoiseTemplate(SimplexSampler::new));
      noiseRegistry.register(addon.key("GABOR"), GaborNoiseTemplate::new);
      noiseRegistry.register(addon.key("PSEUDOEROSION"), PseudoErosionTemplate::new);
      
      // Register new noise types
      noiseRegistry.register(addon.key("WAVE_INTERFERENCE"), WaveInterferenceNoiseTemplate::new);
      noiseRegistry.register(addon.key("RADIAL_SHELL"), RadialShellNoiseTemplate::new);
      noiseRegistry.register(addon.key("DIAMOND_LATTICE"), DiamondLatticeNoiseTemplate::new);
      
      // Register new noise types
      noiseRegistry.register(addon.key("GRAVITY_WELL"), GravityWellNoiseTemplate::new);
      noiseRegistry.register(addon.key("VORTEX_FIELD"), VortexFieldNoiseTemplate::new);
      noiseRegistry.register(addon.key("TRUE_SPIRAL"), TrueSpiralNoiseTemplate::new);
      noiseRegistry.register(addon.key("MOIRE_PATTERN"), MoirePatternNoiseTemplate::new);
      noiseRegistry.register(addon.key("FOLDED_PLANE"), FoldedPlaneNoiseTemplate::new);
      noiseRegistry.register(addon.key("CHECKERBOARD"), CheckerboardNoiseTemplate::new);
      noiseRegistry.register(addon.key("BLEND"), BlendSamplerTemplate::new);
      
      noiseRegistry.register(addon.key("VALUE"), () -> new SimpleNoiseTemplate(ValueSampler::new));
      noiseRegistry.register(addon.key("VALUE_CUBIC"), () -> new SimpleNoiseTemplate(ValueCubicSampler::new));
      
      noiseRegistry.register(addon.key("CELLULAR"), CellularNoiseTemplate::new);
      
      noiseRegistry.register(addon.key("WHITE_NOISE"), () -> new SimpleNoiseTemplate(WhiteNoiseSampler::new));
      noiseRegistry.register(addon.key("POSITIVE_WHITE_NOISE"), () -> new SimpleNoiseTemplate(PositiveWhiteNoiseSampler::new));
      noiseRegistry.register(addon.key("GAUSSIAN"), () -> new SimpleNoiseTemplate(GaussianNoiseSampler::new));
      
      noiseRegistry.register(addon.key("DISTANCE"), DistanceSamplerTemplate::new);
      
      noiseRegistry.register(addon.key("CONSTANT"), ConstantNoiseTemplate::new);
      
      noiseRegistry.register(addon.key("KERNEL"), KernelTemplate::new);
      
      noiseRegistry.register(addon.key("LINEAR_HEIGHTMAP"), LinearHeightmapSamplerTemplate::new);
      noiseRegistry.register(addon.key("TRANSLATE"), TranslateSamplerTemplate::new);
      
      noiseRegistry.register(addon.key("ADD"), () -> new BinaryArithmeticTemplate<>(AdditionSampler::new));
      noiseRegistry.register(addon.key("SUB"), () -> new BinaryArithmeticTemplate<>(SubtractionSampler::new));
      noiseRegistry.register(addon.key("MUL"), () -> new BinaryArithmeticTemplate<>(MultiplicationSampler::new));
      noiseRegistry.register(addon.key("DIV"), () -> new BinaryArithmeticTemplate<>(DivisionSampler::new));
      noiseRegistry.register(addon.key("MAX"), () -> new BinaryArithmeticTemplate<>(MaxSampler::new));
      noiseRegistry.register(addon.key("MIN"), () -> new BinaryArithmeticTemplate<>(MinSampler::new));
      
      noiseRegistry.register(addon.key("CACHE"), CacheSamplerTemplate::new);
      
      
      var environment = new ExpressionEnvironment(expressionParseOptions, event.getPack(), event.loadTemplate(new WorldValues()));
      event.getPack().getContext().put(environment.params());
      String worldFile = event.loadTemplate(new WorldTemplate()).path();
      WorldMath world = worldFile == null ? null : new WorldMath(event.getPack(), plugin, environment, worldFile);
      Map<String, DimensionApplicableNoiseSampler> packSamplers = new Object2ObjectLinkedOpenHashMap<>();
      Map<String, FunctionTemplate> packFunctions = new Object2ObjectLinkedOpenHashMap<>();
      noiseRegistry.register(addon.key("EXPRESSION"), () -> new ExpressionFunctionTemplate(packSamplers, packFunctions, environment));
      noiseRegistry.register(addon.key("EXPRESSION_NORMALIZER"), () -> new ExpressionNormalizerTemplate(packSamplers, packFunctions, environment));
      
      NoiseConfigPackTemplate template = event.loadTemplate(new NoiseConfigPackTemplate());
      packSamplers.putAll(template.getSamplers());
      packFunctions.putAll(template.getFunctions());
      event.getPack().getContext().put(template);
      if (world != null) world.calculate(packSamplers, packFunctions);
    }).priority(50).failThrough();
    plugin.getEventManager().getHandler(FunctionalEventHandler.class).register(addon, ConfigPackPostLoadEvent.class).then(event -> {
      if (event.getPack().getContext().has(WorldMath.class)) event.getPack().getContext().get(WorldMath.class).decide();
    }).failThrough();
  }
}
