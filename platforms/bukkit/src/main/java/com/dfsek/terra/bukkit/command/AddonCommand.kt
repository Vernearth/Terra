package com.dfsek.terra.bukkit.command

import com.dfsek.terra.api.*
import kotlin.jvm.optionals.*

/**
 * Command to list installed addons and their information.
 */
fun addonsCommand(platform: Platform) {
  ComplexCommand("addons", permission = "terra.addons") {
    registerArgument("addon", required = false) { platform.addons.stream().map { it.id }.toList() }
    performs {
      val addon = optionalString("addon")
      if (addon == null) {
        msg(buildString {
          append("<#F1194E>Installed addons:\n")
          platform.getAddons().forEach {
            append("<#2CEF51> - ").append(it.getID()).append('@').append(it.getVersion().formatted).append('\n')
          }
        })
      } else {
        val add = platform.addons.getByID(addon).getOrNull() ?: fail("No addon found with ID $addon")
        msg("<#2CEF51>Addon ${add.id}: ${add.version.formatted} @ ${add.dependencies.entries.joinToString { "${it.key}:${it.value.formatted}" }}")
      }
    }
  }
}
