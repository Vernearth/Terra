package com.dfsek.terra.bukkit.structure

import com.dfsek.terra.api.block.state.BlockState
import com.dfsek.terra.api.world.WritableWorld
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap
import net.minecraft.core.BlockPos
import net.minecraft.tags.BlockTags
import net.minecraft.world.level.block.LeavesBlock

/**
 * A tree that grows where someone may live: it is made on the side, and only the blocks that fit are handed over. It takes the
 * place of air, plants and leaves, and its roots the one of natural ground, never of anything built.
 *
 * @param saplings the columns of the saplings it grows from, at the height [y]
 * @param loaded   whether a column can be read now
 */
class Growth(private val world: WritableWorld, private val y: Int, private val saplings: Set<Long>, private val loaded: (Int, Int) -> Boolean) : WritableWorld by world {
  private val made = Long2ObjectLinkedOpenHashMap<BlockState>()
  private var wood = 0
  private var stopped = 0
  private var outside = false

  override fun isAccessible(x: Int, y: Int, z: Int): Boolean = loaded(x, z).also { if (!it) outside = true }

  override fun getBlockState(x: Int, y: Int, z: Int): BlockState = made[BlockPos.asLong(x, y, z)] ?: world.getBlockState(x, y, z)

  override fun setBlockState(x: Int, y: Int, z: Int, data: BlockState, physics: Boolean) {
    val trunk = StructureModel.isWood(data)
    if (trunk && y >= this.y) wood++
    if (!fits(x, y, z, data)) {
      if (trunk && y >= this.y) stopped++
      return
    }
    made.put(BlockPos.asLong(x, y, z), data)
  }

  override fun addPostgenCallback(x: Int, z: Int, callback: com.dfsek.terra.api.postgen.PostgenCallback) {
    outside = true
  }

  override fun addNaturalSpawn(key: String, minX: Int, minY: Int, minZ: Int, maxX: Int, maxY: Int, maxZ: Int) {}

  private fun fits(x: Int, y: Int, z: Int, data: BlockState): Boolean {
    val there = world.getBlockState(x, y, z)
    if (y == this.y && Placement.column(x, z) in saplings) return true
    if (there.game().block is net.minecraft.world.level.block.SaplingBlock) return false // another tree is to grow there
    if (there.isAir || StructureModel.isLeaf(there)) return true
    if (y < this.y) return y >= this.y - ROOTS && Placement.natural(there) && !data.isAir
    // Water stays, and so does what has a use, such as a torch or a rail
    return !there.isLiquid && there.game().canBeReplaced()
  }

  /** The blocks of the tree, or null when it has no room or reaches where nothing is loaded. */
  fun blocks(): Map<BlockPos, BlockState>? {
    if (outside || wood == 0 || stopped * 25 > wood) return null
    val tree = Object2ObjectLinkedOpenHashMap<BlockPos, BlockState>()
    // What a block in the way cut off does not hang in the air.
    val open = ArrayDeque<BlockPos>()
    made.keys.map { BlockPos.of(it) }.filter { StructureModel.isWood(made[it.asLong()]) }
      .minByOrNull { at -> saplings.minOf { at.distSqr(BlockPos(Placement.columnX(it), y, Placement.columnZ(it))) } }?.let { open += it }
    val seen = ObjectOpenHashSet(open)
    while (open.isNotEmpty()) {
      val at = open.removeFirst()
      tree[at] = made[at.asLong()]
      for (dx in -1..1) for (dy in -1..1) for (dz in -1..1) {
        val next = at.offset(dx, dy, dz)
        if (made[next.asLong()]?.isAir == false && seen.add(next)) open += next
      }
    }
    // The saplings that the trunk does not cover are used up.
    for (sapling in saplings) tree.putIfAbsent(BlockPos(Placement.columnX(sapling), y, Placement.columnZ(sapling)), Placement.air(world))
    decay(tree)
    return tree
  }

  /** The leaves of a tree in a file never fall. The ones that the game would keep on this tree become its leaves, and go when it is cut. */
  private fun decay(tree: MutableMap<BlockPos, BlockState>) {
    var edge = tree.filterValues { it.game().`is`(BlockTags.LOGS) }.keys.toList()
    val seen = ObjectOpenHashSet(edge)
    for (distance in 1..LeavesBlock.DECAY_DISTANCE - 1) {
      val next = ObjectArrayList<BlockPos>()
      for (at in edge) for (side in net.minecraft.core.Direction.entries) {
        val to = at.relative(side)
        val state = tree[to]?.game() ?: continue
        if (state.block !is LeavesBlock || !seen.add(to)) continue
        tree[to] = state.setValue(LeavesBlock.DISTANCE, distance).setValue(LeavesBlock.PERSISTENT, false).terra()
        next += to
      }
      edge = next
    }
  }

  companion object {
    /** How deep its roots go. */
    private const val ROOTS = 5

    /**
     * Grows the first of [trees] that has room.
     *
     * @param x of the sapling, or of the corner of the four of them
     */
    fun grow(trees: List<BetterStructure>, world: WritableWorld, x: Int, y: Int, z: Int, big: Boolean, random: java.util.Random, loaded: (Int, Int) -> Boolean): Pair<BetterStructure, Map<BlockPos, BlockState>>? {
      val saplings = if (big) setOf(Placement.column(x, z), Placement.column(x + 1, z), Placement.column(x, z + 1), Placement.column(x + 1, z + 1)) else setOf(Placement.column(x, z))
      for (tree in trees) for (turn in 1..TURNS) {
        val growth = Growth(world, y, saplings, loaded)
        tree.grow(x, y, z, growth, random.nextLong())
        growth.blocks()?.let { return tree to it }
        if (growth.outside) break
      }
      return null
    }

    private const val TURNS = 2
  }
}
