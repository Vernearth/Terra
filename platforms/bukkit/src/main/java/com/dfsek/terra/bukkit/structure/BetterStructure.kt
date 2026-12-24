package com.dfsek.terra.bukkit.structure

import com.dfsek.terra.api.structure.Structure
import com.dfsek.terra.api.util.Rotation
import com.dfsek.terra.api.world.WritableWorld
import com.dfsek.terra.bukkit.structure.config.BetterStructureTemplate
import com.dfsek.terra.bukkit.structure.replacement.ReplacementSystem
import com.dfsek.terra.bukkit.memory.*
import java.util.Random

/**
 * A structure saved in a file (WorldEdit or the game's structure blocks), placed with a foundation, checks and variation.
 * See docs/better-structures.md.
 */
class BetterStructure(val models: List<StructureModel>, private val weights: IntArray, val options: BetterStructureTemplate, val extras: Extras,
                      /** The doors of each file, from its jigsaw blocks. */
                      val doors: List<List<Door>> = emptyList()) : SiteStructure, Structure {
  val replacements: ReplacementSystem? = options.replacementSystem

  /** For the code from before: the blocks of the first file. */
  val lootTable: String get() = options.lootTable

  override fun generate(posX: Int, posY: Int, posZ: Int, world: WritableWorld, random: Random, rotation: Rotation, chunkX: Int, chunkZ: Int): Boolean {
    val seed = random.nextLong() xor world.seed
    val model = shape(seed, world, posX, posZ, rotation)
    if (model.size == 0) return false // a file with nothing but air

    var x = posX
    var y = posY
    var z = posZ
    options.positionProcessors?.let { processors ->
      val pos = com.dfsek.terra.api.util.vector.Vector3Int.of(x, y, z).mutable()
      for (processor in processors) processor.process(world, pos)
      x = pos.x
      y = pos.y
      z = pos.z
    }
    options.site?.let { site ->
      val found = site.find(this, world, model, x, y, z, seed, chunkX, chunkZ) ?: return false.also { StructureStats.missed(options.getID().uppercase()) }
      x = found[0]
      y = found[1]
      z = found[2]
    }
    if (options.spawns.isNotEmpty()) {
      val r = options.spawnRadius
      world.addNaturalSpawn(options.spawns, x - r, y - r, z - r, x + r, y + r, z + r)
    }

    val placement = Placement(this, world, model, x, y, z, seed, null, 0)
    placement.place()
    StructureStats.placed(options.getID().uppercase())
    // The chunks that were too far get their part when they exist. A structure that is remembered waits for them also when the server stops.
    if (memory != null) {
      val record = StructureRecord(options.name, x, y, z, seed, listOf(placement.box()))
      record.missing += placement.later
      if (record.missing.isNotEmpty()) record.ground = placement.grounds
      if (StructureMemory.remember(world, record)) return true
    }
    for (chunk in placement.later.toLongArray()) {
      val cx = Placement.columnX(chunk)
      val cz = Placement.columnZ(chunk)
      world.addPostgenCallback(cx shl 4, cz shl 4, LaterPart(this, model, x, y, z, seed, cx, cz, LaterPart.worldName(world), placement.grounds))
    }
    return true
  }

  /** One of its files, turned and as big as it is at a place. */
  private fun shape(seed: Long, world: WritableWorld, x: Int, z: Int, rotation: Rotation): StructureModel {
    options.tree?.let { tree -> return tree.grow(seed, NearLand.around(world, x, z)) }
    var model = pick(seed)
    if (model.size == 0) return model
    val turn = if (options.isAllowRotation) turnOf(seed) else rotation
    model = model.turn(turn, options.variation.mirror && noise(seed, 0, 0, 0, 2) < 0.5)
    val sizes = options.variation.sizes
    if (sizes.isNotEmpty()) {
      // Mostly by place (a stand of old trees), a little by chance.
      val age = if (memory != null) noise(seed, 0, 0, 0, 17) else noise(world.seed, x shr 5, 0, z shr 5, 16) * 0.7 + noise(seed, 0, 0, 0, 17) * 0.3
      model = model.scaled(sizes.at(age))
    }
    return model
  }

  private fun turnOf(seed: Long) = Rotation.VALUES[(noise(seed, 0, 0, 0, 1) * 4).toInt()]

  /** A seed made of this one whose structure is turned like this: the turn is never written down, it always comes from the seed. */
  fun seedFor(seed: Long, turn: Rotation): Long {
    if (!options.isAllowRotation) return seed
    return generateSequence(seed) { it * 6364136223846793005L + 1442695040888963407L }.take(256).firstOrNull { turnOf(it) == turn } ?: seed
  }

  override val memory get() = options.memory

  private fun placement(world: WritableWorld, record: StructureRecord) =
    Placement(this, world, shape(record.seed, world, record.x, record.z, Rotation.NONE), record.x, record.y, record.z, record.seed, null, 0)

  override fun containers(world: WritableWorld, record: StructureRecord): Map<Long, String> = extras.containers(placement(world, record))

  override fun bossPlace(world: WritableWorld, record: StructureRecord): IntArray {
    val there = placement(world, record)
    val at = memory?.boss?.at ?: return intArrayOf(there.middleX.toInt(), there.floor + 1, there.middleZ.toInt())
    return there.block(at[0], at[1], at[2], record.seed)
  }

  override val reach: Int get() = models.maxOf { maxOf(it.width, it.length) } * 3 / 2 + 1

  override fun plan(world: WritableWorld, x: Int, y: Int, z: Int, seed: Long): StructureRecord {
    val empty = StructureRecord(options.name, x, y, z, seed, listOf(Box(x, y, z, x, y, z)))
    if (shape(seed, world, x, z, Rotation.NONE).size == 0) return empty
    return StructureRecord(options.name, x, y, z, seed, listOf(placement(world, empty).box()))
  }

  override fun started(world: WritableWorld, record: StructureRecord) {
    StructureStats.placed(options.getID().uppercase())
    if (options.spawns.isEmpty()) return
    val r = options.spawnRadius
    world.addNaturalSpawn(options.spawns, record.x - r, record.y - r, record.z - r, record.x + r, record.y + r, record.z + r)
  }

  /** Makes all of it at once, as far as the world can be written. */
  fun whole(world: WritableWorld, record: StructureRecord) = placement(world, record).place()

  override fun complete(world: WritableWorld, record: StructureRecord, chunkX: Int, chunkZ: Int) {
    Placement(this, world, shape(record.seed, world, record.x, record.z, Rotation.NONE), record.x, record.y, record.z, record.seed, chunkX, chunkZ, record.ground ?: java.util.concurrent.ConcurrentHashMap()).place()
  }

  /** How it is turned with a seed. */
  internal fun turn(seed: Long) = if (options.isAllowRotation) Rotation.VALUES[(noise(seed, 0, 0, 0, 1) * 4).toInt()] else Rotation.NONE

  internal fun mirrored(seed: Long) = options.variation.mirror && noise(seed, 0, 0, 0, 2) < 0.5

  internal fun file(seed: Long) = pick(seed)

  /** One of its files as a piece of something larger: its lowest corner is exactly at a place. */
  fun piece(world: WritableWorld, file: Int, turn: Int, x: Int, y: Int, z: Int, seed: Long, fit: Fit, chunkX: Int?, chunkZ: Int) =
    Placement(this, world, models[file].turn(TURNS[turn], false), x, y, z, seed, chunkX, chunkZ, fit = fit)

  /** Grows it from a sapling: its trunk stands there, whatever the place is like. */
  fun grow(x: Int, y: Int, z: Int, world: WritableWorld, seed: Long) {
    val model = shape(seed, world, x, z, Rotation.NONE)
    if (model.size == 0) return
    val there = Placement(this, world, model, x, y, z, seed, null, 0)
    val (dx, dz) = there.trunk()
    Placement(this, world, model, x - dx, y, z - dz, seed, null, 0).place()
  }

  private fun pick(seed: Long): StructureModel {
    if (models.size == 1) return models[0]
    var roll = noise(seed, 0, 0, 0, 3) * weights.sum()
    for (i in models.indices) {
      roll -= weights[i]
      if (roll < 0) return models[i]
    }
    return models.last()
  }

  /**
   * How a piece of an ASSEMBLY stands.
   *
   * @property state what the years did to all of it
   * @property style what all of it takes from the biome at [x] and [z]
   * @property lay every column of it lies on the land, with the layer [floor] of the file right above the ground
   */
  class Fit(val lay: Boolean, val floor: Int, val state: History.State? = null, val style: Style? = null, val x: Int = 0, val z: Int = 0)

  companion object {
    private val TURNS = arrayOf(Rotation.NONE, Rotation.CW_90, Rotation.CW_180, Rotation.CCW_90)
  }

  /** The first model, as it is in the file. */
  val model: StructureModel get() = models[0]
}
