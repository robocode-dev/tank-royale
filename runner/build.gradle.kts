import build.docs.documentationOutputDirectory
import build.tasks.FatJar

description = "Robocode Tank Royale Battle Runner API"

val archiveTitle = "Robocode Tank Royale Battle Runner"
group = "dev.robocode.tankroyale"

base {
    archivesName = "robocode-tankroyale-runner"
}

val artifactBasePath = "${base.libsDirectory.get()}/${base.archivesName.get()}-${project.version}"
val fatJarPath = "$artifactBasePath.jar"

plugins {
    `java-library`
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.dokka)
    `maven-publish`
}

// The runner is pure Kotlin, so the `javadoc` task has no sources to read.
// Dokka generates the API reference published at /api/runner instead.
dokka {
    moduleName = archiveTitle
}

dependencies {
    api(project(":lib:client"))
    implementation(project(":lib:intent-diagnostics"))
    implementation(libs.kotlinx.serialization.json)

    testImplementation(platform(testLibs.junit.bom))
    testImplementation(testLibs.kotest.junit6)
    testImplementation(testLibs.bundles.junit)
    testImplementation(testLibs.assertj)
}

tasks {
    val copyBooterJar by registering(Copy::class) {
        dependsOn(":booter:r8ShrinkTask")

        duplicatesStrategy = DuplicatesStrategy.INCLUDE
        from(project(":booter").file("./build/libs"))
        into(file("./build/classes/kotlin/main"))
        include("robocode-tankroyale-booter-*.jar")
        exclude("*-javadoc.jar", "*-sources.jar", "*-all.jar")
        rename(".*", "robocode-tankroyale-booter.jar")
        outputs.file(file("./build/classes/kotlin/main/robocode-tankroyale-booter.jar"))
    }

    val copyServerJar by registering(Copy::class) {
        dependsOn(":server:r8ShrinkTask")

        duplicatesStrategy = DuplicatesStrategy.INCLUDE
        from(project(":server").file("./build/libs"))
        into(file("./build/classes/kotlin/main"))
        include("robocode-tankroyale-server-*.jar")
        exclude("*-javadoc.jar", "*-sources.jar", "*-all.jar")
        rename(".*", "robocode-tankroyale-server.jar")
        outputs.file(file("./build/classes/kotlin/main/robocode-tankroyale-server.jar"))
    }

    // The copies put files into the folder the compilers write their classes to, and a compile from nothing empties that
    // folder, so they run after it. Without this a build on a clean machine made a jar without them.
    listOf(copyBooterJar, copyServerJar).forEach { copy ->
        copy.configure { dependsOn("compileKotlin", "compileJava") }
    }

    val copyJars = register("copyJars") {
        dependsOn(copyBooterJar, copyServerJar)
        outputs.dir(file("./build/classes/kotlin/main"))
    }

    val fatJar by registering(FatJar::class) {
        dependsOn(classes, copyJars)

        inputs.files(copyJars)
        inputs.files(configurations.runtimeClasspath)

        destinationDirectory.set(layout.buildDirectory.dir("libs"))
        archiveFileName.set(fatJarPath)

        title.set(archiveTitle)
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
        description = "Runs integration tests that require a full build (embedded server, booter, sample bots)."
        group = "verification"

        testClassesDirs = sourceSets["test"].output.classesDirs
        classpath = sourceSets["test"].runtimeClasspath

        useJUnitPlatform {
            includeTags("integration")
            excludeTags("slow") // slow soak tests are run via :runner:slowIntegrationTest
        }
        failFast = true

        dependsOn(jar, ":sample-bots:java:build", ":sample-bots:csharp:build", ":bot-api:tests:build")

        systemProperty("sampleBots.java.dir", project(":sample-bots:java").layout.buildDirectory.dir("archive").get().asFile.absolutePath)
        systemProperty("sampleBots.csharp.dir", project(":sample-bots:csharp").layout.buildDirectory.dir("archive").get().asFile.absolutePath)
        systemProperty("testBots.java.dir", project(":bot-api:tests").layout.buildDirectory.dir("archive/java").get().asFile.absolutePath)
        systemProperty("testBots.csharp.dir", project(":bot-api:tests").layout.buildDirectory.dir("archive/csharp").get().asFile.absolutePath)
        systemProperty("testBots.typescript.dir", project(":bot-api:tests").layout.buildDirectory.dir("archive/typescript").get().asFile.absolutePath)
    }

    /**
     * Runs slow soak tests tagged with both "integration" and "slow".
     * These are excluded from the default :runner:integrationTest run because they take several minutes.
     *
     * Run explicitly: ./gradlew :runner:slowIntegrationTest
     */
    val slowIntegrationTest by registering(Test::class) {
        description = "Runs slow soak integration tests (multi-minute, excluded from normal CI)."
        group = "verification"

        testClassesDirs = sourceSets["test"].output.classesDirs
        classpath = sourceSets["test"].runtimeClasspath

        useJUnitPlatform {
            includeTags("integration & slow")
        }

        dependsOn(jar, ":sample-bots:java:build", ":sample-bots:csharp:build", ":bot-api:tests:build")

        systemProperty("sampleBots.java.dir", project(":sample-bots:java").layout.buildDirectory.dir("archive").get().asFile.absolutePath)
        systemProperty("sampleBots.csharp.dir", project(":sample-bots:csharp").layout.buildDirectory.dir("archive").get().asFile.absolutePath)
        systemProperty("testBots.java.dir", project(":bot-api:tests").layout.buildDirectory.dir("archive/java").get().asFile.absolutePath)
        systemProperty("testBots.csharp.dir", project(":bot-api:tests").layout.buildDirectory.dir("archive/csharp").get().asFile.absolutePath)
    }

    withType<AbstractPublishToMaven> {
        dependsOn(jar)
    }

    register<Copy>("copyRunnerApiDocs") {
        dependsOn(":cleanDocumentationOutput")

        onlyIf {
            gradle.startParameter.taskNames.any {
                it.contains("upload-docs") ||
                it == "copyRunnerApiDocs" ||
                it.endsWith(":copyRunnerApiDocs")
            }
        }

        val apiDocsDir = documentationOutputDirectory("api/runner")

        duplicatesStrategy = DuplicatesStrategy.FAIL

        // Copying from the task provider carries both its output directory and the task dependency
        from(named("dokkaGeneratePublicationHtml"))
        into(apiDocsDir)

        doFirst {
            delete(apiDocsDir)
            mkdir(apiDocsDir)
        }
    }

    // `withJavadocJar()` in the root build wires this jar to the `javadoc` task, which has no
    // sources in a pure-Kotlin module and would publish an empty jar. Package Dokka's HTML instead.
    val javadocJar = named<Jar>("javadocJar") {
        dependsOn("copyJars")
        from(named("dokkaGeneratePublicationHtml"))
    }
    val sourcesJar = named<Jar>("sourcesJar") { dependsOn("copyJars") }

    val copyRunnerJar by registering(Copy::class) {
        description = "Copies the runner fat JAR to examples/lib/ for source-file execution."
        group = "examples"

        dependsOn(fatJar)

        from(file(fatJarPath))
        into(file("examples/lib"))
        rename(".*", "robocode-tankroyale-runner.jar")
    }

    publishing {
        publications {
            named<MavenPublication>("maven") {
                artifact(file(fatJarPath)) {
                    builtBy(fatJar)
                }
                artifact(javadocJar)
                artifact(sourcesJar)

                pom.name.set(archiveTitle)
            }
        }
    }
}
