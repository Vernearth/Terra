package com.dfsek.terra.bukkit.command

import com.dfsek.terra.config.diagnostic.*
import net.kyori.adventure.text.minimessage.*
import org.bukkit.command.*

/**
 * The problems of the packs in the chat, as cards: what, where (click to copy), the lines around it, why and how to fix.
 * The console has the same text without colors ([PackProblem.plain]).
 */
internal object PackProblemsChat {

  private const val ERROR = "<#FF3B5C>"
  private const val WARNING = "<#FFD24A>"
  private const val GOOD = "<#A8FF60>"
  private const val TEXT = "<#C8C8C8>"
  private const val DIM = "<#6E6E6E>"

  /** After a reload: the first problems, and how to see the others. */
  private const val FIRST = 3

  fun summary(sender: CommandSender) {
    val problems = PackReports.problems()
    if (problems.isEmpty()) return
    problems.take(FIRST).forEachIndexed { index, problem -> card(sender, problem, index + 1, problems.size) }
    val left = problems.size - FIRST
    if (left > 0) sender.msg(" ${DIM}$left more. ${button("/packs errors ${FIRST + 1}", "See the next one", ERROR)}")
  }

  /** `/packs errors [number]` */
  fun show(sender: CommandSender, number: Int) {
    val problems = PackReports.problems()
    if (problems.isEmpty()) {
      sender.msg(" $GOOD<bold>No problems</bold> ${TEXT}in the packs since the last reload.")
      return
    }
    val index = number.coerceIn(1, problems.size)
    card(sender, problems[index - 1], index, problems.size)
    if (problems.size == 1) return
    val accent = accent(problems[index - 1])
    val previous = if (index > 1) button("/packs errors ${index - 1}", "« Previous", accent) else "$DIM« Previous"
    val next = if (index < problems.size) button("/packs errors ${index + 1}", "Next »", accent) else "${DIM}Next »"
    sender.msg(" $previous  $next")
  }

  private fun card(sender: CommandSender, problem: PackProblem, index: Int, total: Int) {
    val accent = accent(problem)
    val icon = if (problem.warning()) "<sprite:'minecraft:items':'item/yellow_dye'>" else "<sprite:'minecraft:items':'item/barrier'>"
    val kind = if (problem.warning()) "pack warning" else "pack error"

    sender.msg("")
    sender.msg(" $icon $accent<bold>${escape(problem.title())}</bold>")
    sender.msg(" $DIM${kind.smallFont()} • ${escape(problem.pack())} • $index/$total")

    problem.place()?.let { place ->
      val copy = "<hover:show_text:'${TEXT}Click to copy'><click:copy_to_clipboard:'${argument(place)}'>"
      sender.msg("")
      stat(sender, accent, "file", "$copy<white><u>${escape(problem.file())}</u></click></hover>")
      if (problem.line() > 0) stat(sender, accent, "line", "$copy<white>${problem.line()}</click></hover>")
    }

    if (problem.snippet().isNotEmpty()) {
      sender.msg("")
      val width = problem.snippet().last().number().toString().length
      for (line in problem.snippet()) {
        val number = line.number().toString().padStart(width, ' ')
        val text = escape(line.text())
        sender.msg(if (line.wrong()) " $accent➞ $number $accent| <white>$text" else " $DIM   $number | $text")
      }
    }

    section(sender, accent, "Why", problem.why())
    section(sender, accent, "How to fix", problem.fix())
    section(sender, accent, "Also at", problem.others())
    section(sender, accent, "Used by", problem.route().dropLast(1))
  }

  private fun section(sender: CommandSender, accent: String, title: String, lines: List<String>) {
    if (lines.isEmpty()) return
    sender.msg("")
    sender.msg(" $accent$title")
    for (line in lines) sender.msg(" $accent| $TEXT${escape(line)}")
  }

  private fun stat(sender: CommandSender, accent: String, key: String, value: String) =
    sender.msg(" $accent| <white>${key.smallFont()}: $value")

  private fun button(command: String, text: String, accent: String) =
    "<hover:show_text:'$TEXT$command'><click:run_command:'$command'>$accent<u>$text</u></click></hover>"

  private fun accent(problem: PackProblem) = if (problem.warning()) WARNING else ERROR

  /** File contents may look like tags or placeholders. */
  private fun escape(text: String): String = MiniMessage.miniMessage().escapeTags(text)

  private fun argument(text: String): String = text.replace("\\", "\\\\").replace("'", "\\'")
}
