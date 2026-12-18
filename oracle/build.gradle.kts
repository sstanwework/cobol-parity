plugins {
    id("cobolparity.java-conventions")
}

dependencies {
    implementation(project(":frontend"))
    implementation(project(":engine"))
}

// Oracle tests mostly wait for a Linux process to start, and each one works in a directory of
// its own, so several can run at once.
tasks.test {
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
