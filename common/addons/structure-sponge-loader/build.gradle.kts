plugins {
  kotlin("jvm") version "2.4.0"
}

version = version("1.0.0")

dependencies {
  api("commons-io", "commons-io", Versions.Libraries.Internal.apacheIO)
  api("com.github.Querz", "NBT", Versions.Libraries.Internal.nbt)
  compileOnlyApi(project(":common:addons:manifest-addon-loader"))
  compileOnly(kotlin("stdlib-jdk8"))
}

