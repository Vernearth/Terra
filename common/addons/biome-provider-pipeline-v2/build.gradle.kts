version = version("1.0.1")

dependencies {
    testImplementation("org.slf4j", "slf4j-api", Versions.Libraries.slf4j)
    compileOnlyApi(project(":common:addons:manifest-addon-loader"))
}