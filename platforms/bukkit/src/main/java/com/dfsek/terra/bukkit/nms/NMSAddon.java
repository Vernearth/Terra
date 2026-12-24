package com.dfsek.terra.bukkit.nms;

import com.dfsek.terra.AbstractPlatform;

import com.dfsek.terra.bukkit.structure.feature.VanillaFeatureConfigType;
import net.minecraft.world.entity.EntityTypes;
import com.dfsek.tectonic.api.config.template.dynamic.*;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.event.events.config.ConfigurationLoadEvent;
import com.dfsek.terra.api.event.events.config.pack.ConfigPackPreLoadEvent;
import com.dfsek.terra.api.event.functional.FunctionalEventHandler;
import com.dfsek.terra.api.properties.*;
import com.dfsek.terra.api.registry.key.RegistryKey;
import com.dfsek.terra.api.structure.feature.Feature;
import com.dfsek.terra.api.util.reflection.TypeKey;
import com.dfsek.terra.api.world.biome.Biome;
import com.dfsek.terra.api.world.chunk.generation.stage.GenerationStage;
import com.dfsek.terra.bukkit.*;
import com.dfsek.terra.bukkit.events.*;
import com.dfsek.terra.bukkit.feature.FeatureGenerationStage;
import com.dfsek.terra.bukkit.feature.config.*;
import com.dfsek.terra.bukkit.nms.config.*;
import com.dfsek.terra.bukkit.structure.config.BetterStructureConfigType;
import com.dfsek.terra.bukkit.structure.posprocessor.*;
import com.dfsek.terra.bukkit.structure.replacement.*;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.*;
import net.minecraft.world.attribute.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.level.biome.MobSpawnSettings;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.*;
import java.util.function.Supplier;


public class NMSAddon extends BukkitAddon {
  
  public static final TypeKey<BiomeEvent> WORLD_EVENT_TYPE_KEY = new TypeKey<>() {
  };
  
  public static final TypeKey<Supplier<ObjectTemplate<GenerationStage>>> STAGE_TYPE_KEY = new TypeKey<>() {
  };
  
  public static final TypeKey<@Meta List<@Meta Feature>> FEATURE_LIST_TYPE_KEY = new TypeKey<>() {
  };
  
  public static PropertyKey<BiomeFeatures> BIOME_FEATURES_KEY;
  
  public NMSAddon(AbstractPlatform platform) {
    super(platform);
  }
  
  @Override
  public void initialize() {
    super.initialize();
    
    
    terraBukkitPlugin.getEventManager()
      .getHandler(FunctionalEventHandler.class)
      .register(this, ConfigurationLoadEvent.class)
      .then(event -> {
        if (event.is(Biome.class)) {
          var context = event.getLoadedObject(Biome.class).getContext();
          try {
            context.put(event.load(new VanillaBiomeProperties()));
          } catch (RuntimeException e) { // the event system would only log it, and the biome would break later
            String id = event.getLoadedObject(Biome.class).getID();
            context.put(new VanillaBiomeProperties());
            com.dfsek.terra.config.diagnostic.PackReports.warn(null, report -> report.unread("BIOME", id,
              "The colors, sounds, particles and spawns of " + id + " are the vanilla ones until this is fixed.", e));
          }
          context.put(BiomeAttributes.load(event, event.getLoadedObject(Biome.class).getID()));
          
          var loaded = event.load(new BiomeEvents());
          if (!loaded.getEvents().isEmpty()) {
            System.out.println("Loaded " + loaded.getEvents().size() + " biome events for biome " + event.getLoadedObject(Biome.class).getID());
            context.put(loaded);
          }
        }
      })
      .global();
    
    terraBukkitPlugin.getEventManager()
      .getHandler(FunctionalEventHandler.class)
      .register(this, ConfigPackPreLoadEvent.class)
      .then(event -> {
        
        var pack = event.getPack();
        pack.applyLoader(BiomeEvents.class, BiomeEvents.Loader);
        pack.applyLoader(BiomeEvent.class, new BiomeEventLoader());
        pack.applyLoader(ReplacementSystem.class, new ReplacementSystemLoader());
        com.dfsek.terra.bukkit.structure.StructureLoaders.register(pack);
        pack.applyLoader(PositionProcessor.class, new PositionProcessorLoader());
        
        pack.applyLoader(Identifier.class, ResourceLocationLoader.INSTANCE);
        pack.applyLoader(RawValue.class, RawValue.LOADER);
        pack.getContext().put(event.loadTemplate(new com.dfsek.terra.bukkit.nms.dimension.DimensionOptions()));
        pack.applyLoader(EntityType.class, EntityTypeTemplate::new);
        pack.applyLoader(VillagerType.class, VillagerTypeTemplate::new);
        
        pack.applyLoader(SpawnEntryTemplate.class, SpawnEntryTemplate::new);
        pack.applyLoader(MythicSpawnTemplate.class, MythicSpawnTemplate::new);
        pack.applyLoader(SpawnTypeConfig.class, SpawnTypeConfig::new);
        pack.applyLoader(SpawnCostConfig.class, SpawnCostConfig::new);
        pack.applyLoader(MobSpawnSettings.class, SpawnSettingsTemplate::new);
        
        pack.applyLoader(SoundEvent.class, SoundEventTemplate::new);
        pack.applyLoader(AmbientAdditionsSettings.class, BiomeAdditionsSoundTemplate::new);
        pack.applyLoader(AmbientMoodSettings.class, BiomeMoodSoundTemplate::new);
        pack.applyLoader(AmbientParticle.class, BiomeParticleConfigTemplate::new);
        pack.applyLoader(Music.class, MusicSoundTemplate::new);
        
        pack.registerConfigType(new BetterStructureConfigType(), RegistryKey.of("vernearth", "BETTER_STRUCTURE"), 1);
        pack.registerConfigType(new com.dfsek.terra.bukkit.structure.config.AssemblyConfigType(), RegistryKey.of("vernearth", "ASSEMBLY"), 1);
        pack.registerConfigType(new VanillaFeatureConfigType(), RegistryKey.of("vernearth", "VANILLA_FEATURE"), 1);


//        var eventRegistry = pack.getOrCreateRegistry(WORLD_EVENT_TYPE_KEY);
//        eventRegistry.register(RegistryKey.of("mare", "meteor"), (world, pos, biome) -> {
//          if (Math.random() >= 0.00001) {
//            return;
//          }
//
//          if (world instanceof ServerWorld serverWorld) {
//            var level = ((CraftWorld) world.getHandle()).getHandle();
//            var blockPos = new BlockPos(pos.getBlockX(), 130 + level.random.nextInt(15, 30), pos.getBlockZ());
//
//            var entity = new MeteorBlockDisplayEntity(level);
//            entity.setPos(blockPos.getX(), blockPos.getY(), blockPos.getZ());
//            level.addFreshEntity(entity);
//          }
//        });
      
      })
      .failThrough()
      .global();
    
    BIOME_FEATURES_KEY = Context.create(BiomeFeatures.class);
    terraBukkitPlugin.getEventManager()
      .getHandler(FunctionalEventHandler.class)
      .register(this, ConfigPackPreLoadEvent.class)
      .then(event -> {
        var types = event.getPack().getOrCreateRegistry(STAGE_TYPE_KEY);
        types.register(this.key("FEATURE"), () -> new FeatureStageTemplate(terraBukkitPlugin, BIOME_FEATURES_KEY));
        types.register(this.key("SITE"), com.dfsek.terra.bukkit.structure.SiteStage.Template::new);
        types.register(this.key("STEPS"), com.dfsek.terra.bukkit.feature.StepStage.Template::new);
      })
      .failThrough().global();
    
    terraBukkitPlugin.getEventManager()
      .getHandler(FunctionalEventHandler.class)
      .register(this, com.dfsek.terra.api.event.events.config.pack.ConfigPackPostLoadEvent.class)
      .then(event -> {
        com.dfsek.terra.bukkit.structure.Assembly.prepareAll(event.getPack());
        com.dfsek.terra.bukkit.structure.SiteStage.prepareAll(event.getPack());
        com.dfsek.terra.bukkit.feature.StepStage.prepareAll(event.getPack());
      })
      .failThrough().global();
    
    terraBukkitPlugin.getEventManager()
      .getHandler(FunctionalEventHandler.class)
      .register(this, ConfigurationLoadEvent.class)
      .then(event -> {
        if (event.is(Biome.class)) {
          DynamicTemplate.Builder templateBuilder = DynamicTemplate.builder();
          
          List<FeatureGenerationStage> featureGenerationStages = new ObjectArrayList<>();
          event.getPack().getStages().forEach(stage -> {
            if (stage instanceof FeatureGenerationStage featureGenerationStage) {
              featureGenerationStages.add(featureGenerationStage);
              templateBuilder
                .value(featureGenerationStage.getID(),
                  DynamicValue
                    .builder("features." + featureGenerationStage.getID(), List.class)
                    .annotatedType(FEATURE_LIST_TYPE_KEY.getAnnotatedType())
                    .setDefault(Collections.emptyList())
                    .build());
            }
          });
          
          DynamicTemplate template = event.load(templateBuilder.build());
          
          Map<String, List<Feature>> features = new Object2ObjectOpenHashMap<>();
          
          featureGenerationStages.forEach(stage -> features.put(stage.getID(), template.get(stage.getID(), List.class)));
          
          event.getLoadedObject(Biome.class).getContext().put(BIOME_FEATURES_KEY, new BiomeFeatures(features));
        }
      })
      .failThrough().global();
  }
}
