package com.dfsek.terra.bukkit.structure

import com.dfsek.terra.api.block.state.BlockState
import com.dfsek.terra.api.config.ConfigPack
import com.dfsek.terra.api.postgen.PostgenCallback
import com.dfsek.terra.api.util.Rotation
import com.dfsek.terra.api.world.WritableWorld
import com.dfsek.terra.api.world.chunk.Chunk
import com.dfsek.terra.bukkit.world.BukkitProtoWorld
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.level.block.entity.BlockEntity
import org.bukkit.craftbukkit.generator.CraftLimitedRegion
import kotlin.math.*

/**
 * A block of the structure that stands for something else: a mob, a piece of furniture, another structure.
 *
 * ```yaml
 * markers:
 *   - block: minecraft:lime_wool
 *     structure: FURNITURE:lantern     # any structure: BLOCK:, NEXO:, FURNITURE:, a TerraScript, another BETTER_STRUCTURE
 *   - block: minecraft:red_wool
 *     mob: mythic:SkeletalKnight       # or a mob of the game: minecraft:zombie
 *     chance: 0.5
 * ```
 */
class Marker(val block: String, val structures: List<StructureLink>, val mob: String?, val chance: Double, val keep: Boolean)

/**
 * Other structures placed with this one: a well and a fence next to a house, a camp around a tower.
 *
 * ```yaml
 * pieces:
 *   - structure: WELL_1          # or a list to pick from
 *     distance: 6..12            # from the middle, in a direction of its own
 *     count: 1..2
 *     chance: 0.7
 * ```
 */
class Piece(val structures: List<StructureLink>, val distance: IntRange, val count: IntRange, val chance: Double, val at: IntArray?)

class Extras(
  private val loot: Map<String, String>, private val markers: Map<String, Marker>, private val pieces: List<Piece>, private val pack: ConfigPack
) {
  private val byBlock = markers

  fun takes(at: Placement, i: Int, state: BlockState): Boolean {
    if (byBlock.isEmpty()) return false
    val marker = byBlock[BuiltInRegistries.BLOCK.getKey(state.game().block).toString()] ?: return false
    if (marker.keep) return false
    val x = at.worldX(i)
    val y = at.worldY(i)
    val z = at.worldZ(i)
    if (!at.reaches(x, z)) return true
    if (noise(at.seed, x, y, z, 111) >= marker.chance) return true
    marker.structures.takeIf { it.isNotEmpty() }?.at(noise(at.seed, x, y, z, 112))?.find(pack)?.generate(x, y, z, at.world, java.util.Random(at.seed xor (x * 31L + z)), Rotation.NONE, x shr 4, z shr 4)
    marker.mob?.let { spawn(at, it, x, y, z) }
    return true
  }

  /** Signs, heads, banners, spawners, and the loot of containers: where the block of the structure was placed. */
  fun fill(at: Placement) {
    val model = at.model
    for (i in model.tagged) {
      val state = placed(at, i) ?: continue
      data(at.world, at.worldX(i), at.worldY(i), at.worldZ(i), state, model.data.get(StructureModel.pack(model.x(i), model.y(i), model.z(i))) ?: continue)
    }
    if (loot.isEmpty()) return
    for (i in model.containers) {
      val state = placed(at, i) ?: continue
      loot(at, i, state)
    }
  }

  private fun placed(at: Placement, i: Int): BlockState? {
    val x = at.worldX(i)
    val z = at.worldZ(i)
    if (!at.reaches(x, z)) return null
    val there = at.get(x, at.worldY(i), z) ?: return null
    return there.takeIf { it.game().block == at.model.state(i).game().block }
  }

  /** Where the containers are, with the loot table of each one. */
  fun containers(at: Placement): Map<Long, String> {
    if (loot.isEmpty()) return emptyMap()
    val found = Long2ObjectOpenHashMap<String>()
    for (i in at.model.containers) table(at, i, at.model.state(i))?.let { found[BlockPos.asLong(at.worldX(i), at.worldY(i), at.worldZ(i))] = it }
    return found
  }

  private fun loot(at: Placement, i: Int, state: BlockState) {
    at.world.lootTableVanilla(at.worldX(i), at.worldY(i), at.worldZ(i), table(at, i, state) ?: return)
  }

  private fun table(at: Placement, i: Int, state: BlockState): String? {
    val source = at.model.source(i)
    return loot["${source and 1023},${source shr 20},${source shr 10 and 1023}"]
      ?: loot[BuiltInRegistries.BLOCK.getKey(state.game().block).path] ?: loot["default"]?.takeIf { state.isChest || BuiltInRegistries.BLOCK.getKey(state.game().block).path == "barrel" }
  }

  fun run(at: Placement) {
    if (pieces.isEmpty() || depth.get() > 3) return
    depth.set(depth.get() + 1)
    try {
      for ((n, piece) in pieces.withIndex()) {
        if (noise(at.seed, n, 0, 0, 121) >= piece.chance) continue
        val count = piece.count.at(noise(at.seed, n, 1, 0, 122))
        for (k in 0 until count) {
          val angle = noise(at.seed, n, k, 0, 123) * PI * 2
          val far = piece.distance.at(noise(at.seed, n, k, 0, 124))
          val x = piece.at?.let { at.x + it[0] } ?: (at.x + cos(angle) * far).roundToInt()
          val z = piece.at?.let { at.z + it[2] } ?: (at.z + sin(angle) * far).roundToInt()
          if (!at.reaches(x, z)) continue
          val y = piece.at?.let { at.lowest + it[1] } ?: ((at.ground(x, z, at.floor, 8, 12) ?: continue) + 1)
          piece.structures.at(noise(at.seed, n, k, 0, 125)).find(pack)?.generate(x, y, z, at.world, java.util.Random(at.seed * 31 + n * 7 + k), Rotation.NONE, x shr 4, z shr 4)
        }
      }
    } finally {
      depth.set(depth.get() - 1)
    }
  }

  private fun spawn(at: Placement, mob: String, x: Int, y: Int, z: Int) {
    if (mob.startsWith("mythic:")) {
      // Mythic mobs need the server thread and a world that exists: after the chunk is there.
      at.world.addPostgenCallback(x, z, MythicCallback(mob.removePrefix("mythic:"), x, y, z))
      return
    }
    runCatching { at.world.spawnEntity(x + 0.5, y.toDouble(), z + 0.5, org.bukkit.Registry.ENTITY_TYPE.get(org.bukkit.NamespacedKey.fromString(mob)!!)!!.let { com.dfsek.terra.bukkit.world.entity.BukkitEntityType(it) }) }
  }

  class MythicCallback(private val mob: String, private val x: Int, private val y: Int, private val z: Int) : PostgenCallback {
    override fun postgen(world: WritableWorld, chunk: Chunk) {
      val bukkit = world.handle as? org.bukkit.World ?: return
      runCatching { com.dfsek.terra.bukkit.mythic.MythicBridge.spawn(mob, org.bukkit.Location(bukkit, x + 0.5, y.toDouble(), z + 0.5), 1) }
    }
  }

  companion object {
    private val depth = ThreadLocal.withInitial { 0 }

    fun data(world: WritableWorld, x: Int, y: Int, z: Int, state: BlockState, tag: CompoundTag) {
      val pos = BlockPos(x, y, z)
      val copy = tag.copy().apply { putInt("x", x); putInt("y", y); putInt("z", z) }
      runCatching {
        when (world) {
          is BukkitProtoWorld -> {
            val region = (world.handle as CraftLimitedRegion).handle
            val made = BlockEntity.loadStatic(pos, state.game(), copy, region.registryAccess()) ?: return
            region.getChunk(pos).setBlockEntity(made)
          }
          else -> {
            val level = (world.handle as? org.bukkit.craftbukkit.CraftWorld)?.handle ?: return
            BlockEntity.loadStatic(pos, state.game(), copy, level.registryAccess())?.let(level::setBlockEntity)
          }
        }
      }
    }

    fun loot(options: Options): Map<String, String> {
      val value = options.raw("loot") ?: return emptyMap()
      if (value !is Map<*, *>) return mapOf("default" to value.toString())
      return value.entries.associate { (key, table) -> key.toString().replace(" ", "") to table.toString() }
    }

    fun markers(options: Options): Map<String, Marker> = options.list("markers").associate { o ->
      val block = o.text("block", "").let { if (':' in it) it else "minecraft:$it" }
      if (block == "minecraft:") o.fail("a marker needs \"block\": the block of the structure that stands for it")
      // structure: one, or a list to pick from for each marker block: furniture that is not the same in every house.
      val marker = Marker(block, o.texts("structure").map { StructureLink.of(o, it) }, o.raw("mob")?.toString(), o.number("chance", 1.0, 0.0, 1.0), o.flag("keep", false))
      if (marker.structures.isEmpty() && marker.mob == null) o.fail("a marker places a \"structure\" or a \"mob\"")
      o.done()
      block to marker
    }

    fun pieces(options: Options): List<Piece> = options.list("pieces").map { o ->
      val names = o.texts("structure").ifEmpty { o.fail("a piece needs \"structure\"") }
      val at = o.raw("at")?.let { (it as? List<*>)?.map { n -> (n as Number).toInt() }?.toIntArray()?.takeIf { a -> a.size == 3 } ?: o.fail("\"at\" is [x, y, z] from the place of the structure") }
      Piece(names.map { StructureLink.of(o, it) }, o.range("distance", 6..12, 0, 128), o.range("count", 1..1, 0, 32), o.number("chance", 1.0, 0.0, 1.0), at).also { o.done() }
    }
  }
}

/**
 * The part of a structure that belongs to a chunk that was not there when the rest was placed. It is placed again, the same,
 * and only that chunk is written.
 */
class LaterPart(private val structure: BetterStructure, private val model: StructureModel, private val x: Int, private val y: Int, private val z: Int, private val seed: Long,
                private val chunkX: Int, private val chunkZ: Int, private val world: String?,
                private val grounds: MutableMap<Long, Int>) : PostgenCallback {
  override fun postgen(world: WritableWorld, chunk: Chunk) {
    // The waiting parts are kept by chunk only: the same chunk of another world is not this one, so wait again.
    if (this.world != null && worldName(world) != this.world) {
      world.addPostgenCallback(chunkX shl 4, chunkZ shl 4, this)
      return
    }
    Placement(structure, world, model, x, y, z, seed, chunkX, chunkZ, grounds).place()
  }

  companion object {
    fun worldName(world: WritableWorld): String? = when (val handle = world.handle) {
      is org.bukkit.World -> handle.name
      is CraftLimitedRegion -> handle.handle.level.world.name
      else -> null
    }
  }
}
