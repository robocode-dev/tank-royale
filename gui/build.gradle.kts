import java.time.Duration
import build.tasks.FatJar
import java.io.OutputStream
import java.util.zip.ZipFile

description = "Robocode Tank Royale GUI"

val archiveTitle = "Robocode Tank Royale GUI"
val packageName = "robocode-tank-royale-gui" // Used for installer filenames (lowercase with hyphens)
group = "dev.robocode.tankroyale"

val jarManifestMainClass = "dev.robocode.tankroyale.gui.GuiAppKt"

base {
    archivesName = "robocode-tankroyale-gui" // renames _all_ archive names
}

val artifactBasePath = "${base.libsDirectory.get()}/${base.archivesName.get()}-${project.version}"
val finalJar = "$artifactBasePath.jar" // Final artifact path
val intermediateJar = "$artifactBasePath-all.jar"


buildscript {
    dependencies {
        classpath(libs.r8)
    }
}

plugins {
    java
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    `maven-publish`
}

dependencies {
    implementation(project(":lib:client"))
    implementation(project(":lib:look"))
    implementation(project(":lib:rumble"))
    implementation(project(":lib:bot-project"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.flatlaf)
    implementation(libs.miglayout.swing)
    implementation(libs.jsvg)

    testImplementation(platform(testLibs.junit.bom))
    testImplementation(testLibs.kotest.junit6)
    testImplementation(testLibs.bundles.junit)
    testImplementation(libs.java.websocket) // the server in the tests of encrypted connections
}

// The desktop program calls the shared Rumble libraries in its own process and never depends on the Rumble command
// line or the battle worker, in its main code or its tests. The rule is checked on the dependency graph here and on
// the sources both here and by RumbleCliDependencyRulesTest in the command line's tests, which also proves that the
// rule reports a deliberate violation.
val forbiddenRumbleProjects = setOf(":rumble-cli", ":rumble")
val forbiddenRumblePackages = listOf("dev.robocode.tankroyale.rumble.cli.", "dev.robocode.tankroyale.rumble.worker.")

val checkRumbleDependencyRules by tasks.registering {
    group = "verification"
    description = "Fails when the desktop program depends, directly or through another project, on the Rumble command line or the battle worker, or names their packages."
    doLast {
        val violations = listOf(
            configurations.runtimeClasspath, configurations.compileClasspath,
            configurations.testRuntimeClasspath, configurations.testCompileClasspath,
        )
            .flatMap { it.get().incoming.resolutionResult.allComponents }
            .mapNotNull { (it.id as? ProjectComponentIdentifier)?.projectPath }
            .filter { it in forbiddenRumbleProjects }
            .toSortedSet()
        check(violations.isEmpty()) {
            "The desktop program must not depend on ${violations.joinToString()}"
        }
        val naming = fileTree("src") { include("**/*.kt", "**/*.java") }.files.filter { file ->
            val text = file.readText()
            forbiddenRumblePackages.any { text.contains(it) }
        }.map { it.relativeTo(projectDir).path }
        check(naming.isEmpty()) {
            "The desktop program must not use the Rumble command line or the battle worker: ${naming.joinToString()}"
        }
    }
}

tasks.named("check") {
    dependsOn(checkRumbleDependencyRules)
}

val developmentGui by configurations.creating {
    isCanBeConsumed = true
    isCanBeResolved = false
}

tasks {
    val copyBooterJar by registering(Copy::class) {
        dependsOn(":booter:r8ShrinkTask")

        duplicatesStrategy = DuplicatesStrategy.FAIL
        from(project(":booter").file("./build/libs"))
        into(file("./build/classes/kotlin/main"))
        include("robocode-tankroyale-booter-*.jar")
        exclude("*-javadoc.jar", "*-sources.jar", "*-all.jar")
        rename(".*", "robocode-tankroyale-booter.jar")
    }

    val copyServerJar by registering(Copy::class) {
        dependsOn(":server:r8ShrinkTask")

        duplicatesStrategy = DuplicatesStrategy.FAIL
        from(project(":server").file("./build/libs"))
        into(file("./build/classes/kotlin/main"))
        include("robocode-tankroyale-server-*.jar")
        exclude("*-javadoc.jar", "*-sources.jar", "*-all.jar")
        rename(".*", "robocode-tankroyale-server.jar")
    }

    val copyRecorderJar by registering(Copy::class) {
        dependsOn(":recorder:r8ShrinkTask")

        duplicatesStrategy = DuplicatesStrategy.FAIL
        from(project(":recorder").file("./build/libs"))
        into(file("./build/classes/kotlin/main"))
        include("robocode-tankroyale-recorder-*.jar")
        exclude("*-javadoc.jar", "*-sources.jar", "*-all.jar")
        rename(".*", "robocode-tankroyale-recorder.jar")
    }

    val copyBotApiJavaJar by registering(Copy::class) {
        dependsOn(":bot-api:java:shadowJar")

        duplicatesStrategy = DuplicatesStrategy.INCLUDE
        from(project(":bot-api:java").file("./build/libs"))
        into(file("./build/classes/kotlin/main"))
        include("robocode-tankroyale-bot-api-*.jar")
        exclude("*-javadoc.jar", "*-sources.jar", "*-all.jar")
        rename(".*", "robocode-tankroyale-bot-api-java.jar")
    }

    val copyBotApiDotnetNupkg by registering(Copy::class) {
        dependsOn(":bot-api:dotnet:build")

        duplicatesStrategy = DuplicatesStrategy.INCLUDE
        from(project(":bot-api:dotnet").file("./api/bin/Release"))
        into(file("./build/classes/kotlin/main"))
        include("Robocode.TankRoyale.BotApi.*.nupkg")
        rename(".*", "Robocode.TankRoyale.BotApi.nupkg")
    }

    val copyBotApiPythonWhl by registering(Copy::class) {
        dependsOn(":bot-api:python:build-dist")

        duplicatesStrategy = DuplicatesStrategy.INCLUDE
        from(project(":bot-api:python").file("./dist"))
        into(file("./build/classes/kotlin/main"))
        include("robocode_tank_royale-*-py3-none-any.whl")
        rename(".*", "robocode-tank-royale-bot-api-python.whl")
    }

    val copyBotApiTypescriptTgz by registering(Copy::class) {
        dependsOn(":bot-api:typescript:npmPack")

        duplicatesStrategy = DuplicatesStrategy.INCLUDE
        from(project(":bot-api:typescript").projectDir)
        into(file("./build/classes/kotlin/main"))
        include("robocode.dev-tank-royale-bot-api-*.tgz")
        rename(".*", "robocode-tank-royale-bot-api-typescript.tgz")
    }

    val copyWebClient by registering(Sync::class) {
        dependsOn(":web-ui:client:npmBuild")

        from(project(":web-ui:client").file("dist"))
        into(file("./build/classes/kotlin/main/web-client"))
    }

    // The copies put files into the folder the compilers write their classes to, and a compile from nothing empties that
    // folder, so they run after it. Without this a build on a clean machine made a jar without them.
    listOf(copyBooterJar, copyServerJar, copyRecorderJar, copyBotApiJavaJar, copyBotApiDotnetNupkg, copyBotApiPythonWhl, copyBotApiTypescriptTgz, copyWebClient).forEach { copy ->
        copy.configure { dependsOn("compileKotlin", "compileJava") }
    }

    val copyJars = register("copyJars") {
        dependsOn(
            copyBooterJar, copyServerJar, copyRecorderJar,
            copyBotApiJavaJar, copyBotApiDotnetNupkg, copyBotApiPythonWhl, copyBotApiTypescriptTgz, copyWebClient
        )

        // Make copyJars properly declare its outputs
        outputs.dir(file("./build/classes/kotlin/main"))
    }

    val fatJar by registering(FatJar::class) {
        dependsOn(classes, copyJars)

        inputs.files(copyJars)
        inputs.files(configurations.runtimeClasspath)

        // Ensure the fat jar goes to the libs directory
        destinationDirectory.set(layout.buildDirectory.dir("libs"))
        archiveFileName.set("$artifactBasePath-all.jar")

        title.set(archiveTitle)
        mainClass.set(jarManifestMainClass)
    }
    artifacts.add(developmentGui.name, fatJar)

    val r8ShrinkTask by registering(JavaExec::class) { // R8 shrinking task (kept name for compatibility)
        dependsOn(fatJar)

        doFirst {
            if (!file(intermediateJar).exists()) {
                logger.error("Intermediate JAR not found at expected location: $intermediateJar")
                throw GradleException("Cannot proceed with R8. Ensure the 'jar' task successfully creates $intermediateJar.")
            }
            logger.lifecycle("Found intermediate JAR: $intermediateJar. Proceeding with R8.")
        }

        mainClass.set("com.android.tools.r8.R8")
        classpath = buildscript.configurations["classpath"]
        standardOutput = OutputStream.nullOutputStream() // suppress R8 info/diagnostic noise; errors surfaced via exit code

        args = listOf(
            "--release",
            "--classfile",
            "--lib", System.getProperty("java.home"),
            "--output", finalJar,
            "--pg-conf", file("r8-rules.pro").absolutePath,
            intermediateJar
        )

        doLast {
            if (!file(finalJar).exists()) {
                logger.error("R8 task completed, but final JAR is missing: $finalJar")
                throw GradleException("R8 did not produce the expected output.")
            }
            logger.lifecycle("R8 task completed successfully. Final JAR available at: $finalJar")
        }
    }

    register("runJar", JavaExec::class) {
        dependsOn(r8ShrinkTask)
        classpath = files(finalJar)
    }

    val smokeTest by registering(Exec::class) {
        dependsOn(r8ShrinkTask)
        group = "verification"
        description = "Smoke test the distributable JAR with --version"

        commandLine("java", "-jar", finalJar, "--version")

        doFirst {
            if (!file(finalJar).exists()) {
                throw GradleException("Final JAR not found at: $finalJar")
            }
            // --version does not notice a file the program carries and needs later, such as the booter.
            ZipFile(file(finalJar)).use { zip ->
                listOf(
                    "robocode-tankroyale-booter.jar", "robocode-tankroyale-server.jar", "robocode-tankroyale-recorder.jar",
                    "robocode-tankroyale-bot-api-java.jar", "Robocode.TankRoyale.BotApi.nupkg",
                    "robocode-tank-royale-bot-api-python.whl", "robocode-tank-royale-bot-api-typescript.tgz",
                    "web-client/index.html", "web-client/app.js",
                ).forEach { if (zip.getEntry(it) == null) throw GradleException("The GUI jar does not carry $it.") }

                val sounds = listOf("gunshot", "bullet_hit", "bullets_collision", "wall_collision", "bots_collision", "death")
                    .map { "web-client/sounds/$it.wav" }
                val carried = zip.entries().toList().map { it.name }.filter { Regex(".*\\.(wav|mp3)").matches(it) }
                if (carried.sorted() != sounds.sorted()) {
                    throw GradleException("The GUI jar must carry each sound once, and has $carried.")
                }
            }
        }
    }

    jar {
        enabled = false
        dependsOn(r8ShrinkTask)
    }

    withType<JavaExec>().configureEach {
        if (name != "r8ShrinkTask") {
            jvmArgs("--enable-native-access=ALL-UNNAMED")
        }
    }

    test {
        dependsOn(copyJars) // some tests start a server
        timeout = Duration.ofMinutes(3) // they take about one, so a test that hangs is stopped early
        useJUnitPlatform()
        // The tests get a user data folder of their own, so they never read or change the settings of the person who runs them.
        val userData = layout.buildDirectory.dir("test-user-data").get().asFile
        doFirst { userData.deleteRecursively() }
        listOf("LOCALAPPDATA", "XDG_CONFIG_HOME").forEach { environment(it, userData.path) }
        systemProperty("user.home", userData.path)
    }

    withType<AbstractPublishToMaven> {
        dependsOn(jar)
    }

    javadoc {
        dependsOn("copyJars")
    }

    val javadocJar = named<Jar>("javadocJar") {
        dependsOn("copyJars")
    }
    val sourcesJar = named<Jar>("sourcesJar") {
        dependsOn("copyJars")
    }

    // Configure the maven publication to use the R8 jar as the main artifact
    publishing {
        publications {
            named<MavenPublication>("maven") {
                artifact(file(finalJar)) {
                    builtBy(r8ShrinkTask)
                }
                artifact(javadocJar) // required at Sonatype
                artifact(sourcesJar)

                // Override the name in the POM with the archiveTitle variable
                pom.name.set(archiveTitle)
            }
        }
    }

    // Opt-in to centralized jpackage tasks (configured in root build.gradle.kts)
    extra["useJpackage"] = true
    extra["jpackageAppName"] = archiveTitle
    extra["jpackagePackageName"] = packageName // For consistent installer filenames
    extra["jpackageMainJar"] = finalJar
    extra["jpackageMainClass"] = jarManifestMainClass
    extra["jpackageDependsOn"] = "r8ShrinkTask"
}
