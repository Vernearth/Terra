package com.dfsek.terra.bukkit.command

import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import kotlin.reflect.KClass

/** Who may run a command. */
enum class Sender { ANY, PLAYER }

/** What to suggest for an argument. */
fun interface Completer {
  fun suggest(context: Context, lastWord: String): List<String>
}

val WorldCompleter = Completer { _, _ -> Bukkit.getWorlds().map { it.name } }
val NumberCompleter = Completer { _, _ -> listOf("0") }
val BooleanCompleter = Completer { _, _ -> listOf("true", "false") }

/** Ends a command with a message for who ran it. */
class CommandFailure(message: String) : RuntimeException(message, null, false, false)

/**
 * One use of a command. Arguments are read in two ways: by place ([arguments]), or by name, written `-name value` or
 * `--name value` anywhere.
 */
class Context(val sender: CommandSender, words: List<String>) {
  /** The arguments without a name, in order. */
  val arguments: List<String>
  private val named = HashMap<String, String>()

  init {
    val plain = ArrayList<String>()
    var i = 0
    while (i < words.size) {
      val name = argumentName(words[i])
      if (name != null) named[name] = words.getOrNull(++i) ?: "" else plain.add(words[i])
      i++
    }
    arguments = plain
  }

  val isPlayer get() = sender is Player
  val player: Player get() = sender as? Player ?: fail("<#FF3B5C>Only a player can do this.")

  fun msg(text: String) = sender.msg(text)
  fun fail(text: String): Nothing = throw CommandFailure(text)

  fun optionalString(name: String): String? = named[name.lowercase()]?.ifEmpty { null }
  fun optionalString(index: Int): String? = arguments.getOrNull(index)
  fun string(name: String): String = optionalString(name) ?: fail("<#FF3B5C>Missing argument: <white>-$name <value>")

  fun optionalInt(index: Int): Int? = optionalString(index)?.let { it.toIntOrNull() ?: fail("<#FF3B5C>Not a whole number: <white>${clean(it)}") }
  fun optionalLong(name: String): Long? = optionalString(name)?.let { it.toLongOrNull() ?: fail("<#FF3B5C>Not a whole number: <white>${clean(it)}") }

  inline fun <reified T : Enum<T>> optionalEnum(name: String): T? = optionalString(name)?.let { text ->
    enumValues<T>().firstOrNull { it.name.equals(text, true) } ?: fail("<#FF3B5C>Unknown $name. Use one of: <white>${enumValues<T>().joinToString { it.name.lowercase() }}")
  }
}

/** The name in `-name` or `--name`; null for anything else, negative numbers included. */
internal fun argumentName(word: String): String? =
  word.trimStart('-').takeIf { word.startsWith("-") && it.firstOrNull()?.isLetter() == true }?.lowercase()

/** What people type goes into messages without its tags. */
internal fun clean(text: String) = net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().escapeTags(text)

/** A command, or a part of one. */
class CommandNode internal constructor(val name: String, val permission: String?, private val who: Sender = Sender.ANY) {
  private class Argument(val name: String, val required: Boolean, val completer: Completer)

  private val children = LinkedHashMap<String, CommandNode>()
  private val named = LinkedHashMap<String, Argument>()
  private val sequential = ArrayList<Argument>()
  private var action: (Context.() -> Unit)? = null

  fun performs(action: Context.() -> Unit) {
    this.action = action
  }

  fun sub(name: String, usage: String = "", permission: String? = null, sender: Sender = Sender.ANY, action: Context.() -> Unit): CommandNode {
    val node = CommandNode(name, permission, sender)
    node.usage = usage
    node.performs(action)
    children[name] = node
    return node
  }

  fun complex(name: String, permission: String? = null, build: CommandNode.() -> Unit): CommandNode =
    CommandNode(name, permission).also { children[name] = it }.apply(build)

  private var usage = ""

  fun registerArgument(name: String, required: Boolean = true, suggest: (Context) -> List<String> = { emptyList() }) =
    registerArgument(name, { context, _ -> suggest(context) }, required)

  fun registerArgument(name: String, values: List<String>, required: Boolean) = registerArgument(name, { _, _ -> values }, required)

  fun registerArgument(name: String, type: KClass<out Enum<*>>, required: Boolean) =
    registerArgument(name, type.java.enumConstants.map { it.name.lowercase() }, required)

  fun registerArgumentWorld(name: String, required: Boolean) = registerArgument(name, WorldCompleter, required)

  fun registerArgument(name: String, completer: Completer, required: Boolean) {
    named[name.lowercase()] = Argument(name, required, completer)
  }

  fun addSequentialArg(name: String, vararg values: String) = addSequentialArg(name, { _, _ -> values.toList() })
  fun addSequentialArg(name: String, suggest: (Context) -> List<String>) = addSequentialArg(name, Completer { context, _ -> suggest(context) })
  fun addSequentialArg(name: String, completer: Completer) {
    sequential.add(Argument(name, name.startsWith("<"), completer))
  }

  internal fun allows(sender: CommandSender) = permission == null || sender.hasPermission(permission)

  internal fun run(sender: CommandSender, words: List<String>, path: String) {
    if (!allows(sender)) return sender.msg("<#FF3B5C>You don't have permission to do this.")
    val child = words.firstOrNull()?.let { children[it.lowercase()] }
    if (child != null) return child.run(sender, words.drop(1), "$path ${child.name}")
    if (who == Sender.PLAYER && sender !is Player) return sender.msg("<#FF3B5C>Only a player can do this.")
    val action = action ?: return sender.msg("<#C8C8C8>Usage: <white>${clean(help(path))}")
    val context = Context(sender, words)
    try {
      for (argument in named.values) if (argument.required) context.string(argument.name)
      if (context.arguments.size < sequential.count { it.required }) context.fail("<#C8C8C8>Usage: <white>${clean(help(path))}")
      context.action()
    } catch (failure: CommandFailure) {
      sender.msg(failure.message!!)
    }
  }

  private fun help(path: String) = buildString {
    append(path)
    if (children.isNotEmpty()) append(' ').append(children.keys.joinToString(" | "))
    if (usage.isNotEmpty()) append(' ').append(usage) else for (argument in sequential) append(' ').append(argument.name)
    for (argument in named.values) append(if (argument.required) " -${argument.name} <value>" else " [-${argument.name} <value>]")
  }

  internal fun complete(sender: CommandSender, words: List<String>): List<String> {
    if (!allows(sender)) return emptyList()
    if (words.size > 1) children[words[0].lowercase()]?.let { return it.complete(sender, words.drop(1)) }
    val last = words.last()
    val before = words.dropLast(1)
    val context = Context(sender, before)
    val waiting = before.lastOrNull()?.let(::argumentName)
    val found = when {
      waiting != null -> named[waiting]?.completer?.suggest(context, last).orEmpty()
      else -> buildList {
        if (before.isEmpty()) for (child in children.values) if (child.allows(sender)) add(child.name)
        sequential.getOrNull(context.arguments.size)?.let { addAll(it.completer.suggest(context, last)) }
        for (argument in named.values) if (before.none { argumentName(it) == argument.name.lowercase() }) add("-${argument.name}")
      }
    }
    return found.filter { it.contains(last, true) }
  }
}

/** Registers a command. Other names go after a `|`. */
fun ComplexCommand(names: String, permission: String, build: CommandNode.() -> Unit) {
  val all = names.split('|')
  val node = CommandNode(all[0], permission).apply(build)
  val command = object : org.bukkit.command.Command(all[0], "Terra", "/${all[0]}", all.drop(1)) {
    override fun execute(sender: CommandSender, label: String, args: Array<String>): Boolean {
      node.run(sender, args.toList(), "/$label")
      return true
    }

    override fun tabComplete(sender: CommandSender, alias: String, args: Array<String>): List<String> =
      try {
        node.complete(sender, args.toList())
      } catch (nothing: CommandFailure) {
        emptyList()
      }
  }
  command.permission = permission
  Bukkit.getCommandMap().register("terra", command)
}
