import build.csproj.generateBotCsprojFile
import java.nio.file.Files.*
import java.nio.file.Path
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.concurrent.TimeUnit

description = "Robocode Tank Royale sample bots for C#"

plugins {
    base // for the clean and build task
}

tasks {
    val archiveDir = layout.buildDirectory.dir("archive")
    val archiveDirPath = archiveDir.get().asFile.toPath()
    val libDirPath = archiveDirPath.resolve("lib")

    fun Path.botName() = fileName.toString()

    // Shared helpers provided by parent sample-bots/build.gradle.kts
    @Suppress("UNCHECKED_CAST")
    val isBotProjectDir = rootProject.extra["isBotProjectDir"] as (Path) -> Boolean
    @Suppress("UNCHECKED_CAST")
    val copyBotFiles = rootProject.extra["copyBotFiles"] as (Path, Path) -> Unit

    fun hasBase(botDir: Path): Boolean {
        val botName = botDir.botName()
        val jsonPath = botDir.resolve("$botName.json")
        if (!exists(jsonPath)) return false
        val content = jsonPath.toFile().readText()
        return content.contains("\"base\"")
    }

    fun generateShellScript(): String = """
        #!/bin/sh
        if [ ! -d "bin/Release" ]; then
          dotnet build -c Release
        fi
        dotnet run -c Release --no-build
        """.trimIndent()

    fun generateBatchScript(): String = """
        if not exist bin\Release\ (
            dotnet build -c Release
        )
        dotnet run -c Release --no-build
        """.trimIndent()

    fun generateNuGetConfig(): String = """
        <?xml version="1.0" encoding="utf-8"?>
        <configuration>
          <packageSources>
            <add key="local-lib" value="../lib" />
            <add key="nuget.org" value="https://api.nuget.org/v3/index.json" protocolVersion="3" />
          </packageSources>
        </configuration>
        """.trimIndent()

    fun createScriptFile(projectDir: Path, botArchivePath: Path, fileExt: String, newLine: String) {
        val botName = projectDir.botName()
        val scriptContent = when (fileExt) {
            "sh" -> generateShellScript()
            "cmd" -> generateBatchScript()
            else -> throw IllegalArgumentException("Unsupported file extension: $fileExt")
        }

        val file = botArchivePath.resolve("$botName.$fileExt").toFile()
        file.writeText(scriptContent.replace("\n", newLine))
    }

    fun isTeam(botDir: Path): Boolean {
        val botName = botDir.botName()
        val jsonPath = botDir.resolve("$botName.json")
        if (!exists(jsonPath)) return false
        val content = jsonPath.toFile().readText()
        return content.contains("\"teamMembers\"")
    }

    fun prepareBotFiles() {
        list(project.projectDir.toPath()).forEach { botDir ->
            if (isDirectory(botDir) && isBotProjectDir(botDir)) {
                val botName = botDir.botName()
                val botArchivePath: Path = archiveDirPath.resolve(botName)

                mkdir(botArchivePath)
                copyBotFiles(botDir, botArchivePath)

                if (isTeam(botDir)) {
                    createScriptFile(botDir, botArchivePath, "cmd", "\r\n")
                    createScriptFile(botDir, botArchivePath, "sh", "\n")
                } else {
                    generateBotCsprojFile(botArchivePath.resolve("$botName.csproj"), botName, "${project.version}")

                    // Add NuGet.Config for scriptless bots to find local .nupkg
                    val configPath = botArchivePath.resolve("NuGet.Config")
                    configPath.toFile().writeText(generateNuGetConfig())
                }
            }
        }
    }

    fun copyNugetPackage() {
        val nupkgSourceDir = rootProject.projectDir.toPath().resolve("bot-api/dotnet/api/bin/Release")
        if (!exists(nupkgSourceDir)) {
            throw GradleException("NuGet package source directory not found: $nupkgSourceDir. Run ':bot-api:dotnet:build' first.")
        }
        
        mkdir(libDirPath)
        list(nupkgSourceDir).forEach { nupkgFile ->
            if (nupkgFile.toString().endsWith(".nupkg")) {
                copy(nupkgFile, libDirPath.resolve(nupkgFile.fileName), REPLACE_EXISTING)
            }
        }
    }

    val prepareArchive by registering {
        dependsOn(":bot-api:dotnet:build")
        doLast {
            prepareBotFiles()
            copyNugetPackage()
        }
    }

    named("build") {
        dependsOn(prepareArchive)
    }

    // The build only writes the files of the C# bots; users compile them when they start a bot. This task compiles and
    // plays them as users do, so that a bot that cannot be built or started is found before it is released.
    register("verifySampleBots") {
        group = "verification"
        description = "Builds the packaged C# sample bots with the new Bot API and plays one round with them."
        dependsOn(prepareArchive, ":runner:jar")

        val verifyDir = layout.buildDirectory.dir("verify").get().asFile
        val runnerJar = rootProject.file("runner/build/libs/robocode-tankroyale-runner-${project.version}.jar")
        val battle = rootProject.file("sample-bots/verify/PlaySampleBots.java")
        val java = File(System.getProperty("java.home"), "bin/java").path

        doLast {
            val botsDir = verifyDir.resolve("bots")
            val packagesDir = verifyDir.resolve("packages")

            // Start from the files that are packaged, without anything built earlier.
            delete(botsDir)
            copy {
                from(archiveDir)
                into(botsDir)
                exclude("*/bin", "*/obj")
            }
            // Take the Bot API from this build. A copy of the same version may be on nuget.org or in a package cache.
            delete(packagesDir.resolve("robocode.tankroyale.botapi"))
            verifyDir.resolve("NuGet.Config").writeText(
                """
                <?xml version="1.0" encoding="utf-8"?>
                <configuration>
                  <packageSourceMapping>
                    <packageSource key="local-lib"><package pattern="Robocode.TankRoyale.BotApi" /></packageSource>
                    <packageSource key="nuget.org"><package pattern="*" /></packageSource>
                  </packageSourceMapping>
                </configuration>
                """.trimIndent()
            )

            fun run(dir: File, log: File, minutes: Long, vararg command: String): Boolean {
                val process = ProcessBuilder(*command).directory(dir).redirectErrorStream(true).redirectOutput(log)
                    .apply { environment()["NUGET_PACKAGES"] = packagesDir.path }.start()
                if (process.waitFor(minutes, TimeUnit.MINUTES)) return process.exitValue() == 0
                process.descendants().forEach { it.destroyForcibly() }
                process.destroyForcibly()
                log.appendText("\nStopped after $minutes minutes.\n")
                return false
            }

            val botDirs = botsDir.listFiles { dir -> dir.resolve("${dir.name}.csproj").exists() }!!.sorted()
            if (botDirs.isEmpty()) throw GradleException("Found no C# sample bots to build in $botsDir")
            val failed = botDirs.filterNot { dir ->
                run(dir, verifyDir.resolve("${dir.name}.log"), 3, "dotnet", "build", "-c", "Release")
            }
            if (failed.isNotEmpty()) {
                failed.forEach { logger.error(verifyDir.resolve("${it.name}.log").readText()) }
                throw GradleException("These C# sample bots cannot be built: ${failed.joinToString { it.name }}")
            }

            // The booter builds a bot that a team has several copies of, so the team starts from files that are not built.
            delete(botsDir.resolve("MyFirstDroid/bin"), botsDir.resolve("MyFirstDroid/obj"))

            val battleLog = verifyDir.resolve("battle.log")
            val played = run(verifyDir, battleLog, 5, java, "-cp", runnerJar.path, battle.path, botsDir.path)
            logger.lifecycle(battleLog.readText())
            if (!played) throw GradleException("The C# sample bots were built, but could not play a round.")
        }
    }
}
