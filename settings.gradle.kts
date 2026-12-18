pluginManagement {
    includeBuild("build-logic")
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
    }
}

rootProject.name = "cobol-parity"

include(
    "ir",
    "frontend",
    "runtime",
    "engine",
    "oracle",
    "jobs",
    "shadow",
    "cli",
)
