package com.dfsek.terra.bukkit.regen

import ca.spottedleaf.moonrise.patches.starlight.light.StarLightLightingProvider
import com.dfsek.terra.api.postgen.PostgenCallback
import com.dfsek.terra.bukkit.events.BiomeEventScheduler
import com.dfsek.terra.bukkit.generator.BukkitChunkGeneratorWrapper
import com.dfsek.terra.bukkit.listeners.PostgenListener
import com.dfsek.terra.bukkit.world.BukkitAdapter
import it.unimi.dsi.fastutil.longs.*
import it.unimi.dsi.fastutil.objects.*
import net.kyori.adventure.text.minimessage.MiniMessage
import net.minecraft.core.SectionPos
import net.minecraft.core.registries.Registries
import net.minecraft.resources.*
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.chunk.LevelChunk
import net.minecraft.world.level.chunk.status.ChunkStatus
import net.minecraft.world.level.dimension.LevelStem
import net.minecraft.world.level.levelgen.*
import net.minecraft.world.level.storage.*
import org.bukkit.*
import org.bukkit.command.CommandSender
import org.bukkit.craftbukkit.*
import org.bukkit.entity.*
import org.bukkit.plugin.Plugin
import org.slf4j.LoggerFactory
import java.io.File
import java.nio.file.*
import kotlin.math.*

/**
 * Makes chunks again with the pack as it is now. They are generated in a hidden world, with the same seed and dimension,
 * and what comes out goes into the real one. So nothing waits for the generation, and each chunk changes at once.
 *
 * Everything built in those chunks is lost: this is for editing packs.
 */
object ChunkRegen {
  private const val PREFIX = "terra_regen_"
  private const val AT_ONCE = 48
  private const val BATCH = 48
  private const val NANOS_PER_TICK = 20_000_000L
  const val MAX_CHUNKS = 4225 // radius 32

  private val logger = LoggerFactory.getLogger(ChunkRegen::class.java)
  private val jobs = java.util.concurrent.ConcurrentHashMap<String, Job>()
  private var count = 0

  /** Squares of chunks around some centers, the closest to a center first. */
  fun around(centers: List<Chunk>, radius: Int): LongArrayList {
    val distance = Long2IntOpenHashMap()
    for (center in centers) for (x in -radius..radius) for (z in -radius..radius) {
      distance.mergeInt(ChunkPos.pack(center.x + x, center.z + z), x * x + z * z) { a, b -> min(a, b) }
    }
    return sorted(distance)
  }

  /** Of these chunks, the ones where the pack has [biome] at one of five points (the middle and near the corners). */
  fun withBiome(world: World, chunks: LongArrayList, biome: String): LongArrayList {
    val terra = com.dfsek.terra.bukkit.world.BukkitAdapter.adapt(world)
    val provider = terra.biomeProvider
    val seed = world.seed
    val y = world.seaLevel
    val out = LongArrayList()
    for (i in 0 until chunks.size) {
      val key = chunks.getLong(i)
      val bx = ChunkPos.getX(key) shl 4
      val bz = ChunkPos.getZ(key) shl 4
      if (listOf(8 to 8, 2 to 2, 13 to 2, 2 to 13, 13 to 13).any { (dx, dz) -> provider.getBiome(bx + dx, y, bz + dz, seed).id.equals(biome, true) }) out.add(key)
    }
    return out
  }

  /** The chunks that are loaded now, the closest to [center] first. */
  fun loaded(world: World, center: Chunk): LongArrayList {
    val distance = Long2IntOpenHashMap()
    for (chunk in world.loadedChunks) {
      val x = chunk.x - center.x
      val z = chunk.z - center.z
      distance.put(ChunkPos.pack(chunk.x, chunk.z), x * x + z * z)
    }
    return sorted(distance)
  }

  private fun sorted(distance: Long2IntOpenHashMap): LongArrayList {
    val chunks = LongArrayList(distance.keys)
    chunks.sort { a, b -> distance.get(a).compareTo(distance.get(b)) }
    return chunks
  }

  fun isTerra(world: World) = world.generator is BukkitChunkGeneratorWrapper && !isHidden(world)

  @JvmStatic
  fun isHidden(world: World) = world.name.startsWith(PREFIX)

  /** The world that a hidden one is made for. Null when it is over. */
  fun real(hidden: World): World? = jobs.values.firstOrNull { it.hidden?.name == hidden.name }?.world

  /** Replaces a regeneration of the same world that is still going. */
  fun start(plugin: Plugin, world: World, chunks: LongArrayList, sender: CommandSender) {
    jobs.remove(world.name)?.stop()
    jobs[world.name] = Job(plugin, world, chunks, sender).also { it.start() }
  }

  /** The blocks and furniture that Terra places after a chunk is there belong in the real world. */
  internal fun keepPostgen(world: World, chunk: Long, callbacks: ObjectArrayList<PostgenCallback>) {
    jobs.values.firstOrNull { it.hidden?.name == world.name }?.postgen?.put(chunk, callbacks)
  }

  /** Folders of a server that stopped in the middle of one. */
  @JvmStatic
  fun cleanUp() {
    val folder = MinecraftServer.getServer().storageSource.getDimensionPath(key("x")).parent.toFile()
    folder.listFiles { file -> file.isDirectory && file.name.startsWith(PREFIX) }?.forEach(File::deleteRecursively)
  }

  private fun key(name: String): ResourceKey<net.minecraft.world.level.Level> =
    ResourceKey.create(Registries.DIMENSION, Identifier.withDefaultNamespace(name))

  private class Job(val plugin: Plugin, val world: World, val chunks: LongArrayList, val sender: CommandSender) {
    @Volatile
    var hidden: World? = null
    val postgen = Long2ObjectOpenHashMap<ObjectArrayList<PostgenCallback>>()

    private val level: ServerLevel = (world as CraftWorld).handle
    private val ready = ArrayDeque<Pair<Chunk, Chunk>>()
    private val unlit = ObjectArrayList<ChunkPos>()
    private val began = System.nanoTime()
    private val beganAt = System.currentTimeMillis()
    private var next = 0
    private var generating = 0
    private var done = 0
    private var skipped = 0
    private var stopped = false

    fun start() {
      val name = PREFIX + count++
      writeSettings(key(name))
      val pack = (world.generator as BukkitChunkGeneratorWrapper).pack
      val air = (plugin as com.dfsek.terra.bukkit.TerraBukkitPlugin).platform.worldHandle.air()
      val created = WorldCreator(name).environment(if (world.environment == World.Environment.CUSTOM) World.Environment.NORMAL else world.environment).seed(world.seed)
        .generator(HiddenGenerator(pack, air))
        .createWorld() ?: error("the hidden world was not created")
      created.isAutoSave = false
      hidden = created
      Bukkit.getScheduler().runTaskTimer(plugin, { task ->
        if (stopped) return@runTaskTimer
        try {
          tick()
        } catch (e: Throwable) {
          logger.error("Could not regenerate the chunks of {}", world.name, e)
          sender.sendMessage(text(" <#FF3B5C><bold>Regeneration stopped</bold> <#C8C8C8>${e.message}"))
          stop()
        }
        if (stopped) task.cancel()
      }, 1L, 1L)
    }

    /** With the saved settings in place, the server makes the hidden world with the same dimension, height included. */
    private fun writeSettings(key: ResourceKey<net.minecraft.world.level.Level>) {
      val server = level.server
      val access = server.registryAccess()
      val stems = access.lookupOrThrow(Registries.LEVEL_STEM)
      val type = level.dimensionTypeRegistration()
      val dimensions = listOf(LevelStem.OVERWORLD, LevelStem.NETHER, LevelStem.END).associateWith { LevelStem(type, stems.getValueOrThrow(it).generator()) }
      val settings = WorldGenSettings(WorldOptions(world.seed, world.canGenerateStructures(), false), WorldDimensions(dimensions))
      val data = server.storageSource.getDimensionPath(key).resolve(LevelResource.DATA.id())
      Files.createDirectories(data)
      SavedDataStorage(data, server.fixerUpper, access).use {
        it.set(WorldGenSettings.TYPE, settings)
        it.saveAndJoin()
      }
    }

    private fun tick() {
      val from = hidden ?: return
      while (generating < AT_ONCE && next < chunks.size) {
        val pos = chunks.getLong(next++)
        val x = ChunkPos.getX(pos)
        val z = ChunkPos.getZ(pos)
        generating++
        world.getChunkAtAsync(x, z, false).whenComplete { old, error ->
          // What was never generated comes out with the new pack on its own.
          if (stopped || old == null) {
            generating--
            skipped++
            if (error != null) logger.error("Could not load the chunk {}, {} of {}", x, z, world.name, error)
            return@whenComplete
          }
          from.getChunkAtAsync(x, z, true).whenComplete { new, failure ->
            generating--
            if (stopped) return@whenComplete
            if (failure != null || new == null) {
              skipped++
              logger.error("Could not regenerate the chunk {}, {} of {}", x, z, world.name, failure)
            } else ready.addLast(old to new)
          }
        }
      }

      val until = System.nanoTime() + NANOS_PER_TICK
      while (ready.isNotEmpty() && System.nanoTime() < until) {
        val (old, new) = ready.removeFirst()
        replace((old as CraftChunk).getHandle(ChunkStatus.FULL) as LevelChunk, (new as CraftChunk).getHandle(ChunkStatus.FULL) as LevelChunk)
        unlit.add(ChunkPos(old.x, old.z))
        done++
      }

      val finished = next >= chunks.size && generating == 0 && ready.isEmpty()
      if (unlit.size >= BATCH || finished && unlit.isNotEmpty()) light()
      if (sender is Player) sender.sendActionBar(text("<#A8FF60>Regenerating <white>$done<#C8C8C8>/${chunks.size - skipped}"))
      if (finished) {
        val time = (System.nanoTime() - began) / 1_000_000 / 1000.0
        sender.sendMessage(text(" <#A8FF60><bold>$done chunks regenerated</bold> <#6E6E6E>in ${"%.1f".format(java.util.Locale.ROOT, time)}s"))
        logger.info("Regenerated {} chunks of {} in {}s", done, world.name, time)
        stop()
      }
    }

    private fun replace(old: LevelChunk, new: LevelChunk) {
      check(old.sections.size == new.sections.size) { "the hidden world has another height" }
      val bukkit = world.getChunkAt(old.pos.x(), old.pos.z())
      for (entity in bukkit.entities) if (isReplaced(entity)) entity.remove()
      // The structures that stood here are gone. The new ones were written down when the hidden world made them.
      val book = com.dfsek.terra.bukkit.memory.StructureMemory.book(world)
      for (record in book.inChunk(old.pos.x(), old.pos.z())) {
        if (record.x shr 4 == old.pos.x() && record.z shr 4 == old.pos.z() ) book.renew(record, beganAt)
      }

      old.clearAllBlockEntities()
      for (i in old.sections.indices) old.sections[i] = new.sections[i].copy()
      for ((type, map) in new.heightmaps) old.setHeightmap(type, map.rawData.clone())
      for ((pos, entity) in new.blockEntities) {
        val tag = entity.saveWithFullMetadata(level.registryAccess())
        BlockEntity.loadStatic(pos, entity.blockState, tag, level.registryAccess())?.let(old::addAndRegisterBlockEntity)
      }
      old.setAllStarts(new.allStarts)
      old.setAllReferences(new.allReferences)

      // Other plugins keep data about blocks here, and those blocks are gone. The version of the pack comes with the new chunk.
      val data = bukkit.persistentDataContainer
      for (key in data.keys.toList()) data.remove(key)
      hidden!!.getChunkAt(old.pos.x(), old.pos.z()).persistentDataContainer.copyTo(data, true)

      for (i in old.sections.indices) {
        level.poiManager.checkConsistencyWithBlocks(SectionPos.of(old.pos.x(), old.minSectionY + i, old.pos.z()), old.sections[i])
      }
      old.markUnsaved()

      for (entity in hidden!!.getChunkAt(old.pos.x(), old.pos.z()).entities) {
        if (entity is Player) continue
        runCatching { entity.copy(entity.location.apply { world = this@Job.world }) }
      }
      postgen.remove(PostgenListener.asLong(old.pos.x(), old.pos.z()))?.let { callbacks ->
        val terraWorld = BukkitAdapter.adapt(world)
        val terraChunk = BukkitAdapter.adapt(bukkit)
        for (callback in callbacks) runCatching { callback.postgen(terraWorld, terraChunk) }.onFailure { logger.warn("Postgen of a regenerated chunk: {}", it.toString()) }
      }
      for (entity in bukkit.entities) free(entity)
      for (player in world.players) if (player.location.blockX shr 4 == old.pos.x() && player.location.blockZ shr 4 == old.pos.z()) free(player)
    }

    /** Pets, named mobs and NPCs stay; what belongs to the terrain goes with it. */
    private fun isReplaced(entity: Entity): Boolean = when {
      entity is Player || entity.hasMetadata("NPC") || entity.passengers.any { it is Player } -> false
      entity is Tameable && entity.isTamed -> false
      entity is Mob && entity.customName() != null -> false
      else -> true
    }

    /** Out of the ground that is now where it was. */
    private fun free(entity: Entity) {
      if (entity !is LivingEntity) return
      val at = entity.location
      if (!at.block.isSolid && !at.clone().add(0.0, entity.height / 2, 0.0).block.isSolid) return
      if (entity is Player && entity.gameMode == GameMode.SPECTATOR) return
      at.y = world.getHighestBlockYAt(at.blockX, at.blockZ) + 1.0
      entity.teleport(at)
    }

    /** The chunks go to the players with the light already right. */
    private fun light() {
      val batch = ObjectArrayList(unlit)
      unlit.clear()
      (level.lightEngine as StarLightLightingProvider).`starlight$serverRelightChunks`(batch, { }) {
        level.server.execute { for (pos in batch) @Suppress("DEPRECATION") world.refreshChunk(pos.x(), pos.z()) }
      }
    }

    fun stop() {
      if (stopped) return
      stopped = true
      if (jobs[world.name] === this) jobs.remove(world.name)
      val created = hidden ?: return
      // What was left for chunks around the area would end up in the real world.
      val around = LongOpenHashSet()
      for (i in chunks.indices) for (x in -2..2) for (z in -2..2) {
        around.add(PostgenListener.asLong(ChunkPos.getX(chunks.getLong(i)) + x, ChunkPos.getZ(chunks.getLong(i)) + z))
      }
      synchronized(PostgenListener.callbacks) {
        PostgenListener.callbacks.keys.removeIf { pos -> around.contains(pos) }
      }
      BiomeEventScheduler.acceptedWorlds.remove(created)
      val folder = level.server.storageSource.getDimensionPath((created as CraftWorld).handle.dimension()).toFile()
      // In the next tick: this can run inside a step of that world.
      Bukkit.getScheduler().runTask(plugin) { ->
          if (!Bukkit.unloadWorld(created, false)) logger.warn("The hidden world {} did not unload. Its folder is deleted on the next start.", created.name)
        else Bukkit.getScheduler().runTaskAsynchronously(plugin) { -> if (folder.name.startsWith(PREFIX)) folder.deleteRecursively() }
      }
    }
  }

  /** Without a spawn of its own, the server would generate chunks to look for one, and wait for them. */
  private class HiddenGenerator(pack: com.dfsek.terra.api.config.ConfigPack, air: com.dfsek.terra.api.block.state.BlockState) :
    BukkitChunkGeneratorWrapper(pack.generatorProvider.newInstance(pack), pack, air) {
    override fun getFixedSpawnLocation(world: World, random: java.util.Random) = Location(world, 0.5, 100.0, 0.5)
  }

  private fun text(message: String) = MiniMessage.miniMessage().deserialize(message)
}
