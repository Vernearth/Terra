rootProject.name = "Terra"


fun includeImmediateChildren(dir: File, type: String) {
  dir.walkTopDown().maxDepth(1).forEach {
    if (!it.isDirectory || !File(it, "build.gradle.kts").exists()) return@forEach
    if (it.name == "generation-stage-feature") return@forEach
    val addonDir = it.relativeTo(file(".")).path.replace("/", ":").replace("\\", ":")
    logger.info("Including $type directory \"$addonDir\" as subproject.")
    include(addonDir)
  }
}

includeImmediateChildren(file("common/api"), "API")

includeImmediateChildren(file("common/implementation"), "implementation")

includeImmediateChildren(file("common/addons"), "addon")

includeImmediateChildren(file("platforms"), "platform")

//includeImmediateChildren(file("platforms/bukkit/nms"), "Bukkit NMS")

//include(":platforms:bukkit:common")

pluginManagement {
  repositories {
    gradlePluginPortal()
    maven("https://maven.architectury.dev/") {
      name = "Architectury Maven"
    }
  }
  plugins {
    kotlin("jvm") version "2.3.2.0"
  }
}
plugins {
  id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}

// settings.gradle.kts
val isCiServer = System.getenv().containsKey("CI")
// Cache build artifacts, so expensive operations do not need to be re-computed
buildCache {
  local {
    isEnabled = !isCiServer
  }
}
