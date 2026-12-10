pluginManagement {
    repositories {
        google()
        // All current plugins are published in Google Maven or Maven Central.
        // Resolve directly rather than letting the Plugin Portal redirect to a rate-limited host.
        maven {
            name = "RuleteaCentral"
            url = uri(when (System.getenv("RULETEA_MAVEN_SOURCE")) {
                "gcs" -> "https://maven-central.storage-download.googleapis.com/maven2/"
                "gcs-eu" -> "https://maven-central-eu.storage-download.googleapis.com/maven2/"
                else -> "https://repo.maven.apache.org/maven2/"
            })
        }
    }
    resolutionStrategy {
        eachPlugin {
            when (requested.id.id) {
                "com.android.application" -> useModule("com.android.tools.build:gradle:${requested.version}")
                "org.jetbrains.kotlin.android", "org.jetbrains.kotlin.jvm" ->
                    useModule("org.jetbrains.kotlin:kotlin-gradle-plugin:${requested.version}")
                "org.jetbrains.kotlin.plugin.compose" ->
                    useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${requested.version}")
            }
        }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven {
            name = "RuleteaCentral"
            url = uri(when (System.getenv("RULETEA_MAVEN_SOURCE")) {
                "gcs" -> "https://maven-central.storage-download.googleapis.com/maven2/"
                "gcs-eu" -> "https://maven-central-eu.storage-download.googleapis.com/maven2/"
                else -> "https://repo.maven.apache.org/maven2/"
            })
        }
    }
}
rootProject.name = "Ruletea"
include(":app", ":core:engine")
