---
id: ARCH-001
type: architecture
status: draft
links: []
title: System Context Diagram
provenance: inferred
reversal-cost: low
---

# System Context Diagram

**Level:** C4 Model - Level 1 (System Context)

**DSL Source:** [Structurizr DSL](./structurizr-dsl/system-context.dsl)

## Architecture Diagram

![System Context Diagram](./images/system-context.svg)

---

## System Scope

**Robocode Tank Royale** is a real-time programming game platform where:
- Bot developers write code controlling virtual tanks
- Tanks battle autonomously in a 2D arena
- Server enforces game rules and physics
- GUI visualizes battles for spectators
- Cross-platform support (Windows, macOS, Linux)

### Core Capabilities

| Capability | Description                                   |
|-----------|-----------------------------------------------|
| **Bot Development** | Multi-language APIs for creating tank bots    |
| **Battle Orchestration** | Server manages game state, physics, and rules |
| **Real-Time Visualization** | GUI renders battles in real time |
| **Game Configuration** | Customizable rules, arenas, and bot selection |
| **Replay System** | Record and playback battles |
| **Game Support** | Multiple bots compete in rounds |

---

## Key Actors

### 1. **Bot Developer** 👨‍💻

**Role:** Develops the game logic for one to multiple bots that compete in battles

**Activities:**
- Write bot logic in Java, C#, Python, or TypeScript, or connect over WebSocket with a custom API.
- Test bot behavior locally
- Debug bot strategy and performance
- Participate in games and competitions

**Interaction:**
- Writes code using Bot API
- Runs bot which connects to a server via WebSocket
- Observes battle results in GUI

**Skill Level:** Beginner to advanced programmers

---

### 2. **Spectator** 👀

**Role:** Watches battles for entertainment or learning

**Activities:**
- View live battles in GUI
- Analyze bot strategies
- Learn from successful bots
- Enjoy battles as entertainment

**Interaction:**
- Uses GUI
- No code development required

---

### 3. **Battle Operator** ⚙️

**Role:** Configures and manages the game server

**Activities:**
- Start/stop game server
- Configure game rules (arena size, turn timeout, etc.)
- Select bots for battles
- Set up games
- Monitor server performance

**Interaction:**
- Command-line flags and config files
- GUI for battle setup
- Server logs for monitoring

---

## System Boundaries

### Inside Tank Royale System

**Server:**
- WebSocket listener for client connections
- Game loop running at 30 TPS per default (can be adjusted)
- Physics simulation (movement, collisions, bullets)
- Rule enforcement (energy, damage, death)
- Event broadcasting to clients

**GUI:**
- Java Swing-based desktop application
- Real-time battle visualization
- Battle configuration interface
- Replay viewer
- Bot selection and management

**Bot APIs:**
- Java API (bot-api/java)
- .NET API (bot-api/dotnet)
- Python API (bot-api/python)
- Consistent interface across languages
- WebSocket communication layer

### Outside the System

**Bots:**
- Custom code written by developers
- Uses Bot API libraries
- Executes independently (separate process)
- Connects to server at runtime

---

## Communication Patterns

| From | To | Protocol | Purpose |
|------|----|---------|---------|
| **Bot** → **Server** | WebSocket | JSON messages | Send bot intents (move, fire, etc.) |
| **Server** → **Bot** | WebSocket | JSON messages | Send tick events and game state |
| **GUI** → **Server** | WebSocket | JSON messages | Observe battle, send commands |
| **Server** → **GUI** | WebSocket | JSON messages | Stream game state updates |
| **Bot Developer** → **Bot** | - | Code | Implements bot logic |

---

## Technology Stack

| Component | Technology                |
|-----------|---------------------------|
| **Server** | Kotlin, JVM, Java 11+     |
| **GUI** | Kotlin, Java Swing |
| **Bot API (Java)** | Java 11+ |
| **Bot API (.NET)** | C#, targets `net8.0` |
| **Bot API (Python)** | Python 3.10+ |
| **Bot API (TypeScript)** | TypeScript 5+ for authoring, Node.js 22+ or event-driven `BaseBot` in a browser |
| **Protocol** | WebSocket, JSON |
| **Schema** | YAML (schema definitions) |

---

## Deployment Context

### Local Development

```mermaid
graph LR
    Bot1["Bot 1"]
    Bot2["Bot 2"]
    GUI["GUI"]
    Server["Server<br/>(localhost:7654)"]

    Bot1 -->|WebSocket| Server
    Bot2 -->|WebSocket| Server
    GUI -->|WebSocket| Server

    style Server fill:#1168bd,color:#fff
    style GUI fill:#438dd5,color:#fff
    style Bot1 fill:#85bbf0,color:#000
    style Bot2 fill:#85bbf0,color:#000
```

All components running on localhost (127.0.0.1) – ideal for development and testing.

### Remote Game

```mermaid
graph LR
    Bot1["Bot 1"]
    Bot2["Bot 2"]
    BotN["Bot N"]
    Spectator["Spectator<br/>(Observer)"]
    Server["Server<br/>(Cloud/LAN)"]

    Bot1 -->|WebSocket| Server
    Bot2 -->|WebSocket| Server
    BotN -->|WebSocket| Server
    Spectator -->|WebSocket| Server

    style Server fill:#1168bd,color:#fff
    style Spectator fill:#438dd5,color:#fff
    style Bot1 fill:#85bbf0,color:#000
    style Bot2 fill:#85bbf0,color:#000
    style BotN fill:#85bbf0,color:#000
```

Bots and observers can be on any machine with network access to the server-enabled distributed games.

---

## External Dependencies

### None (Self-Contained System)

Tank Royale is designed to be **zero-dependency** in terms of external services:
- ✅ No cloud services required
- ✅ No database (battles are ephemeral)
- ✅ No authentication service (optional secret-based auth)
- ✅ Runs fully offline (localhost)

This design choice ensures:
- No cloud account or external service required — all components run on localhost
- No operational complexity
- Privacy (no data leaves the local network)
- Game reliability (no internet required)

---

## Next Steps in Architecture

**Ready to dive deeper?**
- **[👉 Container View](./container.md)** — Explore internal components and their relationships
- **[👉 Server Component View](./server-components.md)** — Understand server internals
- **[👉 Bot API Component View](./bot-api-components.md)** — Learn bot API structure

---

## Related Documentation

- **[ADR-009: WebSocket Protocol](/docs/decisions/ADR-009-websocket-communication-protocol.md)** — Why WebSocket was chosen
- **[ADR-003: Cross-Platform Bot APIs](/docs/decisions/ADR-003-cross-platform-bot-api-strategy.md)** — Multi-language support strategy
- **[ADR-011: Real-Time Game Loop](/docs/decisions/ADR-011-realtime-game-loop-architecture.md)** — Real-time 30 TPS tick system
- **[Battle Lifecycle Flow](../models/flows/battle-lifecycle.md)** — How battles progress
- **[Bot Connection Flow](../models/flows/bot-connection.md)** — Bot connection sequence
