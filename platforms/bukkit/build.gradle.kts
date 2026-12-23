import io.papermc.paperweight.userdev.*

plugins {
  id("xyz.jpenilla.run-paper") version Versions.Bukkit.runPaper
  kotlin("jvm") version "2.4.0"
  id("io.papermc.paperweight.userdev") version "2.0.0-beta.24"
}

repositories {
  maven("https://mvn.lumine.io/repository/maven-public/") // MythicMobs (compileOnly, optional at runtime)
}

dependencies {
  //shaded(project(":platforms:bukkit:common"))
  shaded("xyz.jpenilla", "reflection-remapper", Versions.Bukkit.reflectionRemapper)

  shadedImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
  compileOnly("io.lumine:Mythic-Dist:5.14.0")
  paperweight {
    paperDevBundle("26.3.build.277-stable")
  }
  shadedApi(project(":common:implementation:base"))
  compileOnly("org.mvplugins.multiverse.core", "multiverse-core", Versions.Bukkit.multiverse)
  shadedApi("io.papermc", "paperlib", Versions.Bukkit.paperLib)
  shadedApi("com.google.guava", "guava", Versions.Libraries.Internal.guava)
  shadedApi("org.incendo", "cloud-paper", Versions.Bukkit.cloud)
  shadedImplementation(kotlin("stdlib"))
  implementation("xyz.jpenilla", "reflection-remapper", Versions.Bukkit.reflectionRemapper)
  shadedApi("com.github.Querz", "NBT", Versions.Libraries.Internal.nbt)
}

// The server of 26.3 runs on Java 25, so this module is made for it.
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile>().configureEach {
  compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25)
  jvmTargetValidationMode.set(org.jetbrains.kotlin.gradle.dsl.jvm.JvmTargetValidationMode.ERROR)
}

// The Java of this module targets 25 as well (the server of 26.3 runs on 25): both halves of the module agree.
afterEvaluate {
  java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
  }
  tasks.withType<JavaCompile>().configureEach { options.release.set(25) }
  // The tests run on the Java the classes are made for.
  tasks.withType<Test>().configureEach {
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(25)) })
  }
}

// The Java sources read the Kotlin classes (Java 25 bytecode): compile them with JDK 25 as well.
// Gradle itself keeps running on JDK 21 (the buildSrc of this fork breaks on 25).
tasks.withType<JavaCompile>().configureEach {
  javaCompiler.set(javaToolchains.compilerFor { languageVersion.set(JavaLanguageVersion.of(25)) })
}

tasks {
  assemble {
    dependsOn(reobfJar)
  }
  shadowJar {
    archiveFileName.set("Terra.jar")
    System.getenv("PLUGIN_DESTINATION")?.let { destinationDirectory.set(file(it)) }

    relocate("kotlin.", "com.dfsek.terra.lib.kotlin.")
    relocate("kotlinx.", "com.dfsek.terra.lib.kotlinx.")
    relocate("io.papermc.lib", "com.dfsek.terra.lib.paperlib")
    relocate("com.google.common", "com.dfsek.terra.lib.google.common")
    relocate("org.apache.logging.slf4j", "com.dfsek.terra.lib.slf4j-over-log4j")

    exclude("org/slf4j/**")
    exclude("org/checkerframework/**")
    exclude("org/jetbrains/annotations/**")
    exclude("org/intellij/**")
    exclude("com/google/errorprone/**")
    exclude("com/google/j2objc/**")
    exclude("javax/**")
    exclude("org/jetbrains/kotlin/**")
  }
}

addonDir(project.file("./run/plugins/Terra/addons"), tasks.named("runServer").get())

paperweight {
  this.reobfArtifactConfiguration = ReobfArtifactConfiguration.MOJANG_PRODUCTION
  // Gradle runs on JDK 21, but the 26.x dev bundle needs Java 25 to set itself up.
  this.javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(25)) })
}

// The biome preview: the plugin without a server. See docs/biome-preview.md.
val preview: SourceSet by sourceSets.creating {
  compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
  runtimeClasspath += output + compileClasspath + sourceSets.main.get().runtimeClasspath
}

tasks.register("previewSetup") {
  description = "Compiles the biome preview and writes what tools/terra-preview needs to run it."
  dependsOn("previewClasses", "shadowJar")
  val classpath = preview.runtimeClasspath
  val jar = tasks.shadowJar.flatMap { it.archiveFile }
  val folder = layout.buildDirectory.dir("preview")
  doLast {
    val target = folder.get().asFile
    target.mkdirs()
    target.resolve("classpath.txt").writeText(classpath.files.filter { it.exists() }.joinToString(File.pathSeparator) { it.absolutePath.replace('\\', '/') })
    target.resolve("jar.txt").writeText(jar.get().asFile.absolutePath)
  }
}
