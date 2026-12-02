import build.tasks.FatJar
import java.io.ByteArrayOutputStream
import java.util.concurrent.Callable
import java.util.zip.ZipFile

description = "Robocode Tank Royale Rumble command line (program name: rumble)"

group = "dev.robocode.tankroyale"

base {
    archivesName = "robocode-tankroyale-rumble-cli"
}

plugins {
    java
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

val cliMainClass = "dev.robocode.tankroyale.rumble.cli.MainKt"

dependencies {
    implementation(project(":lib:common"))
    implementation(project(":lib:rumble"))
    implementation(project(":lib:look"))
    implementation(project(":lib:rumble-protocol"))
    implementation(project(":lib:bot-project"))
    implementation(libs.kotlinx.serialization.json)
    // The core only, without the terminal library: a smaller program, and no native access warning from Java.
    implementation(libs.clikt.core)

    testImplementation(platform(testLibs.junit.bom))
    testImplementation(testLibs.bundles.junit)
}

// The command line is the controller, so it carries the Rumble library. It never depends on the battle worker as a
// project: the worker's jar comes inside it as a resource, so none of the worker's classes are on this classpath.
val forbiddenProjects = setOf(":gui", ":runner", ":rumble")

val checkDependencyRules by tasks.registering {
    group = "verification"
    description = "Fails when the Rumble command line depends, directly or through another project, on a project it must not use."
    doLast {
        val violations = listOf(configurations.runtimeClasspath, configurations.compileClasspath)
            .flatMap { it.get().incoming.resolutionResult.allComponents }
            .mapNotNull { (it.id as? ProjectComponentIdentifier)?.projectPath }
            .filter { it in forbiddenProjects }
            .toSortedSet()
        check(violations.isEmpty()) {
            "The Rumble command line must not depend on ${violations.joinToString()}"
        }
    }
}

val fatJarName = "${base.archivesName.get()}-${project.version}.jar"

tasks {
    processResources {
        filesMatching("rumble-cli.properties") { expand("version" to project.version.toString()) }
    }

    // The battle worker, carried inside the command line as a jar resource next to the classes, the way the battle
    // runner carries the server and the booter.
    // Both copies put a file into the folder the Kotlin compiler writes its classes to, and a compile from nothing empties
    // that folder, so they run after it.
    val copyWorkerJar by registering(Copy::class) {
        dependsOn(":rumble:fatJar", "compileKotlin")
        from(project(":rumble").layout.buildDirectory.dir("libs")) {
            include("robocode-tankroyale-rumble-worker-*.jar")
            exclude("*-javadoc.jar", "*-sources.jar")
        }
        into(layout.buildDirectory.dir("classes/kotlin/main"))
        rename(".*", "robocode-tankroyale-rumble-worker.jar")
    }

    // The program's own Python Bot API, built with the engine, which a session installs for its Python bots, the way the
    // desktop program carries it for the Download bots screen.
    val copyBotApiPythonWhl by registering(Copy::class) {
        dependsOn(":bot-api:python:build-dist", "compileKotlin")
        // The wheel just built, which is the newest in the folder: the folder keeps the wheels of earlier versions, and the
        // file name carries the version as Python writes it (1.5.0-rc.1 becomes 1.5.0rc1), so it is found by its age.
        // It is looked up when the task runs. Gradle asks for the files while it plans the build too, and on a machine
        // that has not built the wheel yet there is none then, so the plan must not fail on a missing wheel.
        from(files(Callable {
            project(":bot-api:python").file("./dist").listFiles { file -> file.name.matches(Regex("robocode_tank_royale-.+-py3-none-any\\.whl")) }
                ?.maxByOrNull { it.lastModified() }
                ?.let { listOf(it) }
                ?: emptyList<File>()
        }))
        into(layout.buildDirectory.dir("classes/kotlin/main"))
        rename(".*", "robocode-tank-royale-bot-api-python.whl")
        doFirst {
            if (source.isEmpty) throw GradleException("The Python Bot API wheel was not built.")
        }
    }

    classes {
        dependsOn(copyWorkerJar, copyBotApiPythonWhl)
    }

    val fatJar by registering(FatJar::class) {
        dependsOn(classes, copyWorkerJar, copyBotApiPythonWhl)
        destinationDirectory.set(layout.buildDirectory.dir("libs"))
        archiveFileName.set(fatJarName)
        title.set("Robocode Tank Royale Rumble Command Line")
        mainClass.set(cliMainClass)
    }

    jar {
        enabled = false
        dependsOn(fatJar)
    }

    test {
        useJUnitPlatform {
            excludeTags("integration")
        }
        failFast = true

        systemProperty("repo.root", rootDir.absolutePath)
        // Runs one real session in the test Rumble with the saved sign-in, skipped unless asked for: -Drumble.live.send=true
        systemProperty("rumble.live.send", System.getProperty("rumble.live.send") ?: "false")
    }

    // The command line is useless without the files it carries, and --version alone does not notice one that is missing.
    val checkCarriedFiles by registering {
        dependsOn(fatJar)
        val jarFile = layout.buildDirectory.file("libs/$fatJarName")
        doLast {
            ZipFile(jarFile.get().asFile).use { zip ->
                listOf("robocode-tankroyale-rumble-worker.jar", "robocode-tank-royale-bot-api-python.whl").forEach {
                    if (zip.getEntry(it) == null) throw GradleException("The Rumble command line does not carry $it.")
                }
            }
        }
    }

    val smokeTest by registering(Exec::class) {
        dependsOn(checkCarriedFiles)
        dependsOn(fatJar)
        group = "verification"
        description = "Smoke test the distributable JAR with --version"

        val answer = ByteArrayOutputStream()
        commandLine("java", "-jar", layout.buildDirectory.file("libs/$fatJarName").get().asFile.absolutePath, "--version")
        standardOutput = answer
        val expected = "rumble ${project.version}"

        // The desktop program fetches this file and requires exactly this answer from it.
        doLast {
            val said = answer.toString(Charsets.UTF_8).trim()
            if (said != expected) throw GradleException("The program said '$said' to --version, not '$expected'.")
            logger.lifecycle(said)
        }
    }

    val integrationTest by registering(Test::class) {
        description = "Runs the command line and the battle worker as real processes."
        group = "verification"

        testClassesDirs = sourceSets["test"].output.classesDirs
        classpath = sourceSets["test"].runtimeClasspath

        useJUnitPlatform {
            includeTags("integration")
        }
        failFast = true

        dependsOn(fatJar, ":rumble:fatJar", ":sample-bots:java:build")

        systemProperty("rumble.cli.jar", layout.buildDirectory.file("libs/$fatJarName").get().asFile.absolutePath)
        systemProperty("rumble.worker.jar", project(":rumble").layout.buildDirectory.file("libs/robocode-tankroyale-rumble-worker-${project.version}.jar").get().asFile.absolutePath)
        systemProperty("sampleBots.java.dir", project(":sample-bots:java").layout.buildDirectory.dir("archive").get().asFile.absolutePath)
    }

    check {
        dependsOn(checkDependencyRules)
    }
}
