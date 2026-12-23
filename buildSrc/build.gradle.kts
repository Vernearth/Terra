import io.papermc.paperweight.userdev.*

plugins {
  id("org.gradle.kotlin.kotlin-dsl") version "6.7.3"
  kotlin("jvm") version "2.4.0"
  id("io.papermc.paperweight.userdev") version "2.0.0-beta.21"
}

repositories {
  mavenLocal()
  mavenCentral()
  gradlePluginPortal()
  maven("https://repo.codemc.org/repository/maven-public") {
    name = "CodeMC"
  }
  maven("https://repo.papermc.io/repository/maven-public/") {
    name = "PaperMC"
  }
}

dependencies {
  implementation("net.kyori:adventure-text-serializer-ansi:4.25.0")
  paperweight {
    paperDevBundle("1.21.11-R0.1-SNAPSHOT")
  }
  implementation("com.gradleup.shadow", "shadow-gradle-plugin", "9.4.1")
  implementation("org.ow2.asm", "asm", "9.7")
  implementation("org.ow2.asm", "asm-tree", "9.7")
  implementation("com.dfsek.tectonic", "common", "4.2.1")
  implementation("org.yaml", "snakeyaml", "2.3")

  compileOnly(kotlin("stdlib-jdk8"))
}

paperweight {
  this.reobfArtifactConfiguration = ReobfArtifactConfiguration.MOJANG_PRODUCTION
}
