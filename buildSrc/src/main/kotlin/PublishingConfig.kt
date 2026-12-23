import org.gradle.api.*
import org.gradle.api.publish.*
import org.gradle.api.publish.maven.*
import org.gradle.kotlin.dsl.*

fun Project.configurePublishing() {
  configure<PublishingExtension> {
    publications {
      create<MavenPublication>("mavenJava") {
        from(components["java"])
      }
    }

    repositories {
      val mavenUrl = "https://repo.codemc.io/repository/maven-releases/"
      //val mavenSnapshotUrl = "https://repo.codemc.io/repository/maven-snapshots/"

      maven(mavenUrl) {
        val mavenUsername: String? by project
        val mavenPassword: String? by project
        if (mavenUsername != null && mavenPassword != null) {
          credentials {
            username = mavenUsername
            password = mavenPassword
          }
        }
      }
    }
  }
}
