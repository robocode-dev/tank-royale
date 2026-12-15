plugins {
    application
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    implementation(project(path = ":gui", configuration = "developmentGui"))
    implementation(libs.clikt.core)
    implementation(libs.kotlinx.serialization.json)
}

application {
    mainClass.set("dev.robocode.tankroyale.gui.cli.MainKt")
}

tasks.named<JavaExec>("run") {
    standardInput = System.`in`
}
