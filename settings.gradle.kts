rootProject.name = "Robocode Tank Royale"


// Lib
include("lib:common")
include("lib:look")
include("lib:client")
include("lib:intent-diagnostics")
include("lib:rumble")
include("lib:bot-project")
include("lib:rumble-protocol")

// Rumble battle worker
include("rumble")
include("rumble-cli")

// Booter
include("booter")

// Server
include("server")

// Recorder
include("recorder")

// GUI
include("gui")
include("gui-cli")
include("gui-window-tests")

// Bettle Runner
include("runner")

// Command line
include("cli")

// Bot API
include("bot-api:java")
include("bot-api:dotnet")
include("bot-api:dotnet:schema")
include("bot-api:python")
include("bot-api:typescript")

// Bot API test bots (instrumented bots used by runner integration tests)
include("bot-api:tests")

// Sample Bots archives
include("sample-bots:java")
include("sample-bots:csharp")
include("sample-bots:python")
include("sample-bots:typescript")

// Web client
include("web-ui:client")

// Docs
include("web")

// Check dependencies with this command: gradlew dependencyUpdates
dependencyResolutionManagement {
    versionCatalogs {
        create("testLibs") {
            from(files("gradle/test-libs.versions.toml"))
        }
    }
}

// Disable parallel execution if the dependencyUpdates task is being run (it doesn't support parallel builds)
if (gradle.startParameter.taskNames.any { it.contains("dependencyUpdates") }) {
    gradle.startParameter.isParallelProjectExecutionEnabled = false
}
