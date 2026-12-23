plugins {
  kotlin("jvm") version "2.4.0"
  //id("com.gradleup.shadow") version "9.0.0-beta9" apply false
}

versionProjects(":common:api", version("6.6.1"))
versionProjects(":common:implementation", version("6.6.1"))
versionProjects(":platforms", version("6.6.1"))


allprojects {
  apply(plugin = "org.jetbrains.kotlin.jvm")
  apply(plugin = "com.gradleup.shadow")

  group = "com.dfsek.terra"

  configureCompilation()
  configureDependencies()
  configurePublishing()

  tasks.withType<JavaCompile>().configureEach {
    options.isFork = true
    options.isIncremental = true
    options.release.set(21)
  }

  tasks.withType<Test>().configureEach {
    useJUnitPlatform()

    maxHeapSize = "2G"
    ignoreFailures = false
    failFast = true
    maxParallelForks = (Runtime.getRuntime().availableProcessors() - 1).takeIf { it > 0 } ?: 1

    reports.html.required.set(false)
    reports.junitXml.required.set(false)
  }

  tasks.withType<Copy>().configureEach {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
  }

  tasks.withType<Jar>().configureEach {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
  }

  repositories {
    mavenCentral()
    mavenLocal()
  }

  dependencies {
    compileOnly(kotlin("stdlib-jdk8"))
    compileOnly("it.unimi.dsi:fastutil:8.5.15") // the server brings it
    testImplementation("it.unimi.dsi:fastutil:8.5.15")
  }

  kotlin {
    jvmToolchain(21)
  }

}

afterEvaluate {
  forImmediateSubProjects(":platforms") {
    configureDistribution()
  }
  forSubProjects(":common:addons") {
    apply(plugin = "com.gradleup.shadow")

    tasks.named("build") {
      finalizedBy(tasks.named("shadowJar"))
    }

    dependencies {
      "compileOnly"(project(":common:api"))
      "testImplementation"(project(":common:api"))
    }
  }
}

