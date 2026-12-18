// Settings shared by every JVM module: Java 21, warnings as errors, JUnit Platform.

plugins {
    `java-library`
}

val libs = the<VersionCatalogsExtension>().named("libs")

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

dependencies {
    testImplementation(platform(libs.findLibrary("junit-bom").get()))
    testImplementation(libs.findLibrary("junit-jupiter").get())
    testRuntimeOnly(libs.findLibrary("junit-platform-launcher").get())
}

// Tests tagged "oracle" need GnuCOBOL. -PskipOracle leaves them out; nothing else does.
val skipOracle = providers.gradleProperty("skipOracle").isPresent
val corpusDir = layout.settingsDirectory.dir("corpus")

tasks.withType<Test>().configureEach {
    useJUnitPlatform {
        if (skipOracle) {
            excludeTags("oracle")
        }
    }
    if (!skipOracle) {
        // Never reuse an old result: it says nothing about the GnuCOBOL installed now.
        doNotTrackState("Gradle cannot see changes to the GnuCOBOL installation")
    }
    // Tests read COBOL programs from corpus/; a change there must re-run them.
    inputs.files(fileTree(corpusDir))
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("corpus")
    systemProperty("cobolparity.corpus", corpusDir.asFile.absolutePath)
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
