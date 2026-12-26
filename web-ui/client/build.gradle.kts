import com.github.gradle.node.npm.task.NpmTask

description = "Robocode Tank Royale web client"

plugins {
    base
    alias(libs.plugins.node.gradle)
}

node {
    download = true
    version = "22.14.0"
    workDir = layout.projectDirectory.dir(".gradle/nodejs")
    npmWorkDir = layout.projectDirectory.dir(".gradle/npm")
    npmInstallCommand = "ci"
}

tasks {
    val npmBuild by registering(NpmTask::class) {
        dependsOn(npmInstall)
        args = listOf("run", "build")
        inputs.files("package.json", "tsconfig.json", "build.mjs")
        inputs.dir("src")
        inputs.dir("test")
        inputs.dir("texts")
        inputs.dir("../sounds")
        outputs.dir("dist")
    }

    val npmTest by registering(NpmTask::class) {
        dependsOn(npmInstall)
        group = "verification"
        args = listOf("test")
        inputs.files("package.json", "tsconfig.json")
        inputs.dir("src")
        inputs.dir("test")
        inputs.dir("texts")
        inputs.dir(rootProject.file("schema/schemas"))
        outputs.upToDateWhen { true }
    }

    assemble { dependsOn(npmBuild) }
    check { dependsOn(npmTest) }

    clean { delete("dist") }
}
