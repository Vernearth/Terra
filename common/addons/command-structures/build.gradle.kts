version = version("1.0.0")

dependencies {
  compileOnlyApi(project(":common:addons:manifest-addon-loader"))
  compileOnlyApi(project(":platforms:bukkit"))
  compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
}
