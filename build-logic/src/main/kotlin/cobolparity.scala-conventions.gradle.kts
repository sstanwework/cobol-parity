// Scala 3 modules: the Java conventions plus the Scala compiler, warnings as errors.

plugins {
    id("cobolparity.java-conventions")
    scala
}

val libs = the<VersionCatalogsExtension>().named("libs")

scala {
    scalaVersion = libs.findVersion("scala").get().requiredVersion
}

dependencies {
    // Java callers compile against case classes, whose supertypes live in the Scala library.
    api(libs.findLibrary("scala-library").get())
}

tasks.withType<ScalaCompile>().configureEach {
    scalaCompileOptions.additionalParameters = listOf("-Werror", "-deprecation", "-feature", "-unchecked")
}
