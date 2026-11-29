pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }
rootProject.name = "Lasaqti"
include(":app", ":quran", ":minshawi", ":sindbad", ":abdulbasit", ":salem", ":ai-hub-android")
