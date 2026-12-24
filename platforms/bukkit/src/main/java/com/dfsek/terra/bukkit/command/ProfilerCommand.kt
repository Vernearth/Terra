package com.dfsek.terra.bukkit.command

import com.dfsek.terra.api.*
import it.unimi.dsi.fastutil.longs.LongArrayList
import org.bukkit.Bukkit
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * `/terraprofiler start|stop|reset|dump|gen|findbiome`: Terra's built-in generation profiler (terrain, features, structures…).
 * The upstream command lived in the command-profiler addon and was commented out in this fork.
 * `dump` writes the timings (slowest first) to `plugins/Terra/profiler/<date>.txt` and the console.
 */
private lateinit var plugin: org.bukkit.plugin.Plugin
internal fun profilerPlugin(): org.bukkit.plugin.Plugin = plugin

fun profilerCommand(platform: Platform, dataFolder: File, owner: org.bukkit.plugin.Plugin) {
  plugin = owner
  val profiler = platform.profiler
  ComplexCommand("terraprofiler", permission = "terra.profiler") {
    performs { msg("<#2CEF51>Usage: <white>/terraprofiler start | stop | reset | dump") }

    sub("start") {
      profiler.start()
      msg("<#2CEF51>Profiling started. Generate some chunks, then <white>/terraprofiler dump")
    }
    sub("stop") {
      profiler.stop()
      msg("<#2CEF51>Profiling stopped.")
    }
    sub("reset") {
      profiler.reset()
      msg("<#2CEF51>Profiler reset.")
    }
    sub("gen", usage = "<world> [radius] [centerX] [centerZ]") {
      val world = Bukkit.getWorld(arguments.getOrNull(0) ?: "")
      if (world == null) { msg("<#F1194E>Unknown world."); return@sub }
      val radius = arguments.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 64) ?: 8
      val cx = arguments.getOrNull(2)?.toIntOrNull() ?: 0
      val cz = arguments.getOrNull(3)?.toIntOrNull() ?: 0
      val chunks = LongArrayList()
      for (x in cx - radius..cx + radius) for (z in cz - radius..cz + radius) chunks.add((x.toLong() shl 32) or (z.toLong() and 0xFFFFFFFFL))
      val total = chunks.size
      val start = System.nanoTime()
      var next = 0
      var inFlight = 0
      var done = 0
      val target = sender
      msg("<#2CEF51>Generating <white>$total<#2CEF51> chunks in <white>${world.name}<#2CEF51> around chunk <white>$cx, $cz<#2CEF51>...")
      // Paper completes getChunkAtAsync on the main thread, so these counters are only touched there
      fun pump() {
        while (inFlight < 16 && next < total) {
          val key = chunks[next++]
          inFlight++
          world.getChunkAtAsync((key shr 32).toInt(), key.toInt(), true).whenComplete { _, _ ->
            inFlight--
            done++
            if (done == total) {
              val seconds = (System.nanoTime() - start) / 1e9
              val line = "Generated $total chunks in ${world.name} in ${"%.1f".format(seconds)}s (${"%.1f".format(total / seconds)} chunks/s)"
              logInfo(line)
              target.sendMessage(line)
            } else pump()
          }
        }
      }
      pump()
    }.apply {
      addSequentialArg("<world>", WorldCompleter)
      addSequentialArg("[radius]", "4", "8", "16")
      addSequentialArg("[centerX]", NumberCompleter)
      addSequentialArg("[centerZ]", NumberCompleter)
    }
    sub("dump") {
      val timings = profiler.timings
      if (timings.isEmpty()) {
        msg("<#F1194E>No data yet: <white>/terraprofiler start<#F1194E> and generate chunks first.")
        return@sub
      }
      val text = StringBuilder("Terra profiler (times in ns; sum = total time spent)\n\n")
      for ((id, t) in timings.entries.sortedByDescending { it.value.sum() }) {
        text.append(id).append(": ").append(t.toString()).append('\n')
      }
      val dir = File(dataFolder, "profiler").apply { mkdirs() }
      val file = File(dir, LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".txt")
      file.writeText(text.toString())
      logInfo(text.toString())
      msg("<#2CEF51>Profiler data saved to <white>plugins/Terra/profiler/${file.name}")
    }
  }
}
