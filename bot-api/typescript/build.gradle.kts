import build.docs.documentationOutputDirectory
import org.apache.tools.ant.filters.ReplaceTokens

plugins {
    base
    alias(libs.plugins.node.gradle)
}

node {
    download = true
    version = "22.14.0"
    workDir = layout.projectDirectory.dir(".gradle/nodejs")
    npmWorkDir = layout.projectDirectory.dir(".gradle/npm")
}

tasks {
    val prepareNpmjsReadme by registering(Copy::class) {
        filteringCharset = "UTF-8"
        from("npmjs-readme-template") {
            filter<ReplaceTokens>("tokens" to mapOf("VERSION" to version))
        }
        into(".")
        doNotTrackState("node-gradle binary files not regular files on Windows")
    }

    val syncVersion by registering {
        group = "build"
        description = "Synchronises package.json and src/version.ts version with gradle.properties"
        val pkgFile = file("package.json")
        val versionTsFile = file("src/version.ts")
        val newVersion = project.version.toString()
        inputs.property("version", newVersion)
        outputs.file(pkgFile)
        outputs.file(versionTsFile)
        doLast {
            val content = pkgFile.readText()
            val updated = content.replace(
                Regex(""""version":\s*"[^"]+""""),
                """"version": "$newVersion""""
            )
            pkgFile.writeText(updated)
            logger.lifecycle("Updated package.json version to $newVersion")

            val versionTsContent = versionTsFile.readText()
            val updatedVersionTs = versionTsContent.replace(
                Regex("""API_VERSION = "[^"]+""""),
                """API_VERSION = "$newVersion""""
            )
            versionTsFile.writeText(updatedVersionTs)
            logger.lifecycle("Updated src/version.ts version to $newVersion")
        }
    }

    npmInstall {
        dependsOn(syncVersion, prepareNpmjsReadme)
        inputs.file("package.json")
        outputs.dir("node_modules")
    }

    val npmBuild by registering(com.github.gradle.node.npm.task.NpmTask::class) {
        dependsOn(npmInstall, prepareNpmjsReadme)
        args = listOf("run", "build")
        inputs.dir("src")
        inputs.file("tsconfig.json")
        inputs.file("package.json")
        outputs.dir("dist")
    }

    val npmPack by registering(com.github.gradle.node.npm.task.NpmTask::class) {
        dependsOn(npmBuild, prepareNpmjsReadme)
        args = listOf("pack")
        inputs.dir("dist")
        inputs.file("package.json")
        outputs.files(fileTree(projectDir) { include("*.tgz") })
        doFirst {
            fileTree(projectDir) { include("*.tgz") }.forEach { it.delete() }
        }
    }

    register("npmPublish", com.github.gradle.node.npm.task.NpmTask::class) {
        dependsOn(npmBuild, prepareNpmjsReadme)
        val token = project.findProperty("npmjs-api-key") as String?
        args = listOf("publish", "--access", "public")
        inputs.dir("dist")
        inputs.file("package.json")
        doFirst {
            if (token.isNullOrBlank()) error("npmjs-api-key is not set in gradle.properties")
            file(".npmrc").writeText("//registry.npmjs.org/:_authToken=$token\n")
        }
        doLast {
            file(".npmrc").delete()
        }
    }

    named("clean") {
        doLast {
            fileTree(projectDir) { include("*.tgz") }.forEach { it.delete() }
        }
    }

    val npmTest by registering(com.github.gradle.node.npm.task.NpmTask::class) {
        dependsOn(npmInstall)
        mustRunAfter(npmPack)
        args = listOf("run", "test")
        inputs.dir("src")
        inputs.dir("test")
        inputs.dir("../tests/shared")
        inputs.file("tsconfig.json")
        inputs.file("package.json")
    }

    val generateTypescriptApiDocs by registering(com.github.gradle.node.npm.task.NpmTask::class) {
        dependsOn(npmInstall)
        // npmPack declares tarballs relative to the project directory.
        mustRunAfter(npmPack)
        args = listOf("run", "docs")
        inputs.dir("src")
        inputs.file("tsconfig.json")
        inputs.file("package.json")
        inputs.file("typedoc.json")
        inputs.file("package-lock.json")
        inputs.file("scripts/patch-typedoc.mjs")
        outputs.dir("build/docs/typedoc")

        onlyIf {
            gradle.startParameter.taskNames.any {
                it.contains("upload-docs") ||
                it == "generateTypescriptApiDocs" ||
                it.endsWith(":generateTypescriptApiDocs")
            }
        }
    }

    register<Copy>("copyTypescriptApiDocs") {
        dependsOn(generateTypescriptApiDocs, ":cleanDocumentationOutput")

        // Only copy docs when explicitly asked for via upload-docs task or this task itself
        onlyIf {
            gradle.startParameter.taskNames.any {
                it.contains("upload-docs") ||
                it == "copyTypescriptApiDocs" ||
                it.endsWith(":copyTypescriptApiDocs")
            }
        }

        val typescriptApiDir = documentationOutputDirectory("api/typescript")

        duplicatesStrategy = DuplicatesStrategy.FAIL

        from(layout.buildDirectory.dir("docs/typedoc"))
        into(typescriptApiDir)

        doFirst {
            // Clean target directory only when task actually runs
            delete(typescriptApiDir)
            mkdir(typescriptApiDir)
        }
    }

    named("build") {
        dependsOn(npmBuild)
    }

    val test by registering {
        dependsOn(npmTest)
    }

    named("check") {
        dependsOn(test)
    }

    // Make sure documentation tasks are not part of the build task
    afterEvaluate {
        tasks.named("build").configure {
            setDependsOn(dependsOn.filterNot {
                it.toString().contains("generateTypescriptApiDocs") || it.toString().contains("copyTypescriptApiDocs")
            })
        }
    }
}
