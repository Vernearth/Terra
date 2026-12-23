package com.dfsek.terra.bukkit.nms;

import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.LevelReader;
import net.minecraft.core.BlockPos;
import java.util.function.Predicate;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutionException;
import com.mojang.datafixers.util.Pair;
import com.dfsek.terra.bukkit.locate.BiomeLocator;
import net.minecraft.world.level.biome.BiomeResolver;
import com.dfsek.terra.api.world.biome.generation.BiomeProvider;
import com.dfsek.terra.bukkit.world.BukkitPlatformBiome;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.biome.Climate.Sampler;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

import java.util.stream.Stream;


public class NMSBiomeProvider extends BiomeSource {
  private volatile BiomeProvider delegate;
  private final long seed;
  private final Registry<Biome> biomeRegistry = RegistryFetcher.biomeRegistry();
  
  public NMSBiomeProvider(BiomeProvider delegate, long seed) {
    super();
    this.delegate = delegate;
    this.seed = seed;
  }
  
  @Override
  protected @NonNull Stream<Holder<Biome>> collectPossibleBiomes() {
    return delegate.stream()
      .map(biome -> RegistryFetcher.biomeRegistry()
        .getOrThrow(((BukkitPlatformBiome) biome.getPlatformBiome()).getContext()
          .get(NMSBiomeInfo.class)
          .biomeKey()));
  }
  
  @Override
  protected @NotNull MapCodec<? extends BiomeSource> codec() {
    return MapCodec.assumeMapUnsafe(BiomeSource.CODEC);
    //        return MapCodec.unit(null);
    //        BuiltInRegistries.BIOME_SOURCE.byNameCodec().dispatchMap(this::codec, Function.identity());
    //        BuiltInRegistries.BIOME_SOURCE.byNameCodec().dispatchStable(BiomeSource::codec, Function.identity());
    //        return BiomeSource.CODEC;
  }
  
  /** The climate sampler is the vanilla one: Terra picks its biomes on its own. */
  @Override
  public @NotNull BiomeResolver createResolver(@NotNull Sampler sampler) {
    return resolver(delegate);
  }
  
  /** One provider for the whole chunk: a reload in the middle must not mix two packs in it. */
  BiomeResolver resolver(BiomeProvider provider) {
    return (x, y, z) -> holder(biomeRegistry, provider.getBiome(x << 2, y << 2, z << 2, seed));
  }
  
  BiomeProvider delegate() {
    return delegate;
  }
  
  /** After a reload. Without this the game would keep the biomes of the old pack on the terrain of the new one. */
  void setDelegate(BiomeProvider delegate) {
    this.delegate = delegate;
  }
  
  /** A biome added by a reload only exists in the game after a restart. Until then it is the vanilla one it is based on. */
  static Holder<Biome> holder(Registry<Biome> registry, com.dfsek.terra.api.world.biome.Biome biome) {
    var platform = (BukkitPlatformBiome) biome.getPlatformBiome();
    if (platform.getContext().has(NMSBiomeInfo.class)) return registry.getOrThrow(platform.getContext().get(NMSBiomeInfo.class).biomeKey());
    return org.bukkit.craftbukkit.block.CraftBiome.bukkitToMinecraftHolder(platform.getHandle());
  }

  private volatile BiomeLocator locator;

  /**
   * /locate biome and every plugin that asks the game. The search of the game walks the whole radius on the thread that asks, which stopped
   * the server for seconds. This one takes milliseconds, and gives up after one second.
   */
  @Override
  public @Nullable Pair<BlockPos, Holder<Biome>> findClosestBiome3d(@NotNull BlockPos origin, int searchRadius, int horizontal, int vertical,
                                                                    @NotNull Predicate<Holder<Biome>> allowed, @NotNull RandomState randomState,
                                                                    @NotNull LevelReader level) {
    BiomeProvider provider = delegate;
    BiomeLocator search = locator;
    if (search == null || search.provider() != provider) {
      locator = search = new BiomeLocator(provider, seed, level.getMinY(), level.getMaxY() + 1);
    }
    try {
      var places = search.locate(origin.getX(), origin.getZ(), searchRadius, 1, 900, biome -> allowed.test(holder(biomeRegistry, biome)))
        .get(1, TimeUnit.SECONDS).places();
      if (places.isEmpty()) return null;
      var found = places.getFirst();
      return Pair.of(new BlockPos(found.x(), found.y(), found.z()), holder(biomeRegistry, found.biome()));
    } catch (InterruptedException | ExecutionException | TimeoutException e) {
      return null;
    }
  }
}
