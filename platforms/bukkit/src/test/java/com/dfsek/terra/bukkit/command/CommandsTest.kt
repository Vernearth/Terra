package com.dfsek.terra.bukkit.command

import org.bukkit.command.CommandSender
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.lang.reflect.Proxy

class CommandsTest {
  private enum class Part { BASE, CARVING }

  private val told = ArrayList<String>()
  private val sender = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(CommandSender::class.java)) { _, method, args ->
    if (method.name == "sendRichMessage") told.add(args[0] as String)
    if (method.returnType == Boolean::class.javaPrimitiveType) args?.getOrNull(0) != "no" else null
  } as CommandSender

  private var ran = ""
  private val node = CommandNode("terra", null).apply {
    complex("expr") {
      registerArgument("part", Part::class, false)
      registerArgument("x", required = false)
      performs { ran = "${optionalEnum<Part>("part")} ${optionalString("x")} $arguments" }
    }
    complex("place") {
      registerArgument("structure", { _, _ -> listOf("HOUSE", "TOWER") }, true)
      performs { ran = string("structure") }
    }
    sub("regen") { ran = "regen ${optionalInt(0)}" }.apply { addSequentialArg("[radius]") { listOf("5", "10") } }
    sub("hidden", permission = "no") { ran = "hidden" }
    sub("mine", sender = Sender.PLAYER) { ran = "mine" }
  }

  private fun run(text: String): String {
    ran = ""
    node.run(sender, text.split(' '), "/terra")
    return ran
  }

  private fun complete(text: String) = node.complete(sender, text.split(' '))

  @Test
  fun arguments() {
    assertEquals("CARVING -20 [near]", run("expr --part carving near --x -20"))
    assertEquals("HOUSE", run("place -structure HOUSE"))
    assertEquals("regen 7", run("regen 7"))
  }

  @Test
  fun refusals() {
    for (wrong in listOf("place", "regen many", "expr -part roof", "hidden", "mine", "nothing")) {
      told.clear()
      assertEquals("", run(wrong), wrong)
      assertEquals(1, told.size, wrong)
    }
  }

  @Test
  fun suggestions() {
    assertEquals(listOf("expr", "place", "regen", "mine"), complete(""))
    assertEquals(listOf("-part", "-x"), complete("expr "))
    assertEquals(listOf("carving"), complete("expr -part ca"))
    assertEquals(listOf("TOWER"), complete("place -structure to"))
    assertEquals(listOf("5", "10"), complete("regen "))
  }
}
