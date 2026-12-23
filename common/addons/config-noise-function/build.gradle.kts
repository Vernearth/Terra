version = version("1.2.0")

dependencies {
    compileOnlyApi(project(":common:addons:manifest-addon-loader"))
    api("io.github.vernearth", "paralithic", Versions.Libraries.paralithic)
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("passed", "failed") }
}
