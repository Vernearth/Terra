/*
 * This file is part of Terra.
 *
 * Terra is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Terra is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Terra.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.dfsek.terra.config.pack;

import com.dfsek.terra.config.diagnostic.PackLoadException;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.concurrent.ConcurrentLinkedQueue;
import ca.solostudios.strata.version.*;
import com.dfsek.paralithic.eval.parser.Parser.ParseOptions;
import com.dfsek.tectonic.api.TypeRegistry;
import com.dfsek.tectonic.api.config.Configuration;
import com.dfsek.tectonic.api.config.template.object.ObjectTemplate;
import com.dfsek.tectonic.api.loader.*;
import com.dfsek.tectonic.api.loader.type.TypeLoader;
import com.dfsek.tectonic.yaml.YamlConfiguration;
import com.dfsek.terra.api.Platform;
import com.dfsek.terra.api.addon.BaseAddon;
import com.dfsek.terra.api.config.*;
import com.dfsek.terra.api.config.meta.Meta;
import com.dfsek.terra.api.event.events.config.*;
import com.dfsek.terra.api.event.events.config.pack.*;
import com.dfsek.terra.api.event.events.config.type.ConfigTypePostLoadEvent;
import com.dfsek.terra.api.properties.Context;
import com.dfsek.terra.api.registry.*;
import com.dfsek.terra.api.registry.key.RegistryKey;
import com.dfsek.terra.api.tectonic.ShortcutLoader;
import com.dfsek.terra.api.util.generic.Construct;
import com.dfsek.terra.api.util.generic.pair.Pair;
import com.dfsek.terra.api.util.reflection.*;
import com.dfsek.terra.api.util.vector.Vector3;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;
import com.dfsek.terra.api.world.chunk.generation.stage.GenerationStage;
import com.dfsek.terra.api.world.chunk.generation.util.provider.ChunkGeneratorProvider;
import com.dfsek.terra.config.fileloaders.*;
import com.dfsek.terra.config.loaders.GenericTemplateSupplierLoader;
import com.dfsek.terra.config.loaders.config.BufferedImageLoader;
import com.dfsek.terra.config.preprocessor.*;
import com.dfsek.terra.config.prototype.ProtoConfig;
import com.dfsek.terra.registry.*;
import com.google.common.collect.*;
import org.jetbrains.annotations.NotNull;
import org.slf4j.*;

import java.awt.image.BufferedImage;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.zip.*;


/**
 * Represents a Terra configuration pack.
 */
public class ConfigPackImpl implements ConfigPack {
  public static final TypeKey<ConfigType<?, ?>> CONFIG_TYPE_TYPE_KEY = new TypeKey<>() {
  };
  private static final Logger logger = LoggerFactory.getLogger(ConfigPackImpl.class);
  private final Context context = new Context();
  private final ConfigPackTemplate template = new ConfigPackTemplate();
  
  private final AbstractConfigLoader abstractConfigLoader = new AbstractConfigLoader();
  private final ConfigLoader selfLoader = new ConfigLoader();
  private final Platform platform;
  private final Loader loader;
  
  private final Map<BaseAddon, VersionRange> addons;
  
  private final BiomeProvider seededBiomeProvider;
  
  private final Map<Type, CheckedRegistryImpl<?>> registryMap = new Object2ObjectOpenHashMap<>();
  private final Map<Type, ShortcutHolder<?>> shortcuts = new Object2ObjectOpenHashMap<>();
  
  private final OpenRegistry<ConfigType<?, ?>> configTypeRegistry;
  private final TreeMap<Integer, List<Pair<RegistryKey, ConfigType<?, ?>>>> configTypes = new TreeMap<>();
  
  private final RegistryKey key;
  
  private final ParseOptions parseOptions;
  
  public ConfigPackImpl(File folder, Platform platform) {
    this(new FolderLoader(folder.toPath()), Construct.construct(() -> {
      try {
        return new YamlConfiguration(new FileInputStream(new File(folder, "pack.yml")), "pack.yml");
      } catch (FileNotFoundException e) {
        throw new UncheckedIOException("No pack.yml file found in " + folder.getAbsolutePath(), e);
      }
    }), platform);
  }
  
  public ConfigPackImpl(ZipFile file, Platform platform) {
    this(new ZIPLoader(file), Construct.construct(() -> {
      ZipEntry pack = null;
      Enumeration<? extends ZipEntry> entries = file.entries();
      while (entries.hasMoreElements()) {
        ZipEntry entry = entries.nextElement();
        if (entry.getName().equals("pack.yml")) pack = entry;
      }
      
      if (pack == null) throw new IllegalArgumentException("No pack.yml file found in " + file.getName());
      
      try {
        return new YamlConfiguration(file.getInputStream(pack), "pack.yml");
      } catch (IOException e) {
        throw new UncheckedIOException("Unable to load pack.yml from ZIP file", e);
      }
    }), platform);
  }
  
  @SuppressWarnings({"rawtypes", "unchecked"})
  private ConfigPackImpl(Loader loader, Configuration packManifest, Platform platform) {
    long start = System.nanoTime();
    
    this.loader = loader;
    this.platform = platform;
    this.configTypeRegistry = createConfigRegistry();
    
    register(selfLoader);
    platform.register(selfLoader);
    
    register(abstractConfigLoader);
    platform.register(abstractConfigLoader);
    
    ConfigPackAddonsTemplate addonsTemplate = new ConfigPackAddonsTemplate();
    selfLoader.load(addonsTemplate, packManifest);
    this.addons = addonsTemplate.getAddons();
    
    ConfigPackExpressionOptionsTemplate expressionOptionsTemplate = new ConfigPackExpressionOptionsTemplate();
    selfLoader.load(expressionOptionsTemplate, packManifest);
    this.parseOptions = expressionOptionsTemplate.getParseOptions();
    
    
    Map<String, Configuration> configurations = discoverConfigurations();
    registerMeta(configurations);
    
    platform.getEventManager().callEvent(
      new ConfigPackPreLoadEvent(this, template -> selfLoader.load(template, packManifest)));
    
    selfLoader.load(template, packManifest);
    
    String namespace;
    String id;
    if (template.getID().contains(":")) {
      namespace = template.getID().substring(0, template.getID().indexOf(":"));
      id = template.getID().substring(template.getID().indexOf(":") + 1);
    } else {
      id = template.getID();
      namespace = template.getID();
    }
    
    this.key = RegistryKey.of(namespace, id);
    
    logger.info("Loading config pack \"{}:{}\"", id, namespace);
    
    configTypes.values().forEach(list -> list.forEach(pair -> configTypeRegistry.register(pair.getLeft(), pair.getRight())));
    
    // Goes on after a config fails, to tell everything wrong with the pack at once instead of one mistake per reload.
    Queue<PackLoadException.Failure> failures = new ConcurrentLinkedQueue<>();
    ListMultimap<ConfigType<?, ?>, Configuration> multimap = configurations.values().parallelStream().collect(
      () -> Multimaps.newListMultimap(new ConcurrentHashMap<>(), ObjectArrayList::new), (configs, configuration) -> {
        if (configuration.contains("type")) { // Only sort configs with type key
          ProtoConfig config = new ProtoConfig();
          try {
            selfLoader.load(config, configuration);
            configs.put(config.getType(), configuration);
          } catch (RuntimeException e) {
            failures.add(new PackLoadException.Failure(null, configuration.getName(), e));
          }
        }
      }, ListMultimap::putAll);
    
    configTypeRegistry.forEach(configType -> {
      try {
        CheckedRegistry registry = getCheckedRegistry(configType.getTypeKey());
        abstractConfigLoader
          .loadConfigs(multimap.get(configType))
          .stream()
          .parallel()
          .map(configuration -> {
            var configId = configuration.getID();
            try {
              logger.debug("Loading abstract config {}", configId);
              Object loaded = ((ConfigFactory) configType.getFactory()).build(selfLoader.load(configType.getTemplate(this, platform), configuration), platform, this, configId);
              platform.getEventManager().callEvent(new ConfigurationLoadEvent(this, configuration, template -> selfLoader.load(template, configuration), configType, loaded));
              return Pair.of(configId, loaded);
            } catch (RuntimeException e) {
              failures.add(new PackLoadException.Failure(configTypeName(configType), configId, e));
              return null;
            }
          })
          .filter(Objects::nonNull)
          .toList()
          .forEach(pair -> registry.register(key(pair.getLeft()), pair.getRight()));
        platform.getEventManager().callEvent(new ConfigTypePostLoadEvent(configType, registry, this));
      } catch (RuntimeException e) { // an "extends" that leads nowhere fails the whole type
        failures.add(new PackLoadException.Failure(configTypeName(configType), null, e));
      }
    });
    failIfAny(failures);
    
    platform.getEventManager().callEvent(new ConfigPackPostLoadEvent(this, template -> selfLoader.load(template, packManifest)));
    logger.info("Loaded config pack \"{}:{}\" v{} by {} in {}ms.",
      namespace, id, getVersion().getFormatted(), template.getAuthor(), (System.nanoTime() - start) / 1000000.0D);
    
    
    ConfigPackPostTemplate packPostTemplate = new ConfigPackPostTemplate();
    selfLoader.load(packPostTemplate, packManifest);
    seededBiomeProvider =
      template.getBiomeCache() ? packPostTemplate.getProviderBuilder().caching(platform) : packPostTemplate.getProviderBuilder();
    checkDeadEntries();
  }
  
  private static void failIfAny(Queue<PackLoadException.Failure> failures) {
    if (!failures.isEmpty()) throw new PackLoadException(List.copyOf(failures));
  }

  /** The {@code type:} of the configs of this type. */
  private String configTypeName(ConfigType<?, ?> type) {
    return configTypes.values().stream().flatMap(List::stream).filter(pair -> pair.getRight() == type).findFirst()
      .map(pair -> pair.getLeft().getID()).orElse(null);
  }

  private Map<String, Configuration> discoverConfigurations() {
    Map<String, Configuration> configurations = new Object2ObjectOpenHashMap<>();
    platform.getEventManager().callEvent(new ConfigurationDiscoveryEvent(this, loader,
      (s, c) -> configurations.put(s.replace("\\", "/"),
        c))); // Create all the configs.
    return configurations;
  }
  
  private void registerMeta(Map<String, Configuration> configurations) {
    MetaStringPreprocessor stringPreprocessor = new MetaStringPreprocessor(configurations);
    selfLoader.registerPreprocessor(Meta.class, stringPreprocessor);
    abstractConfigLoader.registerPreprocessor(Meta.class, stringPreprocessor);
    
    MetaListLikePreprocessor listPreprocessor = new MetaListLikePreprocessor(configurations);
    selfLoader.registerPreprocessor(Meta.class, listPreprocessor);
    abstractConfigLoader.registerPreprocessor(Meta.class, listPreprocessor);
    
    MetaMapPreprocessor mapPreprocessor = new MetaMapPreprocessor(configurations);
    selfLoader.registerPreprocessor(Meta.class, mapPreprocessor);
    abstractConfigLoader.registerPreprocessor(Meta.class, mapPreprocessor);
    
    MetaValuePreprocessor valuePreprocessor = new MetaValuePreprocessor(configurations);
    selfLoader.registerPreprocessor(Meta.class, valuePreprocessor);
    abstractConfigLoader.registerPreprocessor(Meta.class, valuePreprocessor);
    
    MetaNumberPreprocessor numberPreprocessor = new MetaNumberPreprocessor(configurations, parseOptions);
    selfLoader.registerPreprocessor(Meta.class, numberPreprocessor);
    abstractConfigLoader.registerPreprocessor(Meta.class, numberPreprocessor);
  }
  
  @Override
  public <T> ConfigPackImpl applyLoader(Type type, TypeLoader<T> loader) {
    abstractConfigLoader.registerLoader(type, loader);
    selfLoader.registerLoader(type, loader);
    return this;
  }
  
  @Override
  public <T> ConfigPackImpl applyLoader(Type type, Supplier<ObjectTemplate<T>> loader) {
    abstractConfigLoader.registerLoader(type, loader);
    selfLoader.registerLoader(type, loader);
    return this;
  }
  
  @Override
  public void register(TypeRegistry registry) {
    registry.registerLoader(ConfigType.class, configTypeRegistry)
      .registerLoader(BufferedImage.class, new BufferedImageLoader(loader, this));
    registryMap.forEach(registry::registerLoader);
    shortcuts.forEach(registry::registerLoader); // overwrite with delegated shortcuts if present
  }
  
  @Override
  public ConfigPack registerConfigType(ConfigType<?, ?> type, RegistryKey key, int priority) {
    Set<RegistryKey> contained = new ObjectOpenHashSet<>();
    configTypes.forEach((p, configs) -> configs.forEach(pair -> {
      if (contained.contains(pair.getLeft())) throw new IllegalArgumentException("Duplicate config key: " + key);
      contained.add(key);
    }));
    configTypes.computeIfAbsent(priority, p -> new ObjectArrayList<>()).add(Pair.of(key, type));
    return this;
  }
  
  @Override
  public Map<BaseAddon, VersionRange> addons() {
    return addons;
  }
  
  @Override
  public BiomeProvider getBiomeProvider() {
    return seededBiomeProvider;
  }
  
  @SuppressWarnings("unchecked")
  @Override
  public <T> CheckedRegistry<T> getOrCreateRegistry(TypeKey<T> typeKey) {
    return (CheckedRegistry<T>) registryMap.computeIfAbsent(typeKey.getType(), c -> {
      OpenRegistry<T> registry = new OpenRegistryImpl<>(typeKey);
      selfLoader.registerLoader(c, registry);
      abstractConfigLoader.registerLoader(c, registry);
      logger.debug("Registered loader for registry of class {}", ReflectionUtil.typeToString(c));
      
      if (typeKey.getType() instanceof ParameterizedType param) {
        Type base = param.getRawType();
        if (base instanceof Class  // should always be true but we'll check anyways
          && Supplier.class.isAssignableFrom((Class<?>) base)) { // If it's a supplier
          Type supplied = param.getActualTypeArguments()[0]; // Grab the supplied type
          if (supplied instanceof ParameterizedType suppliedParam) {
            Type suppliedBase = suppliedParam.getRawType();
            if (suppliedBase instanceof Class // should always be true but we'll check anyways
              && ObjectTemplate.class.isAssignableFrom((Class<?>) suppliedBase)) {
              Type templateType = suppliedParam.getActualTypeArguments()[0];
              GenericTemplateSupplierLoader<?> loader = new GenericTemplateSupplierLoader<>(
                (Registry<Supplier<ObjectTemplate<Supplier<ObjectTemplate<?>>>>>) registry);
              selfLoader.registerLoader(templateType, loader);
              abstractConfigLoader.registerLoader(templateType, loader);
              logger.debug("Registered template loader for registry of class {}", ReflectionUtil.typeToString(templateType));
            }
          }
        }
      }
      
      return new CheckedRegistryImpl<>(registry);
    });
  }
  
  @Override
  public List<GenerationStage> getStages() {
    return template.getStages();
  }
  
  @Override
  public Loader getLoader() {
    return loader;
  }
  
  @Override
  public String getAuthor() {
    return template.getAuthor();
  }
  
  @Override
  public Version getVersion() {
    return template.getVersion();
  }
  
  @Override
  public ParseOptions getExpressionParseOptions() {
    return parseOptions;
  }
  
  @SuppressWarnings("unchecked,rawtypes")
  @Override
  public <T> ConfigPack registerShortcut(TypeKey<T> clazz, String shortcut, ShortcutLoader<T> loader) {
    ShortcutHolder<?> holder = shortcuts
      .computeIfAbsent(clazz.getType(), c -> new ShortcutHolder<>(getOrCreateRegistry(clazz)))
      .register(shortcut, (ShortcutLoader) loader);
    selfLoader.registerLoader(clazz.getType(), holder);
    abstractConfigLoader.registerLoader(clazz.getType(), holder);
    return this;
  }
  
  @Override
  public ChunkGeneratorProvider getGeneratorProvider() {
    return template.getGeneratorProvider();
  }
  
  @Override
  public boolean isNamesMinimized() {
    return template.isNamesMinized();
  }
  
  @Override
  public boolean vanillaStructures() {
    return template.vanillaStructures();
  }
  
  @Override
  public boolean vanillaCaves() {
    return template.vanillaCaves();
  }
  
  @Override
  public boolean vanillaMobs() {
    return template.vanillaMobs();
  }
  
  @Override
  public boolean vanillaDecorations() {
    return template.vanillaDecorations();
  }
  
  @Override
  public boolean vanillaRandomSpawn() {
    return template.vanillaRandomSpawn();
  }
  
  @Override
  public boolean vanillaStructureMobSpawn() {
    return template.vanillaStructureMobSpawn();
  }
  
  @Override
  public Vector3 getSpawnPoint() {
    return template.getSpawnPoint();
  }
  
  private OpenRegistry<ConfigType<?, ?>> createConfigRegistry() {
    return new OpenRegistryImpl<>(new Object2ObjectLinkedOpenHashMap<>(), CONFIG_TYPE_TYPE_KEY) {
      @Override
      public boolean register(@NotNull RegistryKey key, @NotNull ConfigType<?, ?> value) {
        if (!registryMap
          .containsKey(value.getTypeKey()
            .getType())) {
          OpenRegistry<?> openRegistry = new OpenRegistryImpl<>(value.getTypeKey());
          selfLoader.registerLoader(value.getTypeKey().getType(), openRegistry);
          abstractConfigLoader.registerLoader(value.getTypeKey().getType(), openRegistry);
          registryMap.put(value.getTypeKey().getType(), new CheckedRegistryImpl<>(openRegistry));
        }
        return super.register(key, value);
      }
    };
  }
  
  private void checkDeadEntries() {
    registryMap.forEach((clazz, pair) -> ((OpenRegistryImpl<?>) pair.registry())
      .getDeadEntries()
      .forEach((id, value) -> logger.debug("Dead entry in '{}' registry: '{}'", ReflectionUtil.typeToString(clazz), id)));
  }
  
  public ConfigPackTemplate getTemplate() {
    return template;
  }
  
  @Override
  @SuppressWarnings("unchecked")
  public <T> CheckedRegistry<T> getRegistry(Type type) {
    return (CheckedRegistry<T>) registryMap.get(type);
  }
  
  @SuppressWarnings("unchecked")
  @Override
  public <T> CheckedRegistry<T> getCheckedRegistry(Type type) throws IllegalStateException {
    return (CheckedRegistry<T>) registryMap.get(type);
  }
  
  @Override
  public RegistryKey getRegistryKey() {
    return key;
  }
  
  @Override
  public Context getContext() {
    return context;
  }
}
