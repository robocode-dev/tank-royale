import build.tasks.FatJar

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

    val fatJar by registering(FatJar::class) {
        dependsOn(classes, ":runner:jar")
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

    val integrationTest by registering(Test::class) {
        description = "Runs the commands and the service as real processes, with a real server and real bots."
        group = "verification"

        testClassesDirs = sourceSets["test"].output.classesDirs
        classpath = sourceSets["test"].runtimeClasspath

        useJUnitPlatform {
            includeTags("integration")
        }

        dependsOn(fatJar, ":sample-bots:java:build")

        systemProperty("cli.jar", layout.buildDirectory.file("libs/$fatJarName").get().asFile.absolutePath)
        systemProperty("sampleBots.java.dir", project(":sample-bots:java").layout.buildDirectory.dir("archive").get().asFile.absolutePath)
    }
}
