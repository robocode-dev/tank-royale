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
    // The Rumble journeys build their catalog and the test session program from the library's own types, so the fixtures
    // follow the real formats.
    testImplementation(project(":lib:rumble"))
    testImplementation(project(":lib:bot-project"))
    testImplementation(project(":lib:common"))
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
    dependsOn(":sample-bots:java:build")
    inputs.files(guiCli)
    inputs.dir(rootProject.layout.projectDirectory.dir("sample-bots/java/build/archive"))
    inputs.property("failAboutAssertion", failAbout)
    outputs.dir(diagnostics)
    outputs.upToDateWhen { false }
    outputs.cacheIf { false }
    doFirst {
        systemProperty("guiCliClasspath", guiCli.asPath)
        systemProperty("sampleBotsArchive", rootProject.layout.projectDirectory.dir("sample-bots/java/build/archive").asFile.absolutePath)
        systemProperty("windowTestDiagnostics", diagnostics.get().asFile.absolutePath)
        systemProperty("failAboutAssertion", failAbout.get())
    }
}
