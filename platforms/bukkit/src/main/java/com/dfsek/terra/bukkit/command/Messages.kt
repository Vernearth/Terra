package com.dfsek.terra.bukkit.command

import org.bukkit.Bukkit
import org.bukkit.command.CommandSender

/** A message written in MiniMessage. */
fun CommandSender.msg(text: String) = sendRichMessage(text)

internal fun logInfo(text: String) = Bukkit.getLogger().info("[Terra] $text")

internal fun randomLong(): Long = java.util.concurrent.ThreadLocalRandom.current().nextLong()

private const val SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ"

/** The letters as small capitals. */
internal fun String.smallFont(): String = map { if (it.lowercaseChar() in 'a'..'z') SMALL[it.lowercaseChar() - 'a'] else it }.joinToString("")
