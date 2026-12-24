package com.dfsek.terra.bukkit.structure

import com.dfsek.tectonic.api.depth.DepthTracker
import com.dfsek.tectonic.api.exception.LoadException
import com.dfsek.tectonic.api.loader.ConfigLoader
import com.dfsek.tectonic.api.loader.type.TypeLoader
import com.dfsek.terra.api.block.state.BlockState
import com.dfsek.terra.api.structure.Structure
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet
import java.lang.reflect.AnnotatedType

/** A map of a config, read by name. What is left unread at the end is a mistake of who wrote it, and is said. */
class Options(private val map: Map<*, *>, val loader: ConfigLoader, val depth: DepthTracker, private val what: String) {
  private val read = ObjectOpenHashSet<String>()

  fun fail(text: String): Nothing = throw LoadException("$what: $text", depth)

  fun raw(name: String): Any? {
    read += name
    return map[name]
  }

  fun has(name: String) = map.containsKey(name)

  fun text(name: String, default: String): String = raw(name)?.toString() ?: default

  fun flag(name: String, default: Boolean): Boolean = when (val value = raw(name)) {
    null -> default
    is Boolean -> value
    else -> fail("\"$name\" is true or false, not \"$value\"")
  }

  fun number(name: String, default: Double, min: Double, max: Double): Double {
    val value = raw(name) ?: return default
    val number = (value as? Number)?.toDouble() ?: value.toString().toDoubleOrNull() ?: fail("\"$name\" must be a number, not \"$value\"")
    if (number !in min..max) fail("\"$name\" must be from ${trim(min)} to ${trim(max)}, not ${trim(number)}")
    return number
  }

  fun int(name: String, default: Int, min: Int, max: Int): Int = number(name, default.toDouble(), min.toDouble(), max.toDouble()).toInt()

  /** A number, or "2..5". */
  fun range(name: String, default: IntRange, min: Int, max: Int): IntRange = range(raw(name) ?: return default, name, min, max)

  fun range(value: Any, name: String, min: Int, max: Int): IntRange {
    val parts = value.toString().split("..").map { it.trim().toIntOrNull() ?: fail("\"$name\" is a number or a range like 2..5, not \"$value\"") }
    val range = parts.first()..parts.last()
    if (parts.size > 2 || range.isEmpty() || range.first < min || range.last > max) fail("\"$name\" must be from $min to $max, like 2..5, not \"$value\"")
    return range
  }

  inline fun <reified E : Enum<E>> choice(name: String, default: E): E {
    val value = raw(name) ?: return default
    return enumValues<E>().firstOrNull { it.name.equals(value.toString().replace('-', '_'), true) }
      ?: fail("\"$name\" can't be \"$value\". Use one of: ${enumValues<E>().joinToString { it.name }}")
  }

  fun texts(name: String): List<String> = when (val value = raw(name)) {
    null -> emptyList()
    is Collection<*> -> value.map { it.toString() }
    else -> listOf(value.toString())
  }

  /** One block or a list of them. One that is written more times is picked more. */
  fun blocks(name: String): List<BlockState> = texts(name).map { loader.loadType(BlockState::class.java, it, depth) as BlockState }

  fun list(name: String): List<Options> = list(raw(name) ?: return emptyList(), name)

  fun list(value: Any, name: String): List<Options> = (value as? Collection<*> ?: listOf(value)).mapIndexed { index, item ->
    Options(item as? Map<*, *> ?: fail("every item of \"$name\" is a map of options"), loader, depth, "$what, $name ${index + 1}")
  }

  fun done() {
    val unknown = map.keys.map { it.toString() } - read
    if (unknown.isNotEmpty()) fail("unknown option ${unknown.joinToString { "\"$it\"" }}. It has: ${read.sorted().joinToString()}")
  }

  private fun trim(value: Double) = if (value == Math.rint(value)) value.toLong().toString() else value.toString()
}

/** Reads a type that is a short text or a map of options. */
class OptionsLoader<T>(private val what: String, private val short: String, private val build: (Options) -> T) : TypeLoader<T> {
  override fun load(type: AnnotatedType, value: Any, loader: ConfigLoader, depth: DepthTracker): T {
    val map = if (value is Map<*, *>) value else mapOf(short to value)
    val options = Options(map, loader, depth, what)
    return build(options).also { options.done() }
  }
}

/** A structure by id, looked up when it is needed: structures can name each other in any order. Shortcuts (FURNITURE:x) load at once. */
class StructureLink(val id: String, private val shortcut: Structure?) {
  fun find(pack: com.dfsek.terra.api.config.ConfigPack): Structure? {
    if (shortcut != null) return shortcut
    val found = pack.getRegistry(Structure::class.java).getByID(id).orElse(null)
    if (found == null && missing.add("${pack.id}:$id")) {
      org.slf4j.LoggerFactory.getLogger(BetterStructure::class.java).warn("Pack {}: there is no structure {}. Nothing is placed for it.", pack.id, id)
    }
    return found
  }

  companion object {
    private val missing: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    fun of(options: Options, id: String) = StructureLink(id, if (':' in id) options.loader.loadType(Structure::class.java, id, options.depth) as Structure else null)
  }
}

/** The same for the same place and seed, in any thread and any order. From 0 to 1. */
fun noise(seed: Long, x: Int, y: Int, z: Int, salt: Int): Double {
  var h = seed xor x * 341873128712L xor z * 132897987541L xor y * 6364136223846793L xor salt * 0x9E3779B97F4A7C15uL.toLong()
  h = (h xor (h ushr 30)) * -0x40a7b892e31b1a47L
  h = (h xor (h ushr 27)) * -0x6b2fb644ecceee15L
  h = h xor (h ushr 31)
  return (h ushr 11) / (1L shl 53).toDouble()
}

fun <T> List<T>.at(noise: Double): T = this[(noise * size).toInt().coerceIn(0, size - 1)]

fun IntRange.at(noise: Double): Int = first + (noise * (last - first + 1)).toInt().coerceAtMost(last - first)
