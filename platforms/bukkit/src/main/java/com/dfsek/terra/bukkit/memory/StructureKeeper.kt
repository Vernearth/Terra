package com.dfsek.terra.bukkit.memory

import com.dfsek.terra.bukkit.mythic.MythicBridge
import com.dfsek.terra.bukkit.regen.ChunkRegen
import com.dfsek.terra.bukkit.util.Loot
import com.dfsek.terra.bukkit.world.BukkitAdapter
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.Container
import org.bukkit.block.DoubleChest
import org.bukkit.entity.Enderman
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Ravager
import org.bukkit.entity.Wither
import org.bukkit.entity.Zombie
import org.bukkit.event.Cancellable
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockBurnEvent
import org.bukkit.event.block.BlockExplodeEvent
import org.bukkit.event.block.BlockPistonEvent
import org.bukkit.event.block.BlockPistonExtendEvent
import org.bukkit.event.block.BlockPistonRetractEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.event.player.PlayerBucketEmptyEvent
import org.bukkit.event.player.PlayerBucketFillEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.world.ChunkLoadEvent
import org.bukkit.event.world.WorldUnloadEvent
import org.bukkit.loot.LootContext
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import java.util.UUID

/** Does what the [Memory] of a structure says, for the ones that stand in the worlds. */
object StructureKeeper : Listener {
  /** Who has it can build and break in every structure. */
  const val PERMISSION = "terra.structures.build"
  private const val BOSS_AWAY = 128.0

  private var plugin: Plugin? = null
  private val bossKey by lazy { NamespacedKey("terra", "structure-boss") }
  private val bosses = Object2ObjectOpenHashMap<String, UUID>()
  private val warned = Object2LongOpenHashMap<UUID>()
  private val stood = Object2LongOpenHashMap<UUID>()
  private val broken = ObjectOpenHashSet<String>()

  @JvmStatic
  fun enable(plugin: Plugin) {
    this.plugin = plugin
    Bukkit.getPluginManager().registerEvents(this, plugin)
    Bukkit.getScheduler().runTaskTimer(plugin, Runnable { Bukkit.getOnlinePlayers().forEach(::find) }, 20, 10)
    Bukkit.getScheduler().runTaskTimer(plugin, Runnable { Bukkit.getWorlds().filter(ChunkRegen::isTerra).forEach(::bosses) }, 40, 40)
  }

  // ------------------------------------------------------------------ finding

  private fun find(player: Player) {
    if (player.gameMode == GameMode.SPECTATOR || !ChunkRegen.isTerra(player.world)) return
    val at = player.location
    val place = at.block.blockKey
    if (stood.put(player.uniqueId, place) == place) return
    for (record in StructureMemory.at(at)) {
      if (player.uniqueId in record.found) continue
      val memory = StructureMemory.structure(at.world, record)?.memory ?: continue
      if (!memory.discover) continue
      val event = StructureFoundEvent(player, record, memory)
      if (!event.callEvent()) continue
      StructureMemory.book(at.world).found(record, player.uniqueId)
      if (event.showsTitle) greet(player, memory)
    }
  }

  private fun greet(player: Player, memory: Memory) {
    player.showTitle(Title.title(text("<#FFD166><b><name></b>", memory), text("<#6E6E6E>ʏᴏᴜ ꜰᴏᴜɴᴅ ᴀ ɴᴇᴡ ᴘʟᴀᴄᴇ", memory)))
    player.playSound(Sound.sound(Key.key("ui.toast.challenge_complete"), Sound.Source.MASTER, 0.6f, 1.2f), Sound.Emitter.self())
  }

  private fun text(text: String, memory: Memory): Component = MiniMessage.miniMessage().deserialize(text, Placeholder.parsed("name", memory.name))

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    warned -= event.player.uniqueId
    stood -= event.player.uniqueId
  }

  // ------------------------------------------------------------------ protection

  private fun guard(block: Block, guard: Memory.Guard): Memory? {
    if (!ChunkRegen.isTerra(block.world)) return null
    for (record in StructureMemory.book(block.world).at(block.x, block.y, block.z)) {
      val memory = StructureMemory.structure(block.world, record)?.memory ?: continue
      if (guard in memory.protect) return memory
    }
    return null
  }

  private fun stop(event: Cancellable, player: Player?, block: Block, guard: Memory.Guard) {
    if (player?.hasPermission(PERMISSION) == true) return
    val memory = guard(block, guard) ?: return
    event.isCancelled = true
    val now = System.currentTimeMillis()
    if (player == null || now - (warned.put(player.uniqueId, now) ?: 0) < 1000) return
    player.sendActionBar(text("<#FF3B5C><name> <#A8A8A8>is protected", memory))
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  fun onBreak(event: BlockBreakEvent) = stop(event, event.player, event.block, Memory.Guard.BREAK)

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  fun onPlace(event: BlockPlaceEvent) = stop(event, event.player, event.block, Memory.Guard.PLACE)

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  fun onEmpty(event: PlayerBucketEmptyEvent) = stop(event, event.player, event.block, Memory.Guard.PLACE)

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  fun onFill(event: PlayerBucketFillEvent) = stop(event, event.player, event.block, Memory.Guard.BREAK)

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  fun onBurn(event: BlockBurnEvent) = stop(event, null, event.block, Memory.Guard.BREAK)

  /** Sand that falls, sheep that eat and villagers that farm are the life of the place. */
  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  fun onChange(event: EntityChangeBlockEvent) {
    val guard = when (event.entity) {
      is Wither, is Enderman, is Ravager -> Memory.Guard.EXPLODE
      is Zombie -> Memory.Guard.BREAK
      else -> return
    }
    stop(event, null, event.block, guard)
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  fun onExplode(event: EntityExplodeEvent) = spare(event.blockList())

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  fun onExplode(event: BlockExplodeEvent) = spare(event.blockList())

  private fun spare(blocks: MutableList<Block>) {
    blocks.removeIf { guard(it, Memory.Guard.EXPLODE) != null }
  }

  /** Water and lava from outside stay outside. */
  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  fun onFlow(event: org.bukkit.event.block.BlockFromToEvent) {
    if (guard(event.toBlock, Memory.Guard.PLACE) != null && guard(event.block, Memory.Guard.PLACE) == null) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  fun onDispense(event: org.bukkit.event.block.BlockDispenseEvent) {
    val name = event.item.type.name
    if (!name.endsWith("BUCKET") && name != "FLINT_AND_STEEL" && name != "FIRE_CHARGE") return
    val facing = (event.block.blockData as? org.bukkit.block.data.Directional)?.facing ?: return
    if (guard(event.block.getRelative(facing), Memory.Guard.PLACE) != null && guard(event.block, Memory.Guard.PLACE) == null) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  fun onPush(event: BlockPistonExtendEvent) = piston(event, event.blocks, event.direction)

  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  fun onPull(event: BlockPistonRetractEvent) = piston(event, event.blocks, event.direction)

  /** A piston of the structure moves what is its own. One from outside moves nothing in or out. */
  private fun piston(event: BlockPistonEvent, moved: List<Block>, direction: BlockFace) {
    if (guard(event.block, Memory.Guard.BREAK) != null) return
    // Its own head breaks a torch or a flower
    if (event is BlockPistonExtendEvent && guard(event.block.getRelative(direction), Memory.Guard.BREAK) != null) event.isCancelled = true
    if (moved.any { guard(it, Memory.Guard.BREAK) != null || guard(it.getRelative(direction), Memory.Guard.BREAK) != null }) event.isCancelled = true
  }

  // ------------------------------------------------------------------ loot

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  fun onOpen(event: InventoryOpenEvent) {
    val player = event.player as? Player ?: return
    if (player.gameMode == GameMode.SPECTATOR) return
    when (val holder = event.inventory.holder) {
      is DoubleChest -> {
        (holder.leftSide as? Container)?.let { refill(it, player) }
        (holder.rightSide as? Container)?.let { refill(it, player) }
      }
      is Container -> refill(holder, player)
      else -> return
    }
  }

  private fun refill(container: Container, player: Player) {
    val world = container.world
    if (!ChunkRegen.isTerra(world)) return
    val book = StructureMemory.book(world)
    for (record in book.at(container.x, container.y, container.z)) {
      val structure = StructureMemory.structure(world, record) ?: continue
      val wait = structure.memory?.refill ?: continue
      val place = net.minecraft.core.BlockPos.asLong(container.x, container.y, container.z)
      val table = StructureMemory.containers(structure, world, record)[place] ?: continue
      val inventory = (container.block.state as? Container)?.let { (it as? org.bukkit.block.Chest)?.blockInventory ?: it.inventory } ?: return
      val now = System.currentTimeMillis()
      when (Refill.of(record.filled[place], now, wait, inventory.isEmpty)) {
        Refill.NOTHING -> return
        Refill.START -> book.filled(record, place, now)
        Refill.FILL -> {
          val loot = Loot.find(table) ?: return
          loot.fillInventory(inventory, java.util.Random(), LootContext.Builder(container.location).lootedEntity(player).build())
          book.filled(record, place, now)
        }
      }
      return
    }
  }

  // ------------------------------------------------------------------ bosses

  private fun bosses(world: World) {
    val players = world.players.filter { it.gameMode != GameMode.SPECTATOR && !it.isDead }
    if (players.isEmpty()) return
    val near = ObjectLinkedOpenHashSet<StructureRecord>()
    players.forEach { near += StructureMemory.nearest(it.location, 96) }
    for (record in near) {
      val structure = StructureMemory.structure(world, record) ?: continue
      val boss = structure.memory?.boss ?: continue
      val place = StructureMemory.bossPlace(structure, world, record)
      val at = Location(world, place[0] + 0.5, place[1].toDouble(), place[2] + 0.5)
      if (StructureBook.chunk(place[0] shr 4, place[2] shr 4) in record.missing) continue
      if (!at.isChunkLoaded || players.none { it.location.distanceSquared(at) <= boss.range * boss.range }) continue
      if (System.currentTimeMillis() - record.bossDied < boss.respawn) continue
      val key = "${world.uid} ${record.key}"
      val called = bosses[key]
      val known = called?.let(Bukkit::getEntity)
      // It is somewhere in a chunk that is not loaded: onGone tells when it really is no more
      if (called != null && known == null) continue
      // One from before the server started could be in a chunk around that is not there yet
      if (known == null && !isAround(at, boss.range.toDouble())) continue
      val alive = known ?: at.getNearbyEntities(BOSS_AWAY, BOSS_AWAY, BOSS_AWAY).firstOrNull { it.persistentDataContainer.get(bossKey, PersistentDataType.STRING) == record.key }
      if (alive != null && !alive.isDead) {
        bosses[key] = alive.uniqueId
        // It does not leave its place.
        if (alive.world == world && alive.location.distanceSquared(at) > boss.range * boss.range * 1.5) alive.teleportAsync(at)
        continue
      }
      val fresh = call(boss, at) ?: continue
      fresh.persistentDataContainer.set(bossKey, PersistentDataType.STRING, record.key)
      bosses[key] = fresh.uniqueId
    }
  }

  private fun isAround(at: Location, range: Double): Boolean {
    val far = minOf((range * 1.25).toInt() shr 4, at.world.viewDistance - 2, 8).coerceAtLeast(0)
    for (x in -far..far) for (z in -far..far) {
      val cx = (at.blockX shr 4) + x
      val cz = (at.blockZ shr 4) + z
      if (!at.world.isChunkLoaded(cx, cz) || !at.world.getChunkAt(cx, cz).isEntitiesLoaded) return false
    }
    return true
  }

  /** Killed, removed or gone in any other way, but not when only its chunk goes. */
  @EventHandler
  fun onGone(event: org.bukkit.event.entity.EntityRemoveEvent) {
    if (event.cause == org.bukkit.event.entity.EntityRemoveEvent.Cause.UNLOAD || bosses.isEmpty()) return
    val key = event.entity.persistentDataContainer.get(bossKey, PersistentDataType.STRING) ?: return
    bosses.remove("${event.entity.world.uid} $key", event.entity.uniqueId)
  }

  private fun call(boss: Memory.Boss, at: Location): Entity? = try {
    if (boss.mob.startsWith("mythic:")) {
      if (Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) MythicBridge.spawn(boss.mob.removePrefix("mythic:"), at, boss.level) else null
    } else {
      val type = NamespacedKey.fromString(boss.mob)?.let(Registry.ENTITY_TYPE::get) ?: error("there is no mob ${boss.mob}")
      at.world.spawnEntity(at, type).also { (it as? LivingEntity)?.removeWhenFarAway = false }
    }
  } catch (problem: Exception) {
    if (broken.add(boss.mob)) plugin?.slF4JLogger?.warn("The boss {} of a structure did not come", boss.mob, problem)
    null
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  fun onDeath(event: EntityDeathEvent) {
    val key = event.entity.persistentDataContainer.get(bossKey, PersistentDataType.STRING) ?: return
    val world = event.entity.world
    bosses -= "${world.uid} $key"
    // The key ends with x, y and z
    val place = key.split(',').takeLast(3).map { it.toIntOrNull() ?: return }
    val book = StructureMemory.book(world)
    book.around(place[0], place[2], 16).firstOrNull { it.key == key }?.let { book.bossDied(it, System.currentTimeMillis()) }
  }

  // ------------------------------------------------------------------ parts that are missing

  @EventHandler(priority = EventPriority.LOW)
  fun onLoad(event: ChunkLoadEvent) {
    if (ChunkRegen.isTerra(event.world)) complete(event.world, event.chunk.x, event.chunk.z)
  }

  /** Places what is missing in the chunks that are already loaded. From any thread. */
  internal fun check(world: World, record: StructureRecord) {
    val plugin = plugin?.takeIf { it.isEnabled } ?: return
    // The chunk that has just been made is not in the world yet.
    Bukkit.getScheduler().runTaskLater(plugin, Runnable {
      for (chunk in record.missing.toList()) {
        val x = chunk.toInt()
        val z = (chunk shr 32).toInt()
        if (world.isChunkLoaded(x, z)) complete(world, x, z)
      }
    }, 40)
  }

  private fun complete(world: World, chunkX: Int, chunkZ: Int) {
    val book = StructureMemory.book(world)
    val chunk = StructureBook.chunk(chunkX, chunkZ)
    for (record in book.inChunk(chunkX, chunkZ)) {
      if (chunk !in record.missing) continue
      // Without its pack it waits: the part is not lost
      val structure = StructureMemory.structure(world, record) ?: continue
      try {
        structure.complete(BukkitAdapter.adapt(world), record, chunkX, chunkZ)
        book.placed(record, chunk)
      } catch (problem: Exception) {
        if (broken.add("part ${record.id}")) plugin?.slF4JLogger?.error("A part of {} at {} {} could not be placed", record.id, chunkX shl 4, chunkZ shl 4, problem)
      }
    }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  fun onUnload(event: org.bukkit.event.world.ChunkUnloadEvent) = StructureMemory.saved(event.world, StructureBook.chunk(event.chunk.x, event.chunk.z))

  @EventHandler(priority = EventPriority.MONITOR)
  fun onSave(event: org.bukkit.event.world.WorldSaveEvent) = StructureMemory.saved(event.world)

  /** The server stops: it saves all the chunks after the plugins are off. */
  @EventHandler
  fun onDisable(event: org.bukkit.event.server.PluginDisableEvent) {
    if (event.plugin == plugin) Bukkit.getWorlds().forEach { StructureMemory.saved(it) }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onUnload(event: WorldUnloadEvent) = StructureMemory.forget(event.world)
}
