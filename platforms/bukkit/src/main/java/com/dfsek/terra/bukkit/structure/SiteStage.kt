package com.dfsek.terra.bukkit.structure

import com.dfsek.tectonic.api.config.template.annotations.Default
import com.dfsek.tectonic.api.config.template.annotations.Value
import com.dfsek.tectonic.api.config.template.`object`.ObjectTemplate
import com.dfsek.terra.api.config.ConfigPack
import com.dfsek.terra.api.noise.NoiseSampler
import com.dfsek.terra.api.structure.Structure
import com.dfsek.terra.api.util.Rotation
import com.dfsek.terra.api.util.collection.ProbabilityCollection
import com.dfsek.terra.api.world.WritableWorld
import com.dfsek.terra.api.world.chunk.generation.ProtoWorld
import com.dfsek.terra.api.world.chunk.generation.stage.GenerationStage
import com.dfsek.terra.api.world.landscape.Landscape
import com.dfsek.terra.api.world.landscape.Sites
import com.dfsek.terra.bukkit.memory.Remembered
import com.dfsek.terra.bukkit.memory.StructureBook
import com.dfsek.terra.bukkit.memory.StructureMemory
import com.dfsek.terra.bukkit.memory.StructureRecord
import org.slf4j.LoggerFactory
import java.util.Random
import java.util.concurrent.ConcurrentHashMap

/** A structure that can be planned before the land is there, and made chunk by chunk. */
interface SiteStructure : Remembered {
  /** The furthest it goes to a side from the block it is placed at. */
  val reach: Int

  /** What it takes: with the same seed and place it is always the same. */
  fun plan(world: WritableWorld, x: Int, y: Int, z: Int, seed: Long): StructureRecord

  /** Called once, when the chunk of its middle is made. */
  fun started(world: WritableWorld, record: StructureRecord)
}

/**
 * Builds on the sites of the world file:
 *
 * ```yaml
 * stages:
 *   - id: castles
 *     type: SITE
 *     site: castle                 # the name in the world file
 *     structures: {CASTLE: 3, OLD_KEEP: 1}
 *     face: sealine                # optional: a map of the world file. The front (south in the file) looks where it is lowest,
 *                                  # -sealine: where it is highest. A BETTER_STRUCTURE with rotation: true
 *     across: stream               # or this: the front and the back both lie where it is high, for a bridge over a river
 * ```
 *
 * Every chunk makes its own part of what stands on a site, so it does not matter which one comes first, how big it is, or whether
 * the server stops in the middle: there are no halves.
 */
class SiteStage(
  val site: String,
  private val structures: ProbabilityCollection<String>,
  private val face: String = "",
  private val across: String = ""
) : GenerationStage, Sites.Builder {
  /** Something that is built on a site. */
  class Plan(val structure: SiteStructure, val record: StructureRecord)

  private data class Place(val seed: Long, val site: Sites.Site)

  private var sites: Sites? = null
  private var known: Map<String, SiteStructure> = emptyMap()
  private var reach = 0
  private var looks: NoiseSampler? = null
  private val plans = ConcurrentHashMap<Place, Plan>()

  /** When all of the pack is loaded: finds the site and the structures, and tells what is wrong. */
  fun prepare(pack: ConfigPack) {
    val landscape = if (pack.context.has(Landscape::class.java)) pack.context.get(Landscape::class.java) else null
      ?: throw IllegalArgumentException("A stage with type: SITE needs a world file (world: in the pack.yml)")
    val sites = landscape.sites()[site]
      ?: throw IllegalArgumentException("The stage builds on the site '$site', and the world file has " +
        if (landscape.sites().isEmpty()) "no sites. They look like: sites $site 900 wide 60 = height" else "only: ${landscape.sites().keys.joinToString()}")
    val registry = pack.getRegistry(Structure::class.java)
    known = structures.contents.associateWith { id ->
      val found = registry.getByID(id).orElse(null) ?: throw IllegalArgumentException("The stage of the site '$site' wants the structure $id, which is not in the pack")
      found as? SiteStructure ?: throw IllegalArgumentException("$id can't stand on a site: only BETTER_STRUCTURE and ASSEMBLY can")
    }
    val map = across.ifEmpty { face.removePrefix("-") }
    if (map.isNotEmpty()) {
      val maps = landscape.overview().maps()
      looks = maps[map] ?: throw IllegalArgumentException("The stage of the site '$site' looks at the map '$map', and the world file has only: ${maps.keys.joinToString()}")
      for ((id, structure) in known) if (structure !is BetterStructure) logger.warn("{} is not a BETTER_STRUCTURE: the stage of the site '{}' can't turn it", id, site)
    }
    reach = known.values.maxOf { it.reach }
    for ((id, structure) in known) {
      if (structure is BetterStructure && structure.model.let { maxOf(it.width, it.length) } > sites.wide()) logger.warn(
        "{} is {} x {} blocks and the flat ground of the site '{}' is {} wide: a part of it stands on the slope", id, structure.model.width, structure.model.length, site, sites.wide())
    }
    this.sites = sites
    landscape.builders(landscape.builders() + this)
  }

  /** Everything that can have a block in an area. */
  fun around(world: WritableWorld, minX: Int, minZ: Int, maxX: Int, maxZ: Int): List<Plan> =
    near(world.seed, minX, minZ, maxX, maxZ).let { near -> if (near.isEmpty()) emptyList() else near.map { plan(world, it) } }

  private fun near(seed: Long, minX: Int, minZ: Int, maxX: Int, maxZ: Int): List<Sites.Site> =
    sites?.between(seed, minX - reach, minZ - reach, maxX + reach, maxZ + reach) ?: emptyList()

  private fun plan(world: WritableWorld, site: Sites.Site): Plan {
    val place = Place(world.seed, site)
    plans[place]?.let { return it }
    if (plans.size > 512) plans.clear()
    val structure = known.getValue(structures.get(Random(site.seed)))
    val seed = if (structure is BetterStructure) turned(structure, world.seed, site) else site.seed
    // The same one, whoever comes first
    return plans.putIfAbsent(place, Plan(structure, structure.plan(world, site.x, site.level + 1, site.z, seed))) ?: plans.getValue(place)
  }

  /** The seed that turns it to where its map says. */
  private fun turned(structure: BetterStructure, world: Long, site: Sites.Site): Long {
    val map = looks ?: return site.seed
    val far = maxOf(8, (sites?.wide() ?: 0) / 2 + 2)
    fun at(x: Int, z: Int) = (map.noise(world, (site.x + x * far).toDouble(), (site.z + z * far).toDouble()) +
      map.noise(world, (site.x + x * far * 2).toDouble(), (site.z + z * far * 2).toDouble())) * if (face.startsWith("-")) -1 else 1
    val east = at(1, 0); val west = at(-1, 0); val south = at(0, 1); val north = at(0, -1)
    val turn = if (across.isNotEmpty()) {
      val side = site.seed and 1L == 0L
      if (east + west > south + north) if (side) Rotation.CCW_90 else Rotation.CW_90 else if (side) Rotation.NONE else Rotation.CW_180
    } else listOf(Rotation.NONE to south, Rotation.CW_90 to west, Rotation.CW_180 to north, Rotation.CCW_90 to east).minBy { it.second }.first
    return structure.seedFor(site.seed, turn)
  }

  override fun populate(world: ProtoWorld) {
    val cx = world.centerChunkX()
    val cz = world.centerChunkZ()
    val minX = cx shl 4
    val minZ = cz shl 4
    for (plan in around(world, minX, minZ, minX + 15, minZ + 15)) {
      val record = plan.record
      if (record.boxes.none { it.minX <= minX + 15 && it.maxX >= minX && it.minZ <= minZ + 15 && it.maxZ >= minZ }) {
        // Its foundation can be wider than itself
        if (!record.box.has(minX.coerceAtLeast(record.box.minX.coerceAtMost(minX + 15)), record.box.minY, minZ.coerceAtLeast(record.box.minZ.coerceAtMost(minZ + 15)), FOUNDATION)) continue
      }
      plan.structure.complete(world, record, cx, cz)
      if (plan.structure.memory != null) StructureMemory.remember(world, StructureRecord(record.id, record.x, record.y, record.z, record.seed, record.boxes))
      if (record.x shr 4 == cx && record.z shr 4 == cz) plan.structure.started(world, record)
    }
  }

  override fun isBuilt(world: WritableWorld, x: Int, y: Int, z: Int, margin: Int): Boolean =
    near(world.seed, x - margin, z - margin, x + margin, z + margin).any { site ->
      plan(world, site).record.boxes.any { x >= it.minX - margin && x <= it.maxX + margin && z >= it.minZ - margin && z <= it.maxZ + margin && y >= it.minY - BELOW && y <= it.maxY + 1 }
    }

  class Template : ObjectTemplate<GenerationStage> {
    @Value("site")
    private lateinit var site: String

    @Value("structures")
    private lateinit var structures: ProbabilityCollection<String>

    @Value("face")
    @Default
    private var face: String = ""

    @Value("across")
    @Default
    private var across: String = ""

    override fun get() = SiteStage(site, structures, face, across)
  }

  companion object {
    private val logger = LoggerFactory.getLogger("Terra structures")

    /** How far a foundation can go around its structure, and how far under it nothing else grows. */
    private const val FOUNDATION = 16
    private const val BELOW = 6

    @JvmStatic
    fun prepareAll(pack: ConfigPack) = pack.stages.filterIsInstance<SiteStage>().forEach { it.prepare(pack) }
  }
}
