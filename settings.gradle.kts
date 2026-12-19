pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "WatchP"
include(":app")
include(":orologio")
include(":quadrante")
include(":quadrante2")
