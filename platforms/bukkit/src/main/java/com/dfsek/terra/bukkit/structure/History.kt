package com.dfsek.terra.bukkit.structure

/**
 * What the years did to a structure. One is picked for each place, and it is the same for every piece of an ASSEMBLY.
 *
 * ```yaml
 * history: { whole: 4, worn: 3, ruined: 2, overgrown: 2 }     # how common each one is
 * history: OVERGROWN                                          # always
 * ```
 */
class History(private val weights: Map<State, Double>) {
  enum class State(val ruin: Ruin?, val aging: Aging?) {
    WHOLE(null, null),
    WORN(null, Aging(0.35, moss = true, cracks = true, vines = true, webs = false, missing = 0.02)),
    RUINED(Ruin(1.0, 0.6), null),

    /** Nobody came for so long that the forest took it: the roof fell in, and things grow on what is left. */
    OVERGROWN(Ruin(1.0, 0.35), Aging(0.95, moss = true, cracks = false, vines = true, webs = false, missing = 0.0))
  }

  fun at(seed: Long): State {
    var roll = noise(seed, 0, 0, 0, 151) * weights.values.sum()
    for ((state, weight) in weights) {
      roll -= weight
      if (roll < 0) return state
    }
    return weights.keys.last()
  }

  companion object {
    @JvmField
    val LOADER = OptionsLoader("history", "always") { o ->
      if (o.has("always")) return@OptionsLoader History(mapOf(o.choice("always", State.WHOLE) to 1.0))
      val weights = State.entries.associateWith { o.number(it.name.lowercase(), 0.0, 0.0, 1000.0) }.filterValues { it > 0 }
      if (weights.isEmpty()) o.fail("say how common each one is: { whole: 4, worn: 3, ruined: 2, overgrown: 2 }")
      History(weights)
    }

    /** Moss on what is left, and what takes root in it. */
    fun overgrow(at: Placement, tops: Iterable<IntArray>) {
      for ((x, y, z) in tops) {
        val there = at.get(x, y, z)?.game() ?: continue
        if (at.get(x, y + 1, z)?.isAir != true) continue
        if (!there.isFaceSturdy(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO, net.minecraft.core.Direction.UP)) continue
        // In patches: the moss spreads from where the water stays
        if (noise(at.seed, x shr 2, 0, z shr 2, 152) * 0.6 + noise(at.seed, x, y, z, 153) * 0.4 > 0.58) continue
        val roll = noise(at.seed, x, y, z, 154)
        if (there.isSolidRender && roll < 0.6) {
          at.set(x, y, z, MOSS)
          at.set(x, y + 1, z, when {
            roll < 0.05 -> AZALEA
            roll < 0.09 -> BUSH
            roll < 0.24 -> GRASS
            roll < 0.34 -> FERN
            else -> CARPET
          })
        } else at.set(x, y + 1, z, CARPET)
      }
    }

    private fun block(block: net.minecraft.world.level.block.Block) = block.defaultBlockState().terra()
    private val MOSS by lazy { block(net.minecraft.world.level.block.Blocks.MOSS_BLOCK) }
    private val CARPET by lazy { block(net.minecraft.world.level.block.Blocks.MOSS_CARPET) }
    private val AZALEA by lazy { block(net.minecraft.world.level.block.Blocks.AZALEA) }
    private val BUSH by lazy { block(net.minecraft.world.level.block.Blocks.FLOWERING_AZALEA) }
    private val GRASS by lazy { block(net.minecraft.world.level.block.Blocks.SHORT_GRASS) }
    private val FERN by lazy { block(net.minecraft.world.level.block.Blocks.FERN) }
  }
}
