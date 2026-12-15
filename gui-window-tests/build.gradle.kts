plugins {
    alias(libs.plugins.kotlin.jvm)
}

val guiCli = configurations.create("guiCli") {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    add(guiCli.name, project(":gui-cli"))
    testImplementation(platform(testLibs.junit.bom))
    testImplementation(testLibs.junit.api)
    testRuntimeOnly(testLibs.junit.engine)
    testRuntimeOnly(testLibs.junit.platform.launcher)
    testImplementation(libs.kotlinx.serialization.json)
}

tasks.test {
    enabled = false
}

tasks.register<Test>("windowTest") {
    group = "verification"
    description = "Runs the desktop window tests on an available graphical display."
    val testSource = sourceSets.test.get()
    testClassesDirs = testSource.output.classesDirs
    classpath = testSource.runtimeClasspath
    useJUnitPlatform()

    val diagnostics = layout.buildDirectory.dir("window-test-diagnostics")
    val failAbout = providers.gradleProperty("failAboutAssertion").orElse("false")
    inputs.files(guiCli)
    inputs.property("failAboutAssertion", failAbout)
    outputs.dir(diagnostics)
    outputs.upToDateWhen { false }
    outputs.cacheIf { false }
    doFirst {
        systemProperty("guiCliClasspath", guiCli.asPath)
        systemProperty("windowTestDiagnostics", diagnostics.get().asFile.absolutePath)
        systemProperty("failAboutAssertion", failAbout.get())
    }
}
