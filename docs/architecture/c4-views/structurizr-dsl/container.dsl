workspace "Robocode Tank Royale" {
    model {
        # External actors
        botDev = person "Bot Developer" "Develops bots in Java, Python, C#, or TypeScript" {
            tags "Person"
        }
        spectator = person "Spectator" "Watches battles live or replays" {
            tags "Person"
        }
        admin = person "Battle Operator" "Manages tournaments and configurations" {
            tags "Person"
        }
        # Main system
        tankRoyale = softwareSystem "Robocode Tank Royale" "Real-time tank battle arena" {
            # Containers (all independent artifacts published to Maven Central)
            server = container "Server" "Kotlin (JVM)" "Runs battles at 30 TPS, manages state, enforces rules. Independent CLI artifact."
            gui = container "GUI" "Kotlin + Java Swing" "Desktop application for visualizing battles. Can optionally embed Server, Booter, Recorder."
            web = container "Web client" "TypeScript + Three.js" "Shows live battles in 3D in the browser. Packed in the GUI."
            booter = container "Booter" "Kotlin (JVM)" "Boots up bots from local directories, manages bot processes. Independent CLI artifact."
            recorder = container "Recorder" "Kotlin (JVM)" "Records game events to ND-JSON files for playback. Independent CLI artifact."
            javaApi = container "Java Bot API" "Java library (JAR)" "Enables bot developers to write bots in Java"
            pythonApi = container "Python Bot API" "Python 3 package" "Enables bot developers to write bots in Python"
            dotnetApi = container ".NET Bot API" "C# (net8.0)" "Enables bot developers to write bots in C#"
            typescriptApi = container "TypeScript Bot API" "npm package" "Enables bot developers to write bots for Node.js or browsers"

            # Container relationships
            gui -> server "WebSocket" "Game state, control commands"
            gui -> web "HTTP on this computer" "Files, server address"
            web -> server "WebSocket" "Game events"
            gui -> booter "Optionally embeds" "For convenient local bot launching"
            gui -> recorder "Optionally embeds" "For convenient local recording"
            booter -> server "WebSocket" "Bot handshake on behalf of bots"
            recorder -> server "WebSocket" "Observes game events"
            javaApi -> server "WebSocket" "Bot handshake, intents"
            pythonApi -> server "WebSocket" "Bot handshake, intents"
            dotnetApi -> server "WebSocket" "Bot handshake, intents"
            typescriptApi -> server "WebSocket" "Bot handshake, intents"
        }
        # External systems
        fileSystem = softwareSystem "File System" "Local storage for replays, configs, bot directories"

        # Actor relationships
        botDev -> javaApi "Uses"
        botDev -> pythonApi "Uses"
        botDev -> dotnetApi "Uses"
        botDev -> typescriptApi "Uses"
        spectator -> gui "Watches battles"
        spectator -> web "Watches battles"
        admin -> gui "Configures tournaments"
        gui -> fileSystem "Read/Write" "Replays, configurations"
        recorder -> fileSystem "Write" "ND-JSON recordings"
        booter -> fileSystem "Read" "Bot directories"
    }
    views {
        container tankRoyale "TankRoyale-Container" "Robocode Tank Royale - Container Diagram" {
            include *
            autoLayout
        }
        styles {
            element "Person" {
                background #08427b
                color #ffffff
                shape Person
            }
            element "Software System" {
                background #1168bd
                color #ffffff
            }
            element "Container" {
                background #438dd5
                color #ffffff
            }
        }
    }
}
