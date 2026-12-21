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

// The same window tests run twice: against the development GUI that the GUI CLI starts, and against the final R8-shrunk
// GUI jar that is released. The smoke test of that jar only runs `--version`, which does not start the application, so
// only this second run shows that shrinking left a GUI that opens windows and runs a battle.
fun registerWindowTest(taskName: String, taskDescription: String, releasedGuiJar: Boolean) {
    tasks.register<Test>(taskName) {
        group = "verification"
        description = taskDescription
        val testSource = sourceSets.test.get()
        testClassesDirs = testSource.output.classesDirs
        classpath = testSource.runtimeClasspath
        useJUnitPlatform()

        val diagnostics = layout.buildDirectory.dir(
            if (releasedGuiJar) "window-test-diagnostics-release" else "window-test-diagnostics"
        )
        val failAbout = providers.gradleProperty("failAboutAssertion").orElse("false")
        val releasedJar = project(":gui").layout.buildDirectory.file("libs/robocode-tankroyale-gui-${rootProject.version}.jar")
        dependsOn(":sample-bots:java:build")
        if (releasedGuiJar) dependsOn(":gui:r8ShrinkTask")
        inputs.files(guiCli)
        inputs.dir(rootProject.layout.projectDirectory.dir("sample-bots/java/build/archive"))
        inputs.property("failAboutAssertion", failAbout)
        outputs.dir(diagnostics)
        outputs.upToDateWhen { false }
        outputs.cacheIf { false }
        doFirst {
            val entries = guiCli.files.map { it.absolutePath }
            val guiCliClasspath = if (releasedGuiJar) {
                val shrunk = releasedJar.get().asFile
                if (!shrunk.isFile) throw GradleException("The released GUI jar is missing: $shrunk")
                val developmentJar = Regex(".*robocode-tankroyale-gui-.*-all\\.jar")
                if (entries.none { developmentJar.matches(it) }) {
                    throw GradleException("The development GUI jar is not on the GUI CLI classpath, so the released GUI jar cannot replace it.")
                }
                entries.map { if (developmentJar.matches(it)) shrunk.absolutePath else it }
            } else {
                entries
            }
            logger.lifecycle("GUI under test: " + guiCliClasspath.first { it.contains("robocode-tankroyale-gui-") })
            systemProperty("guiCliClasspath", guiCliClasspath.joinToString(File.pathSeparator))
            systemProperty("sampleBotsArchive", rootProject.layout.projectDirectory.dir("sample-bots/java/build/archive").asFile.absolutePath)
            systemProperty("windowTestDiagnostics", diagnostics.get().asFile.absolutePath)
            systemProperty("failAboutAssertion", failAbout.get())
        }
    }
}

registerWindowTest("windowTest", "Runs the desktop window tests on an available graphical display.", releasedGuiJar = false)
registerWindowTest(
    "releaseWindowTest",
    "Runs the desktop window tests against the final R8-shrunk GUI jar that is released.",
    releasedGuiJar = true,
)
