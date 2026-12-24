package com.dfsek.terra.bukkit.structure

import com.dfsek.tectonic.api.config.template.ConfigTemplate
import com.dfsek.tectonic.api.config.template.annotations.*
import com.dfsek.terra.api.block.state.BlockState
import com.dfsek.terra.api.config.ConfigPack
import com.dfsek.terra.api.properties.Properties
import com.dfsek.terra.api.structure.Structure
import com.dfsek.terra.api.structure.feature.Feature
import com.dfsek.terra.api.world.WritableWorld
import com.dfsek.terra.api.world.biome.Biome
import com.dfsek.terra.api.world.landscape.Landscape
import com.dfsek.terra.api.world.landscape.PlantSection
import com.dfsek.terra.api.world.landscape.Relief
import com.dfsek.terra.bukkit.nms.NMSAddon
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import it.unimi.dsi.fastutil.objects.Object2DoubleOpenHashMap
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet
import net.minecraft.core.registries.BuiltInRegistries
import org.bukkit.TreeType
import java.util.WeakHashMap

/**
 * What a sapling grows into, in the pack.yml. Without it the trees are found by their wood and their leaves.
 *
 * ```yaml
 * saplings:
 *   enabled: true
 *   trees:
 *     cherry: [ MAPLE_1, MAPLE_2 ]
 *     jungle-big: [ SEQUOIA_4 ]     # four saplings in a square
 *   without-room: VANILLA           # or WAIT
 * ```
 */
class SaplingOptions : ConfigTemplate, Properties {
  @Value("saplings.enabled") @Default
  var enabled = true
    private set

  @Value("saplings.trees") @Default
  var trees: Map<String, List<Structure>> = emptyMap()
    private set

  /** What happens where no tree of the pack has room: the tree of the game grows, or the sapling waits. */
  @Value("saplings.without-room") @Default
  var withoutRoom = WithoutRoom.VANILLA
    private set

  enum class WithoutRoom { VANILLA, WAIT }
}

/** What a structure is, seen as a tree. [kinds] has the saplings that can grow into it: 1 for its wood or most of its leaves, less for a few leaves. */
class TreeLook(val id: String, val kinds: Map<String, Double>, val height: Int, val trunk: Int) {
  /** A tree for four saplings. */
  val giant get() = trunk >= GIANT

  companion object {
    const val GIANT = 16
    private val KINDS = listOf("dark_oak", "pale_oak", "oak", "spruce", "birch", "jungle", "acacia", "cherry", "mangrove", "azalea", "poplar")

    /** The kind of a log or of leaves, by the name of the block. Null when it is neither. */
    fun kind(block: String): String? {
      if (!block.endsWith("_log") && !block.endsWith("_wood") && !block.endsWith("_leaves")) return null
      val name = block.removePrefix("stripped_").substringBeforeLast('_')
      return KINDS.firstOrNull { name == it || name.endsWith("_$it") }
    }

    /** @param blocks the name of each block and its height, without the air. Null when it is not a living tree */
    fun of(id: String, blocks: List<Pair<String, Int>>): TreeLook? {
      val wood = Object2IntOpenHashMap<String>()
      val leaves = Object2IntOpenHashMap<String>()
      val heights = java.util.TreeMap<Int, Int>()
      var tree = 0
      for ((name, y) in blocks) {
        val leaf = name.endsWith("_leaves")
        if (!leaf && !name.endsWith("_log") && !name.endsWith("_wood")) continue
        tree++
        if (!leaf) heights.merge(y, 1, Int::plus)
        kind(name)?.let { (if (leaf) leaves else wood).merge(it, 1, Int::plus) }
      }
      if (heights.isEmpty() || leaves.values.sum() < 8 || tree < blocks.size * 0.8) return null
      val bottom = heights.firstKey()
      val height = blocks.maxOf { it.second } - bottom + 1
      // The lowest layer has the roots. A bush has nothing but it.
      val trunk = heights[bottom + 1] ?: 0
      if (height < 4 || trunk == 0) return null
      val kinds = Object2DoubleOpenHashMap<String>()
      wood.maxByOrNull { it.value }?.let { kinds[it.key] = 1.0 }
      val most = leaves.values.max()
      for ((kind, count) in leaves) kinds.merge(kind, if (count == most) 1.0 else 0.35, ::maxOf)
      return TreeLook(id, kinds, height, trunk)
    }
  }
}

/** Finds the tree of the pack for a sapling. */
object Trees {
  /** Which sapling makes a tree of the game, and whether it takes four. Null for mushrooms, chorus and the fungi. */
  fun sapling(type: TreeType): Pair<String, Boolean>? = when (type.name) { // by name: a server older or newer than this has other types
    "TREE", "BIG_TREE", "SWAMP" -> "oak" to false
    "REDWOOD", "TALL_REDWOOD" -> "spruce" to false
    "MEGA_REDWOOD", "MEGA_PINE" -> "spruce" to true
    "BIRCH", "TALL_BIRCH" -> "birch" to false
    "JUNGLE" -> "jungle" to true
    "SMALL_JUNGLE", "COCOA_TREE", "JUNGLE_BUSH" -> "jungle" to false
    "ACACIA" -> "acacia" to false
    "DARK_OAK" -> "dark_oak" to true
    "PALE_OAK", "PALE_OAK_CREAKING" -> "pale_oak" to true
    "AZALEA" -> "azalea" to false
    "MANGROVE", "TALL_MANGROVE" -> "mangrove" to false
    "CHERRY" -> "cherry" to false
    "POPLAR", "RED_POPLAR", "ORANGE_POPLAR", "YELLOW_POPLAR" -> "poplar" to false
    else -> null
  }

  /** A tree that could grow, with how common it is there. */
  class Choice<T>(val tree: T, val look: TreeLook, val weight: Double)

  /**
   * The trees to try, the best group first: the ones of the place with this wood or these leaves, then the ones of the rest of
   * the pack, and the small ones for where there is little room. When the pack has none, any tree of the place. Four saplings look for the giants first, and one never makes a giant.
   */
  fun <T> groups(kind: String, big: Boolean, here: List<Choice<T>>, pack: List<Choice<T>>): List<List<Choice<T>>> {
    fun List<Choice<T>>.same() = mapNotNull { choice -> choice.look.kinds[kind]?.let { Choice(choice.tree, choice.look, choice.weight * it) } }
    fun List<Choice<T>>.tall() = sortedByDescending { it.look.height }.let { all -> all.take((all.size + 2) / 3) }
    val near = here.same()
    val far = pack.same()
    val groups = (if (big) listOf(near.filter { it.look.giant }, far.filter { it.look.giant }, near.tall(), far.tall())
    else listOf(near, far).map { all -> all.filter { !it.look.giant } }).filter { it.isNotEmpty() }
    // A pack without this wood: whatever grows there
    if (groups.isEmpty()) return listOf(if (big) here.tall() else here.filter { !it.look.giant }).filter { it.isNotEmpty() }
    return groups + listOf((near + far).filter { !it.look.giant }.sortedBy { it.look.height }.take(3)).filter { it.isNotEmpty() }
  }

  /** Every tree of the groups in the order to try them: by chance inside a group, the common ones more often first. */
  fun <T> order(groups: List<List<Choice<T>>>, random: java.util.Random, each: Int = 4): List<T> {
    val order = ObjectLinkedOpenHashSet<T>()
    for (group in groups) group.map { it.tree to Math.pow(random.nextDouble(), 1 / it.weight.coerceAtLeast(1e-6)) }.sortedByDescending { it.second }.take(each).forEach { order += it.first }
    return order.toList()
  }

  /** The trees of a pack, by structure. */
  private val known = WeakHashMap<ConfigPack, Map<Structure, TreeLook>>()

  fun of(pack: ConfigPack): Map<Structure, TreeLook> = synchronized(known) {
    known.getOrPut(pack) {
      val trees = Object2ObjectLinkedOpenHashMap<Structure, TreeLook>()
      pack.getRegistry(Structure::class.java).forEach { key, structure -> look(key.id, structure)?.let { trees[structure] = it } }
      trees
    }
  }

  private fun look(id: String, structure: Structure): TreeLook? {
    val model = (structure as? BetterStructure)?.model ?: return null
    return TreeLook.of(id, (0 until model.size).map { BuiltInRegistries.BLOCK.getKey(model.state(it).game().block).path to model.y(it) })
  }

  /** Whether knowing what grows [around] a place takes long: then it is not for the thread of the server. */
  fun readsThePlace(pack: ConfigPack, biome: Biome): Boolean {
    val landscape = landscape(pack) ?: return false
    return landscape.relief() != null && own(biome).keys.any { landscape.plants(it) != null }
  }

  private fun landscape(pack: ConfigPack) = if (pack.context.has(Landscape::class.java)) pack.context.get(Landscape::class.java) else null

  private fun own(biome: Biome) = biome.context.get(NMSAddon.BIOME_FEATURES_KEY)?.features() ?: emptyMap()

  /**
   * What grows around a place, with how often: from the biome, and from the plants of the world file with all of their conditions,
   * as if the land were new. It does not read the blocks of [world], so any thread can ask.
   *
   * @param place false to know only what the biome has
   */
  fun around(pack: ConfigPack, world: WritableWorld, biome: Biome, x: Int, z: Int, place: Boolean = true): Map<Structure, Double> {
    val features = Object2DoubleOpenHashMap<Feature>()
    val landscape = landscape(pack)
    val land = landscape?.relief()?.let { BareLand(world, it) }
    for ((stage, of) in own(biome)) {
      val section = if (land == null || !place) null else landscape.plants(stage)
      if (section == null) {
        of.forEach { features.merge(it, 1.0, Double::plus) }
        continue
      }
      for (px in x - SEEN..x + SEEN) for (pz in z - SEEN..z + SEEN) {
        for (feature in section.at(world.seed, land, px, pz, land!!.surface(px, pz), biome, true)) {
          // Those have their own distributor, that says no almost always; the ones of the section already are what is planted.
          if (feature === PlantSection.OF_THE_BIOME) of.forEach { features.merge(it, 0.01, Double::plus) } else features.merge(feature, 1.0, Double::plus)
        }
      }
    }
    val trees = of(pack)
    val found = Object2DoubleOpenHashMap<Structure>()
    for ((feature, often) in features) {
      val all = feature.structures
      val total = all.values.sum().toDouble()
      for ((structure, weight) in all) if (structure in trees) found.merge(structure, often * weight / total, Double::plus)
    }
    return found
  }

  private const val SEEN = 16

  /** The trees to try for a sapling, the best one first. What the pack.yml says comes before everything. */
  fun candidates(pack: ConfigPack, options: SaplingOptions, kind: String, big: Boolean, around: Map<Structure, Double>, random: java.util.Random): List<BetterStructure> {
    val said = options.trees[if (big) "$kind-big" else kind]
    if (said != null) return said.filterIsInstance<BetterStructure>().shuffled(random)
    val all = of(pack)
    val here = around.map { (structure, often) -> Choice(structure, all.getValue(structure), often) }
    return order(groups(kind, big, here, all.map { (structure, look) -> Choice(structure, look, 1.0) }), random).filterIsInstance<BetterStructure>()
  }

  /** The land as the pack makes it, with grass on it and nothing else. */
  private class BareLand(private val world: WritableWorld, private val relief: Relief) : WritableWorld by world {
    private val surfaces = Long2ObjectOpenHashMap<IntArray>()

    fun surface(x: Int, z: Int): Int =
      surfaces.getOrPut(Placement.column(x shr 4, z shr 4)) { relief.surfaces(world.seed, x shr 4, z shr 4) }[(x and 15) shl 4 or (z and 15)]

    override fun getBlockState(x: Int, y: Int, z: Int): BlockState = if (y <= surface(x, z)) GRASS else AIR
  }

  private val GRASS by lazy { net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState().terra() }
  private val AIR by lazy { net.minecraft.world.level.block.Blocks.AIR.defaultBlockState().terra() }
}
