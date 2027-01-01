import build.tasks.FatJar
import java.io.ByteArrayOutputStream

description = "Robocode Tank Royale command line (program name: robocode-tankroyale-cli)"

group = "dev.robocode.tankroyale"

base {
    archivesName = "robocode-tankroyale-cli"
}

plugins {
    java
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

val cliMainClass = "dev.robocode.tankroyale.cli.MainKt"

dependencies {
    implementation(project(":lib:common"))
    implementation(project(":lib:bot-project"))
    // The Battle Runner carries the server and the booter as jars, so the command line does too.
    implementation(project(":runner"))
    implementation(libs.kotlinx.serialization.json)
    // The core only, without the terminal library: a smaller program, and no native access warning from Java.
    implementation(libs.clikt.core)

    testImplementation(platform(testLibs.junit.bom))
    testImplementation(testLibs.bundles.junit)
    testImplementation(testLibs.assertj)
}

val fatJarName = "${base.archivesName.get()}-${project.version}.jar"

tasks {
    processResources {
        filesMatching("tankroyale-cli.properties") { expand("version" to project.version.toString()) }
    }

    // The web client, which the service hands out so that a running battle can be watched in a browser. It is put into
    // the folder the Kotlin compiler writes its classes to, and a compile from nothing empties that folder, so it runs after it.
    val copyWebClient by registering(Sync::class) {
        dependsOn(":web-ui:client:npmBuild", "compileKotlin")

        from(project(":web-ui:client").file("dist"))
        into(layout.buildDirectory.dir("classes/kotlin/main/web-client"))
    }

    classes {
        dependsOn(copyWebClient)
    }

    val fatJar by registering(FatJar::class) {
        dependsOn(classes, copyWebClient, ":runner:jar")
        destinationDirectory.set(layout.buildDirectory.dir("libs"))
        archiveFileName.set(fatJarName)
        title.set("Robocode Tank Royale Command Line")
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
    }

    val smokeTest by registering(Exec::class) {
        dependsOn(fatJar)
        group = "verification"
        description = "Smoke test the distributable JAR with --version"

        val answer = ByteArrayOutputStream()
        commandLine("java", "-jar", layout.buildDirectory.file("libs/$fatJarName").get().asFile.absolutePath, "--version")
        standardOutput = answer
        val expected = "robocode-tankroyale-cli ${project.version}"

        doLast {
            val said = answer.toString(Charsets.UTF_8).trim()
            if (said != expected) throw GradleException("The program said '$said' to --version, not '$expected'.")
            logger.lifecycle(said)
        }
    }

    val integrationTest by registering(Test::class) {
        description = "Runs the commands and the service as real processes, with a real server and real bots."
        group = "verification"

        testClassesDirs = sourceSets["test"].output.classesDirs
        classpath = sourceSets["test"].runtimeClasspath

        useJUnitPlatform {
            includeTags("integration")
        }

        dependsOn(fatJar, ":sample-bots:java:build")

        // Every test has a service, a server and bots of its own, so several run at the same time, but not more than
        // the computer has cores for: a bot that gets no time to connect fails its battle.
        systemProperty("junit.jupiter.execution.parallel.enabled", "true")
        systemProperty("junit.jupiter.execution.parallel.mode.default", "concurrent")
        systemProperty("junit.jupiter.execution.parallel.config.strategy", "fixed")
        systemProperty("junit.jupiter.execution.parallel.config.fixed.parallelism", (Runtime.getRuntime().availableProcessors() / 4).coerceIn(1, 4).toString())

        systemProperty("cli.jar", layout.buildDirectory.file("libs/$fatJarName").get().asFile.absolutePath)
        systemProperty("sampleBots.java.dir", project(":sample-bots:java").layout.buildDirectory.dir("archive").get().asFile.absolutePath)
    }
}
