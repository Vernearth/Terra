import org.gradle.api.*
import org.gradle.kotlin.dsl.*

fun Project.configureDependencies() {
  val testImplementation by configurations.getting
  val compileOnly by configurations.getting

  val api by configurations.getting
  val implementation by configurations.getting

  val shaded by configurations.creating

  @Suppress("UNUSED_VARIABLE") val shadedApi by configurations.creating {
    shaded.extendsFrom(this)
    api.extendsFrom(this)
  }

  @Suppress("UNUSED_VARIABLE") val shadedImplementation by configurations.creating {
    shaded.extendsFrom(this)
    implementation.extendsFrom(this)
  }

  repositories {
        // The fork of Paralithic: its own repository, published with ./gradlew publishToMavenLocal.
        mavenLocal { content { includeModule("io.github.vernearth", "paralithic") } }
    mavenCentral()
    gradlePluginPortal()
    maven("https://repo.codemc.org/repository/maven-public") {
      name = "CodeMC"
    }
    maven("https://repo.papermc.io/repository/maven-public/") {
      name = "PaperMC"
    }
    maven("https://jitpack.io") {
      name = "JitPack"
    }
    maven("https://s01.oss.sonatype.org/content/repositories/snapshots/") {
      name = "Sonatype Snapshots"
    }
    maven("https://repo.opencollab.dev/maven-releases/") {
      name = "OpenCollab Releases"
    }
    maven("https://repo.opencollab.dev/maven-snapshots/") {
      name = "OpenCollab Snapshots"
    }
    maven("https://storehouse.okaeri.eu/repository/maven-public/") {
      name = "Okaeri"
    }
    maven("https://repo.onarandombox.com/multiverse-releases") {
      name = "onarandombox"
    }
  }

  dependencies {
    testImplementation("org.junit.jupiter", "junit-jupiter-api", Versions.Libraries.Internal.junit)
    testImplementation("org.junit.jupiter", "junit-jupiter-engine", Versions.Libraries.Internal.junit)
    "testRuntimeOnly"("org.junit.platform", "junit-platform-launcher", "1.11.3") // Gradle 9 no longer brings it
    compileOnly("org.jetbrains", "annotations", Versions.Libraries.Internal.jetBrainsAnnotations)

    // The server has it
    compileOnly("it.unimi.dsi", "fastutil", Versions.Libraries.Internal.fastutil)
    testImplementation("it.unimi.dsi", "fastutil", Versions.Libraries.Internal.fastutil)

    compileOnly("com.google.guava", "guava", Versions.Libraries.Internal.guava)
    testImplementation("com.google.guava", "guava", Versions.Libraries.Internal.guava)
  }
}
