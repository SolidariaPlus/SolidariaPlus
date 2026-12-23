rootProject.name = "solidariaplus"

// Google's copy of Maven Central goes first: Maven Central answers 429 to the shared runner
// addresses of GitHub. The other repositories cover what the copy does not have.
pluginManagement {
    includeBuild("build-logic")
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}

fun includeProjectsUnder(base: File, depth: Int) {
    val candidates = when (depth) {
        1 -> base.listFiles().orEmpty().filter { it.isDirectory }
        else -> base.listFiles().orEmpty().filter { it.isDirectory }
            .flatMap { it.listFiles().orEmpty().filter { d -> d.isDirectory } }
    }
    candidates
        .filter { File(it, "build.gradle.kts").isFile }
        .sortedBy { it.name }
        .forEach { dir ->
            include(":${dir.name}")
            project(":${dir.name}").projectDir = dir
        }
}

includeProjectsUnder(file("services"), depth = 2)
includeProjectsUnder(file("libs"), depth = 1)
