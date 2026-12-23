package com.dfsek.terra.bukkit.nms;

import net.minecraft.core.*;
import net.minecraft.core.Holder.Reference;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import org.bukkit.Registry;
import xyz.jpenilla.reflectionremapper.ReflectionRemapper;
import xyz.jpenilla.reflectionremapper.proxy.ReflectionProxyFactory;
import xyz.jpenilla.reflectionremapper.proxy.annotation.*;

import java.util.*;

public class Reflection {
  public static final MappedRegistryProxy MAPPED_REGISTRY;
  public static final MappedRegistryTagSetProxy MAPPED_REGISTRY_TAG_SET;
  public static final StructureManagerProxy STRUCTURE_MANAGER;
  public static final ReferenceProxy REFERENCE;
  //public static final ChunkMapProxy CHUNKMAP;
  public static final HolderReferenceProxy HOLDER_REFERENCE;
  public static final HolderSetNamedProxy HOLDER_SET;
  public static final BiomeProxy BIOME;
  public static final VillagerTypeProxy VILLAGER_TYPE;
  public static final EntityTypeProxy ENTITY_TYPE;
  public static final StructureStartProxy STRUCTURE_START;
  public static final CraftServerProxy CRAFT_SERVER;
  
  
  static {
    ReflectionRemapper reflectionRemapper = ReflectionRemapper.noop();
    ReflectionProxyFactory reflectionProxyFactory = ReflectionProxyFactory.create(reflectionRemapper,
      Reflection.class.getClassLoader());
    
    MAPPED_REGISTRY = reflectionProxyFactory.reflectionProxy(MappedRegistryProxy.class);
    MAPPED_REGISTRY_TAG_SET = reflectionProxyFactory.reflectionProxy(MappedRegistryTagSetProxy.class);
    STRUCTURE_MANAGER = reflectionProxyFactory.reflectionProxy(StructureManagerProxy.class);
    REFERENCE = reflectionProxyFactory.reflectionProxy(ReferenceProxy.class);
    //CHUNKMAP = reflectionProxyFactory.reflectionProxy(ChunkMapProxy.class);
    HOLDER_REFERENCE = reflectionProxyFactory.reflectionProxy(HolderReferenceProxy.class);
    HOLDER_SET = reflectionProxyFactory.reflectionProxy(HolderSetNamedProxy.class);
    BIOME = reflectionProxyFactory.reflectionProxy(BiomeProxy.class);
    VILLAGER_TYPE = reflectionProxyFactory.reflectionProxy(VillagerTypeProxy.class);
    ENTITY_TYPE = reflectionProxyFactory.reflectionProxy(EntityTypeProxy.class);
    STRUCTURE_START = reflectionProxyFactory.reflectionProxy(StructureStartProxy.class);
    CRAFT_SERVER = reflectionProxyFactory.reflectionProxy(CraftServerProxy.class);
  }
  
  
  /**
   * StructureStart: the bounding box is computed from the pieces and cached; this lets a start use a custom one.
   */
  @Proxies(net.minecraft.world.level.levelgen.structure.StructureStart.class)
  public interface StructureStartProxy {
    @FieldSetter("cachedBoundingBox")
    void setCachedBoundingBox(net.minecraft.world.level.levelgen.structure.StructureStart instance,
                              net.minecraft.world.level.levelgen.structure.BoundingBox box);
  }
  
  @Proxies(org.bukkit.craftbukkit.CraftServer.class)
  public interface CraftServerProxy {
    /** bukkit.yml in memory, where the server looks for the generator of each world. */
    @FieldGetter("configuration")
    org.bukkit.configuration.file.YamlConfiguration getConfiguration(org.bukkit.craftbukkit.CraftServer instance);
  }
  // Entity Type
  @Proxies(EntityType.class)
  public interface EntityTypeProxy {
    // set category
    @FieldSetter("category")
    void setCategory(EntityType instance, MobCategory category);
  }
  
  /**
   * MappedRegistry
   */
  @Proxies(MappedRegistry.class)
  public interface MappedRegistryProxy {
    @FieldGetter("byKey")
    <T> Map<ResourceKey<T>, Reference<T>> getByKey(MappedRegistry<T> instance);
    
    @FieldSetter("allTags")
    <T> void setAllTags(MappedRegistry<T> instance, Object obj);
    
    @FieldSetter("frozen")
    void setFrozen(MappedRegistry<?> instance, boolean frozen);
    
    @FieldSetter("unregisteredIntrusiveHolders")
    void setUnregisteredIntrusiveHolders(MappedRegistry<?> instance, Map<?, Holder.Reference<?>> map);
    
    @FieldGetter("toId")
    <T> it.unimi.dsi.fastutil.objects.Reference2IntMap<T> getToId(MappedRegistry<T> instance);
    
    @FieldGetter("byValue")
    <T> Map<T, Reference<T>> getByValue(MappedRegistry<T> instance);
    
    @FieldGetter("registrationInfos")
    <T> Map<ResourceKey<T>, RegistrationInfo> getRegistrationInfos(MappedRegistry<T> instance);
    
    @MethodName("createTag")
    <T> HolderSet.Named<T> invokeCreateTag(MappedRegistry<T> instance, TagKey<T> tag);
  }
  
  // CraftRegistry
  @Proxies(className = "org.bukkit.Registry$SimpleRegistry")
  public interface CraftRegistryProxy {
    // cache
    @FieldGetter("map")
    Map<Object, Object> getMap(Registry.SimpleRegistry instance);
    
    // setMap
    @FieldSetter("map")
    void setMap(Registry.SimpleRegistry instance, Map<Object, Object> map);
  }
  
  /**
   * MappedRegistry$TagSet
   */
  @Proxies(className = "net.minecraft.core.MappedRegistry$TagSet")
  public interface MappedRegistryTagSetProxy {
    @MethodName("fromMap")
    @Static
    <T> Object invokeFromMap(Map<TagKey<T>, HolderSet.Named<T>> map);
  }
  
  /**
   * StructureManager
   */
  @Proxies(StructureManager.class)
  public interface StructureManagerProxy {
    @FieldGetter("level")
    LevelAccessor getLevel(StructureManager instance);
  }
  
  /**
   * Reference
   */
  @Proxies(Reference.class)
  public interface ReferenceProxy {
    @MethodName("bindValue")
    <T> void invokeBindValue(Reference<T> instance, T value);
    
    @MethodName("bindTags")
    <T> void invokeBindTags(Reference<T> instance, Collection<TagKey<T>> tags);
  }
  
  /**
   * ChunkMap
   */
//  @Proxies(ChunkMap.class)
//  public interface ChunkMapProxy {
//    @FieldSetter("worldGenContext")
//    void setWorldGenContext(ChunkMap instance, WorldGenContext worldGenContext);
//  }
  
  /**
   * HolderReference
   */
  @Proxies(Reference.class)
  public interface HolderReferenceProxy {
    @MethodName("bindTags")
    <T> void invokeBindTags(Reference<T> instance, Collection<TagKey<T>> tags);
  }
  
  /**
   * HolderSet$Named
   */
  @Proxies(HolderSet.Named.class)
  public interface HolderSetNamedProxy {
    @MethodName("bind")
    <T> void invokeBind(HolderSet.Named<T> instance, List<Holder<T>> entries);
    
    @MethodName("contents")
    <T> List<Holder<T>> invokeContents(HolderSet.Named<T> instance);
  }
  
  /**
   * Biome
   */
  @Proxies(Biome.class)
  public interface BiomeProxy {
    @MethodName("getGrassColorFromTexture")
    int invokeGrassColorFromTexture(Biome instance);
  }
  
  @Proxies(VillagerType.class)
  public interface VillagerTypeProxy {
    @Static
    @FieldGetter("BY_BIOME")
    Map<ResourceKey<Biome>, ResourceKey<VillagerType>> getByBiome();
  }
  
  @Proxies(SpawnPlacements.class)
  public interface SpawnPlacementsProxy {
    @Static
    @FieldGetter("DATA_BY_TYPE")
    Map<EntityType<?>, Object> getDataByType();
  }
}
