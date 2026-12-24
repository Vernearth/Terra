package com.dfsek.terra.bukkit.feature

import com.dfsek.tectonic.api.config.template.annotations.Default
import com.dfsek.tectonic.api.config.template.annotations.Value
import com.dfsek.tectonic.api.config.template.`object`.ObjectTemplate
import com.dfsek.terra.api.config.ConfigPack
import com.dfsek.terra.api.world.chunk.generation.ProtoWorld
import com.dfsek.terra.api.world.chunk.generation.stage.GenerationStage
import com.dfsek.terra.bukkit.structure.SiteStage
import com.dfsek.terra.bukkit.world.block.data.BukkitBlockState
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap
import net.minecraft.core.Direction
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.tags.BlockTags
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.SnowLayerBlock
import net.minecraft.world.level.block.StairBlock
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.properties.StairsShape

/**
 * Makes the ground go up in halves where it goes up by one block: a slab at the foot of a lonely step, stairs where one step follows the
 * other, and layers of snow that rise over three blocks. Only air is replaced, so it belongs after the plants.
 */
class StepStage(blocks: Map<String, String>, private val caves: Boolean) : GenerationStage {
  /** What a step is made of. The stairs are null where the game has none of them, and the layers of snow have neither. */
  private class Made(val slab: BlockState?, val stairs: BlockState?)

  private val made = Reference2ObjectOpenHashMap<Block, Made>().also { all ->
    for ((ground, step) in blocks) {
      val snow = step.removePrefix("minecraft:") == "snow"
      all[find(ground)] = if (snow) Made(null, null) else Made(find("${step}_slab").defaultBlockState(), known("${step}_stairs")?.defaultBlockState())
    }
  }
  private var built: Array<SiteStage> = emptyArray()

  override fun populate(world: ProtoWorld) {
    Ground(world).everywhere()
  }

  private inner class Ground(private val world: ProtoWorld) {
    private val minX = world.centerChunkX() shl 4
    private val minZ = world.centerChunkZ() shl 4
    private val minY = world.minHeight
    /** What is built here: nothing is put in it. */
    private val buildings = built.flatMap { it.around(world, minX - 1, minZ - 1, minX + 16, minZ + 16) }.flatMap { it.record.boxes }

    private fun at(x: Int, y: Int, z: Int): BlockState = (world.getBlockState(x, y, z) as BukkitBlockState).handle.state

    /** A whole block: neither a step nor a layer of snow that was put here before counts as ground. */
    private fun full(state: BlockState) = state.isSolidRender

    private fun solid(x: Int, y: Int, z: Int) = full(at(x, y, z))

    /** Whether the ground is one block higher there than y, and not a wall or something that grew. */
    private fun higher(x: Int, y: Int, z: Int): Boolean {
      val step = at(x, y + 1, z)
      return full(step) && !step.`is`(BlockTags.LOGS) && !solid(x, y + 2, z)
    }

    fun everywhere() {
      for (x in minX..minX + 15) for (z in minZ..minZ + 15) {
        val column = world.column(x, z)
        fun read(y: Int) = (column.getBlock(y) as BukkitBlockState).handle.state
        var y = column.top.coerceAtMost(world.maxHeight - 3) + 2
        // Every other block is enough to find each place with two blocks of air
        while (y > minY) {
          if (!read(y).isAir) {
            if (!caves && read(y).let { full(it) && !it.`is`(BlockTags.LOGS) }) break
            y -= 2
            continue
          }
          var open = if (read(y + 1).isAir) 2 else 1
          var ground = read(--y)
          while (ground.isAir && y > minY) { open++; ground = read(--y) }
          if (ground.isAir) break
          if (open >= 2 && full(ground)) step(x, y, z, ground)
          if (!caves && full(ground) && !ground.`is`(BlockTags.LOGS)) break
          y -= 2
        }
      }
    }

    private fun step(x: Int, y: Int, z: Int, ground: BlockState) {
      val own = made[ground.block] ?: return
      var high = 0
      for (side in SIDES.indices) if (higher(x + SIDES[side].stepX, y, z + SIDES[side].stepZ)) high = high or (1 shl side)
      if (own.slab == null) return snow(x, y, z, high)

      var corner = -1
      if (high == 0) {
        for (side in SIDES.indices) {
          val left = SIDES[side].counterClockWise
          if (higher(x + SIDES[side].stepX + left.stepX, y, z + SIDES[side].stepZ + left.stepZ)) { corner = side; break }
        }
        if (corner < 0) return
      }
      // The look of the higher block, that it is a part of. A lonely stone in the soil gets no step
      val first = if (corner >= 0) SIDES[corner] else SIDES[Integer.numberOfTrailingZeros(high)]
      val turn = if (corner >= 0) first.counterClockWise else null
      val above = made[at(x + first.stepX + (turn?.stepX ?: 0), y + 1, z + first.stepZ + (turn?.stepZ ?: 0)).block] ?: return
      val look = if (above.slab != null) above else own
      if (wet(x, y, z) || taken(x, y, z)) return
      set(x, y, z, shaped(x, y, z, look, high, corner) ?: look.slab!!)
    }

    /** Stairs, where the ground goes on down behind the step. */
    private fun shaped(x: Int, y: Int, z: Int, look: Made, high: Int, corner: Int): BlockState? {
      val stairs = look.stairs ?: return null
      fun lower(side: Direction) = !solid(x - side.stepX, y, z - side.stepZ)
      if (corner >= 0) {
        val side = SIDES[corner]
        if (!lower(side) && !lower(side.counterClockWise)) return null
        return stairs.setValue(StairBlock.FACING, side).setValue(StairBlock.SHAPE, StairsShape.OUTER_LEFT)
      }
      for (at in SIDES.indices) {
        val side = SIDES[at]
        if (high and (1 shl at) == 0 || !lower(side)) continue
        val left = high and (1 shl ((at + 3) and 3)) != 0
        val right = high and (1 shl ((at + 1) and 3)) != 0
        val shape = if (left == right) StairsShape.STRAIGHT else if (left) StairsShape.INNER_LEFT else StairsShape.INNER_RIGHT
        return stairs.setValue(StairBlock.FACING, side).setValue(StairBlock.SHAPE, shape)
      }
      return null
    }

    /** Layers that get lower over three blocks. */
    private fun snow(x: Int, y: Int, z: Int, high: Int) {
      var far = if (high != 0) 1 else 0
      if (far == 0) for (side in SIDES) {
        for (d in 1..2) {
          val nx = x + side.stepX * d
          val nz = z + side.stepZ * d
          if (!solid(nx, y, nz) || solid(nx, y + 1, nz)) break
          if (higher(nx + side.stepX, y, nz + side.stepZ)) {
            far = if (far == 0) d + 1 else minOf(far, d + 1)
            break
          }
        }
      }
      if (far == 0 || wet(x, y, z) || taken(x, y, z)) return
      set(x, y, z, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 8 - far * 2))
    }

    private fun wet(x: Int, y: Int, z: Int) = SIDES.any { !at(x + it.stepX, y + 1, z + it.stepZ).fluidState.isEmpty }

    private fun taken(x: Int, y: Int, z: Int) = buildings.any {
      x >= it.minX - 1 && x <= it.maxX + 1 && z >= it.minZ - 1 && z <= it.maxZ + 1 && y >= it.minY - 2 && y <= it.maxY + 1
    }

    private fun set(x: Int, y: Int, z: Int, state: BlockState) = world.setBlockState(x, y + 1, z, BukkitBlockState.of(state), false)
  }

  class Template : ObjectTemplate<GenerationStage> {
    @Value("blocks")
    private lateinit var blocks: Map<String, String>

    @Value("caves")
    @Default
    private var caves: Boolean = false

    override fun get() = StepStage(blocks, caves)
  }

  companion object {
    /** In turning order: the one before is to the left. */
    private val SIDES = arrayOf(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST)

    private fun known(id: String): Block? = BuiltInRegistries.BLOCK.getOptional(Identifier.parse(id)).orElse(null)

    private fun find(id: String): Block = known(id) ?: throw IllegalArgumentException("There is no block $id")

    @JvmStatic
    fun prepareAll(pack: ConfigPack) {
      val sites = pack.stages.filterIsInstance<SiteStage>().toTypedArray()
      pack.stages.filterIsInstance<StepStage>().forEach { it.built = sites }
    }
  }
}
