package com.dfsek.terra.bukkit.structure

import com.dfsek.terra.api.block.state.BlockState
import com.dfsek.terra.api.world.WritableWorld
import com.dfsek.terra.api.world.biome.Biome
import com.dfsek.terra.api.world.landscape.Landscape
import com.dfsek.terra.bukkit.memory.Box
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import it.unimi.dsi.fastutil.ints.*
import it.unimi.dsi.fastutil.longs.*
import net.minecraft.tags.BlockTags
import net.minecraft.world.level.block.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.*

/**
 * One structure in one place. Everything about it comes from [seed] and the position, never from what else is going on: a
 * structure that crosses chunks is placed once for each part, at different moments, and the parts have to match.
 *
 * @property chunkX when it is not null, only this chunk is written: the part that did not exist at the time of the others
 */
class Placement(
  val structure: BetterStructure, val world: WritableWorld, val model: StructureModel,
  val x: Int, val y: Int, val z: Int, val seed: Long, private val chunkX: Int?, private val chunkZ: Int,
  /** The ground the first placement read: the parts placed later use it, so they agree with it. Shared by them all. */
  val grounds: MutableMap<Long, Int> = java.util.concurrent.ConcurrentHashMap(),
  /** When it is a piece of something larger: nothing of its place is left to chance. */
  private val fit: BetterStructure.Fit? = null
) {
  /** Chunks that could not be reached and still need their part. */
  val later = LongLinkedOpenHashSet()

  private val offsetX = if (fit == null && structure.options.isCentralize) model.width / 2 else 0
  private val offsetZ = if (fit == null && structure.options.isCentralize) model.length / 2 else 0
  private val options = structure.options
  private val replace = options.replace
  private val ignoredPlaces = options.ignoredPlaces

  /** Layers that are repeated, so that trees are not all as tall as each other. */
  private val grown = if (fit != null) 0 else options.variation.grow?.at(noise(seed, 0, 0, 0, 11)) ?: 0
  private val tilt = if (fit != null) 0.0 else options.variation.tilt
  private val tiltX = (noise(seed, 0, 0, 0, 12) - 0.5) * 2 * tilt
  private val tiltZ = (noise(seed, 0, 0, 0, 13) - 0.5) * 2 * tilt

  /** How many blocks of it are below the place. */
  /** Now and then a structure comes as a ruin of itself (ruin: chance). */
  private val tuning = Tuning.NOW.get()
  private val state = fit?.state ?: if (tuning == null) options.history?.at(seed) else null
  private val ruin = tuning?.ruin ?: state?.ruin ?: options.ruin?.takeIf { noise(seed, 0, 0, 0, 15) < it.chance }
  private val season = options.season?.now()
  private val foundation: StructureFoundation = tuning?.foundation ?: if (ruin != null && options.foundation.type != StructureFoundation.Type.NONE) StructureFoundation.RUINED else options.foundation
  private val aging = tuning?.aging ?: state?.aging ?: ruin?.aging ?: options.aging

  val sunk = if (fit != null) 0 else (tuning?.sink ?: options.sink.at(noise(seed, 0, 0, 0, 14))) + foundation.buried(model) + model.below

  fun worldX(i: Int) = x + model.x(i) - offsetX + (tiltX * model.y(i)).roundToInt()
  fun worldZ(i: Int) = z + model.z(i) - offsetZ + (tiltZ * model.y(i)).roundToInt()
  fun worldY(i: Int) = y + model.y(i) - sunk + if (model.y(i) >= options.variation.growFrom) grown else 0 +
    if (fit?.lay == true) (relief(worldX(i), worldZ(i))?.let { it + 1 - fit.floor - y } ?: 0) else 0

  /** The layer of the file that is the ground: the lowest one, or in a piece of something larger the one below its doors. */
  private val layer = if (fit == null || fit.lay) model.bottom else (fit.floor - 1).coerceAtLeast(model.bottom)

  /** The first height of the structure: what is under it is the foundation. */
  val floor = y + layer - sunk

  /** The first height of the file with blocks, which can be below the [floor]: a cellar, a well. */
  val lowest = y + model.bottom - sunk

  /** How high the land goes at its walls. */
  val level = if (fit == null || fit.lay) floor - 1 else y + fit.floor - 1

  /** The columns with something of the file below the [floor], and the lowest height of it. */
  val deep: Map<Long, Int> by lazy {
    val deep = Long2IntOpenHashMap()
    if (layer != model.bottom) for (i in 0 until model.size) if (model.y(i) < layer) deep.merge(column(worldX(i), worldZ(i)), worldY(i), ::min)
    deep
  }

  /** Where the structure stands: each column, with its lowest block. */
  val base: Long2ObjectLinkedOpenHashMap<BlockState> by lazy {
    val base = Long2ObjectLinkedOpenHashMap<BlockState>()
    if (layer != model.bottom) {
      for (i in 0 until model.size) if (model.y(i) == layer && !model.state(i).isAir) base.put(column(worldX(i), worldZ(i)), model.state(i))
    } else for (entry in model.base.int2IntEntrySet()) base.put(column(worldX(entry.intValue), worldZ(entry.intValue)), model.state(entry.intValue))
    base
  }

  val middleX by lazy { base.keys.map { columnX(it) }.average() }
  val middleZ by lazy { base.keys.map { columnZ(it) }.average() }

  /** Every block of it, and the air inside. */
  fun box(): Box {
    var minX = Int.MAX_VALUE; var minY = Int.MAX_VALUE; var minZ = Int.MAX_VALUE
    var maxX = Int.MIN_VALUE; var maxY = Int.MIN_VALUE; var maxZ = Int.MIN_VALUE
    for (i in 0 until model.size) {
      val px = worldX(i); val py = worldY(i); val pz = worldZ(i)
      minX = min(minX, px); minY = min(minY, py); minZ = min(minZ, pz)
      maxX = max(maxX, px); maxY = max(maxY, py); maxZ = max(maxZ, pz)
    }
    return Box(minX, minY, minZ, maxX, maxY, maxZ)
  }

  /** Where a block of the file is in the world. */
  fun block(fileX: Int, fileY: Int, fileZ: Int, seed: Long): IntArray {
    val file = structure.file(seed)
    val (tx, tz) = file.turned(fileX, fileZ, structure.turn(seed), structure.mirrored(seed))
    val scale = model.height.toDouble() / file.height // it can be another size than its file
    return intArrayOf(x + (tx * scale).toInt() - offsetX, y + (fileY * scale).toInt() - sunk, z + (tz * scale).toInt() - offsetZ)
  }

  /** How far the middle of the wood at the height of the place is from the place: many trees lean, or their crown is on one side. */
  fun trunk(): Pair<Int, Int> {
    val near = (0 until model.size).filter { StructureModel.isWood(model.state(it)) }.groupBy { worldY(it) }.entries.minByOrNull { abs(it.key - y) }?.value ?: return 0 to 0
    val middleX = near.map { worldX(it) }.average()
    val middleZ = near.map { worldZ(it) }.average()
    val best = near.minBy { (worldX(it) - middleX).pow(2) + (worldZ(it) - middleZ).pow(2) }
    return worldX(best) - x to worldZ(best) - z
  }

  // ------------------------------------------------------------------ the world

  /** Whether a block can be written now. When it can't, its chunk gets its part later. */
  fun reaches(x: Int, z: Int): Boolean {
    if (chunkX != null) return x shr 4 == chunkX && z shr 4 == chunkZ
    if (world.isAccessible(x, y, z)) return true
    if (options.isAllowPostgen) later.add(column(x shr 4, z shr 4))
    return false
  }

  fun get(x: Int, y: Int, z: Int): BlockState? = if (y < world.minHeight || y >= world.maxHeight || !readable(x, z)) null else world.getBlock(x, y, z)

  /**
   * A part placed later reads only its own chunk: the chunks around may or may not have their part yet, depending on
   * the order they come, and reading them would make the result depend on it (a seam). The ground of other chunks
   * comes from what the first placement read ([grounds]).
   */
  private fun readable(x: Int, z: Int) = if (chunkX != null) x shr 4 == chunkX && z shr 4 == chunkZ else world.isAccessible(x, this.y, z)

  fun set(x: Int, y: Int, z: Int, state: BlockState) {
    if (y >= world.minHeight && y < world.maxHeight && reaches(x, z)) write(x, y, z, state, false)
  }

  /** In a world that already exists nothing joins fences and walls later, so what is written there is remembered until the end. */
  private val live = (world.handle as? org.bukkit.craftbukkit.CraftWorld)?.handle
  private val written = LongOpenHashSet()

  private fun write(x: Int, y: Int, z: Int, state: BlockState, physics: Boolean) {
    world.setBlock(x, y, z, state, physics)
    if (live != null) written.add(net.minecraft.core.BlockPos.asLong(x, y, z))
  }

  fun isSoft(x: Int, y: Int, z: Int): Boolean = get(x, y, z)?.let(::soft) ?: false

  /** The highest ground of a column near a height, without plants, trees and water. Null when there is none or it can't be read. */
  /** The columns already looked at: foundations ask the same ones again and again. */

  fun ground(x: Int, z: Int, near: Int, up: Int = 24, down: Int = 48): Int? {
    val key = column(x, z) * 31 + (near.toLong() shl 20) + (up shl 10) + down
    val known = grounds[key]
    if (known != null) return known.takeIf { it != Int.MIN_VALUE }
    if (!readable(x, z)) return if (chunkX == null) null else relief(x, z)?.takeIf { it <= near + up && it >= near - down }
    // Only the first placement writes what it reads: the parts later read their own chunk, which no other part changes.
    return look(x, z, near, up, down).also { if (chunkX == null) grounds[key] = it ?: Int.MIN_VALUE }
  }

  /** The land as it was before anything stood on it: for the columns of other chunks, which can't be read. */
  private fun relief(x: Int, z: Int): Int? {
    val relief = shape ?: return null
    val chunk = surfaces.getOrPut(column(x shr 4, z shr 4)) { relief.surfaces(world.seed, x shr 4, z shr 4) }
    return chunk[(x and 15) shl 4 or (z and 15)]
  }

  private val shape by lazy { world.pack.context.let { if (it.has(Landscape::class.java)) it.get(Landscape::class.java).relief() else null } }
  private val surfaces = Long2ObjectOpenHashMap<IntArray>()

  private fun look(x: Int, z: Int, near: Int, up: Int, down: Int): Int? {
    for (y in min(near + up, world.maxHeight - 2) downTo max(near - down, world.minHeight)) {
      val state = world.getBlock(x, y, z)
      if (!soft(state) && !StructureModel.isWood(state) && !StructureModel.isLeaf(state)) return y
    }
    return null
  }

  fun biome(x: Int, z: Int): Biome = world.biomeProvider.getBiome(x, y, z, world.seed)

  /** The biome that gives the materials: for something larger the one where it starts, so that a village is of one kind. */
  fun styled(): Biome = if (fit?.style != null) biome(fit.x, fit.z) else biome(x, z)

  /** What the biome has on its ground: 0 is the surface, 1 what is right below. */
  fun soil(x: Int, y: Int, z: Int, depth: Int): BlockState =
    world.getPalette(x, y, z).get(depth, x.toDouble(), y.toDouble(), z.toDouble(), world.seed)

  // ------------------------------------------------------------------ placing

  fun place() {
    foundation.clear(this)
    if (options.digsInside(foundation) && fit?.lay != true) dig()
    blocks()
    structure.extras.fill(this)
    foundation.build(this)
    options.ground?.lay(this)
    aging?.grow(this)
    if (state == History.State.OVERGROWN) History.overgrow(this, tops())
    if (options.style.snow || season == Season.WINTER) snow()
    season?.decorate(this)
    structure.extras.run(this)
    if (live != null) com.dfsek.terra.bukkit.util.Joints.settle(live, written)
  }

  private fun dig() {
    for (place in model.inside) {
      val px = x + (place and 1023) - offsetX
      val pz = z + (place shr 10 and 1023) - offsetZ
      val py = y + (place shr 20) - sunk
      val state = get(px, py, pz) ?: continue
      if (foundation.wet) {
        if (!state.isLiquid) set(px, py, pz, WATER)
      } else if (model.isUnder(place) && (wet(state) || wet(get(px, py + 1, pz)))) continue // between the piles of a house over the water, and its bed
      else if (!state.isAir) set(px, py, pz, air(world))
    }
  }

  private fun wet(state: BlockState?): Boolean = state != null && !state.game().fluidState.isEmpty

  private fun blocks() {
    val replacements = structure.replacements
    val random = java.util.Random(seed)
    val rules = replacements?.getOneTryRules(random)?.takeIf { it.isNotEmpty() }
    val perBlock = java.util.Random()
    val harder = replace == Replace.ALL || replace == Replace.DEFAULT && foundation().digs
    val dress = (fit?.style ?: options.style).dresser(this)
    for (i in 0 until model.size) {
      val px = worldX(i)
      val pz = worldZ(i)
      val layer = model.y(i)
      var state = model.state(i)
      var update = false
      if (dress != null) state = dress(state)
      if (rules != null) {
        // One chance for each block and place, so the two sides of a chunk border agree.
        perBlock.setSeed(seed xor StructureModel.pack(model.x(i), layer, model.z(i)) * 0x5DEECE66DL)
        val replaced = replacements.getReplacement(rules, state, px, worldY(i), pz, model.x(i), layer, model.z(i), perBlock)
        state = replaced.left
        update = replaced.right
      }
      if (ruin != null && ruin.drops(this, i)) continue
      // A root that would lie in a brook ends at its bank: wood in there lets the water out
      if (options.tree != null && get(px, worldY(i), pz)?.isLiquid == true) continue
      if (season == Season.AUTUMN && StructureModel.isLeaf(state) && noise(seed, model.x(i), layer, model.z(i), 19) < 0.3) continue
      if (aging != null) state = aging.age(this, i, state) ?: continue
      if (structure.extras.takes(this, i, state)) continue
      if (!reaches(px, pz)) continue
      val copies = if (layer == options.variation.growFrom && grown > 0) grown else 0
      val top = worldY(i)
      for (py in top - copies..top) {
        if (py < world.minHeight || py >= world.maxHeight) continue
        val there = world.getBlock(px, py, pz)
        if (!allowed(there, harder)) continue
        if (state.isAir && !there.game().fluidState.isEmpty && model.isOpenBelow(i)) continue
        write(px, py, pz, state, update)
      }
    }
  }

  fun foundation() = foundation

  private fun allowed(there: BlockState, harder: Boolean): Boolean {
    ignoredPlaces?.let { return !it.contains(there.blockType) }
    return when (replace) {
      Replace.AIR -> there.isAir
      Replace.SOFT -> soft(there)
      else -> harder && !there.game().`is`(Blocks.BEDROCK) || soft(there) || StructureModel.isLeaf(there)
    }
  }

  /** The highest block of each column of it. */
  private fun tops(): List<IntArray> {
    val tops = Long2IntLinkedOpenHashMap()
    for (i in 0 until model.size) if (ruin?.drops(this, i) != true) tops.merge(column(worldX(i), worldZ(i)), worldY(i)) { a, b -> max(a, b) }
    return tops.long2IntEntrySet().map { intArrayOf(columnX(it.longKey), it.intValue, columnZ(it.longKey)) }
  }

  /** Where the biome has snow, it is also on the roof and the branches. */
  private fun snow() {
    val tops = Long2IntLinkedOpenHashMap()
    for (i in 0 until model.size) tops.merge(column(worldX(i), worldZ(i)), worldY(i)) { a, b -> max(a, b) }
    for (entry in tops.long2IntEntrySet()) {
      val px = columnX(entry.longKey)
      val pz = columnZ(entry.longKey)
      val py = entry.intValue
      if (season != Season.WINTER && !Traits.of(biome(px, pz)).snows) continue
      val below = get(px, py, pz)?.game() ?: continue
      if (get(px, py + 1, pz)?.isAir != true) continue
      val whole = below.isFaceSturdy(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO, net.minecraft.core.Direction.UP) || below.`is`(BlockTags.LEAVES)
      if (!whole || below.lightEmission > 10) continue
      set(px, py + 1, pz, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 1 + (noise(seed, px, 0, pz, 21) * 2).toInt()).terra())
    }
  }

  companion object {
    fun column(x: Int, z: Int): Long = x.toLong() and 0xFFFFFFFFL or (z.toLong() shl 32)
    fun columnX(column: Long) = column.toInt()
    fun columnZ(column: Long) = (column shr 32).toInt()

    /** For each state of the game, by its number: 0 not known yet, 1 soft, 2 not. Asked for every block placed. */
    private val soft = ByteArray(Block.BLOCK_STATE_REGISTRY.size())

    /** What nature puts on the ground and a structure can take the place of: air, water, grass, flowers, snow. */
    fun soft(state: BlockState): Boolean {
      val game = state.game()
      val id = Block.BLOCK_STATE_REGISTRY.getId(game)
      if (id < 0 || id >= soft.size) return softly(game)
      val known = soft[id]
      if (known != 0.toByte()) return known == 1.toByte()
      return softly(game).also { soft[id] = if (it) 1 else 2 }
    }

    /** Plants that something can stand on in the game, but no trunk should. */
    private val PLANTS = setOf(Blocks.MOSS_CARPET, Blocks.PALE_MOSS_CARPET, Blocks.AZALEA, Blocks.FLOWERING_AZALEA)

    private fun softly(game: net.minecraft.world.level.block.state.BlockState): Boolean {
      @Suppress("DEPRECATION")
      return game.isAir || game.canBeReplaced() || game.block in PLANTS || game.`is`(Blocks.SNOW) || game.`is`(Blocks.POWDER_SNOW) ||
        game.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO).isEmpty && game.block !is BaseRailBlock
    }

    private val natural = ConcurrentHashMap<net.minecraft.world.level.block.Block, Boolean>()

    /** Ground and rock, as opposed to what something built. */
    fun natural(state: BlockState): Boolean = natural.getOrPut(state.game().block) {
      val game = state.game()
      game.`is`(BlockTags.DIRT) || game.`is`(BlockTags.SAND) || game.`is`(BlockTags.BASE_STONE_OVERWORLD) || game.`is`(BlockTags.BASE_STONE_NETHER) || game.`is`(BlockTags.TERRACOTTA) ||
        game.`is`(BlockTags.ICE) || game.`is`(BlockTags.SNOW) || listOf(Blocks.GRASS_BLOCK, Blocks.PODZOL, Blocks.MYCELIUM, Blocks.GRAVEL, Blocks.CLAY, Blocks.END_STONE, Blocks.SOUL_SAND, Blocks.SOUL_SOIL,
        Blocks.MOSS_BLOCK, Blocks.PALE_MOSS_BLOCK, Blocks.MUD, Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.CALCITE, Blocks.DRIPSTONE_BLOCK, Blocks.MAGMA_BLOCK, Blocks.BEDROCK, Blocks.ROOTED_DIRT, Blocks.COARSE_DIRT).any { game.`is`(it) }
    }

    private val AIR by lazy { Blocks.AIR.defaultBlockState().terra() }
    private val WATER by lazy { Blocks.WATER.defaultBlockState().terra() }

    fun air(world: WritableWorld): BlockState = AIR
  }
}

/** What a structure can take the place of. DEFAULT is SOFT, and also the ground for the foundations that dig. */
enum class Replace { DEFAULT, AIR, SOFT, ALL }
