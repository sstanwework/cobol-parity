plugins {
    id("cobolparity.java-conventions")
    application
}

dependencies {
    implementation(project(":frontend"))
    implementation(project(":engine"))
    implementation(project(":oracle"))
}

application {
    applicationName = "cobol-parity"
    mainClass = "cobolparity.cli.Main"
}

// Paths given to `./gradlew :cli:run --args=...` are relative to the repository root.
tasks.named<JavaExec>("run") {
    workingDir = layout.settingsDirectory.asFile
}
