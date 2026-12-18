plugins {
    id("cobolparity.java-conventions")
}

dependencies {
    implementation(project(":frontend"))
    implementation(project(":engine"))
    implementation(project(":runtime"))
}

// Oracle tests mostly wait for a Linux process to start, and each one works in a directory of
// its own, so several can run at once.
tasks.test {
    // One test compares the rules in this document with the code that recognises them.
    inputs.file(layout.settingsDirectory.file("docs/semantics-notes.md"))
        .withPathSensitivity(PathSensitivity.NONE)
        .withPropertyName("semanticsNotes")
    systemProperty("junit.jupiter.execution.parallel.enabled", "true")
    systemProperty("junit.jupiter.execution.parallel.mode.default", "concurrent")
    systemProperty("junit.jupiter.execution.parallel.config.strategy", "fixed")
    systemProperty("junit.jupiter.execution.parallel.config.fixed.parallelism", "4")
}

// Tests and the command line both read the lock file from the class path.
tasks.processResources {
    from("oracle.lock") {
        into("cobolparity/oracle")
    }
}
