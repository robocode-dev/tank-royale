---
id: ARCH-009
type: architecture
status: draft
links: [CAP-006]
title: Battle Lifecycle Flow
provenance: inferred
reversal-cost: low
---

# Battle Lifecycle Flow

This flow describes the complete journey of a battle from creation through completion.

## Overview

A battle progresses through four distinct phases:

```mermaid
stateDiagram-v2
    [*] --> WAIT_FOR_PARTICIPANTS: Battle created
    WAIT_FOR_PARTICIPANTS --> WAIT_FOR_READY: All bots connected
    WAIT_FOR_READY --> GAME_RUNNING: start-game command
    GAME_RUNNING --> GAME_PAUSED: pause-game / debug-mode turn complete
    GAME_PAUSED --> GAME_RUNNING: resume-game
    GAME_PAUSED --> GAME_RUNNING: next-turn (one step, then re-pauses)
    GAME_RUNNING --> GAME_ENDED: Victory or max turns
    GAME_PAUSED --> GAME_ENDED: stop-game
    GAME_ENDED --> [*]: Cleanup

    note right of GAME_RUNNING
        30 TPS turn loop
        ~33ms per turn
    end note

    note right of GAME_PAUSED
        pauseCause: PAUSED | DEBUG | BREAKPOINT
        PAUSED: manual pause-game
        DEBUG: debug mode step complete
        BREAKPOINT: waiting for bot with breakpoint
    end note
```

---

## Phase 1: WAIT_FOR_PARTICIPANTS

**Duration:** Variable (seconds to minutes) **Goal:** Collect all bots that will participate in battle

### Sequence Diagram

```mermaid
sequenceDiagram
    participant Bot1
    participant Bot2
    participant Server
    participant GUI

    Bot1->>Server: WebSocket connect
    Server->>Bot1: server-handshake {sessionId}
    Bot1->>Server: bot-handshake {sessionId, name, version}

    Note over Server: Validate bot credentials

    Server->>GUI: bot-list-update (Bot1 joined)
    GUI-->>GUI: Display Bot1 in lobby

    Bot2->>Server: WebSocket connect
    Server->>Bot2: server-handshake {sessionId}
    Bot2->>Server: bot-handshake {sessionId, name, version}

    Server->>GUI: bot-list-update (Bot2 joined)
    GUI-->>GUI: Display Bot2 in lobby

    Note over Server: Waiting for more bots...<br/>or controller starts game
```

### Key Steps

1. **Bot Connects**
   - Bot initiates WebSocket connection
   - Server accepts connection

2. **Server Handshake**
   ```json
   {
     "type": "server-handshake",
     "sessionId": "uuid-session-123"
   }
   ```

3. **Bot Handshake**
   ```json
   {
     "type": "bot-handshake",
     "sessionId": "uuid-session-123",
     "name": "MyBot",
     "version": "1.0",
     "authors": ["John Doe"],
     "secret": "optional-secret-token",
     "gameTypes": ["1v1", "melee", "team"]
   }
   ```

4. **Server Validation**
   - Check sessionId matches
   - Verify optional secret
   - Validate bot name/version format
   - Add bot to available bots list

5. **Lobby Update**
   - Server sends `bot-list-update` to GUI
   - GUI displays available bots for battle selection

### Exit Condition

Move to **WAIT_FOR_READY** when:
- Minimum bots available (typically 2)
- Controller sends `start-game` command

---

## Phase 2: WAIT_FOR_READY

**Duration:** Very short (seconds) **Goal:** Notify selected bots that battle is starting

### Sequence Diagram

```mermaid
sequenceDiagram
    participant Controller
    participant Server
    participant Bot1
    participant Bot2
    participant Observer

    Controller->>Server: start-game {selectedBotIds, arenaSettings, gameSettings}

    Note over Server: Transition to WAIT_FOR_READY<br/>Select bots, initialize battle state

    Server->>Bot1: game-started-event-for-bot {myId, teammateIds, botNames, gameSetup}
    Server->>Bot2: game-started-event-for-bot {myId, teammateIds, botNames, gameSetup}
    Server->>Observer: game-started-event-for-observer {battleId, arena, bots}

    Bot1->>Bot1: Fire onGameStarted handler
    Bot2->>Bot2: Fire onGameStarted handler

    Note over Bot1,Bot2: onGameStarted fires BEFORE<br/>bot-ready is sent (fix: https://github.com/robocode-dev/tank-royale/issues/202)<br/>Ensures user init runs first

    Bot1->>Server: bot-ready
    Bot2->>Server: bot-ready

    Note over Server: All bots ready<br/>Transition to GAME_RUNNING
```

### Key Steps

1. **Start Game Command**
   ```json
   {
     "type": "start-game",
     "selectedBotIds": ["uuid-bot-1", "uuid-bot-2"],
     "arenaSettings": {
       "width": 800,
       "height": 600
     },
     "gameSettings": {
       "maxTurns": 10000,
       "turnTimeout": 30,
       "tps": 30
     }
   }
   ```

2. **Game Started Event (to Bot)**
   ```json
   {
     "type": "game-started-event-for-bot",
     "myId": 12,
     "teammateIds": [15],
     "botNames": [
       {"botId": 12, "name": "legacy.TeamRobot 1.2 (1)"},
       {"botId": 15, "name": "legacy.Droid 1.2"}
     ],
     "gameSetup": {"gameType": "classic", "arenaWidth": 800, "arenaHeight": 600}
   }
   ```

   `botNames` is optional for compatibility with older servers. When present, it includes only the bot itself and its teammates. Duplicate names receive suffixes across the selected roster in `start-game.botAddresses` order; numeric bot IDs remain transport identifiers.

3. **Game Started Event (to Observer)**
   ```json
   {
     "type": "game-started-event-for-observer",
     "battleId": "uuid-battle-123",
     "bots": [
       {"id": "uuid-bot-1", "name": "Bot1"},
       {"id": "uuid-bot-2", "name": "Bot2"}
     ],
     "arena": {"width": 800, "height": 600}
   }
   ```

4. **Bot Initialization**
   - Bot receives game-started-event
   - Fires `onGameStarted` user handler (strategy init, state setup, etc.)
   - **`onGameStarted` runs BEFORE `bot-ready` is sent** — ensures user initialization completes first (fix for issue [#202](https://github.com/robocode-dev/tank-royale/issues/202))

5. **Bot Ready Notification**
   ```json
   {
     "type": "bot-ready",
     "battleId": "uuid-battle-123"
   }
   ```

6. **Server Waits for All Ready**
   - Collects bot-ready from all bots
   - Timeout if any bot doesn't respond
   - Once all ready: transition to GAME_RUNNING

### Exit Condition

Move to **GAME_RUNNING** when all selected bots send `bot-ready`

---

## Phase 3: GAME_RUNNING

**Duration:** Variable (seconds to minutes) **TPS:** 30 turns per second (~33ms per turn) **Goal:** Execute battle until victory condition

### High-Level Sequence

```mermaid
sequenceDiagram
    participant Server
    participant Bot1
    participant Bot2
    participant Observer

    loop Each Turn (30x per second)
        Server->>Bot1: tick-event-for-bot
        Server->>Bot2: tick-event-for-bot
        Server->>Observer: tick-event-for-observer

        Bot1->>Bot1: Process events
        Bot2->>Bot2: Process events

        Bot1->>Server: bot-intent
        Bot2->>Server: bot-intent

        Note over Server: Update physics<br/>Check collisions<br/>Generate events
    end

    alt Victory Condition Met
        Server->>Bot1: game-ended-event-for-bot
        Server->>Bot2: game-ended-event-for-bot
        Server->>Observer: game-ended-event-for-observer
    else Max Turns Reached
        Server->>Bot1: game-ended-event-for-bot
        Server->>Bot2: game-ended-event-for-bot
        Server->>Observer: game-ended-event-for-observer
    end
```

### Turn Loop Details

**See [Turn Execution Flow](./turn-execution.md)** for 15-step per-turn sequence

Key points:
- 30 turns per second = 33.33ms per turn
- Each turn: tick event → intent collection → physics → event generation
- Strict timeout (bot gets ~30ms to respond)
- Late/missing intents result in skipped-turn-event

### Victory Detection

**Condition 1: Last Bot Alive**
```
On each turn:
  alive_count = count(bots where status == RUNNING)

  if alive_count == 1:
    winner = last alive bot
    transition to GAME_ENDED
```

**Condition 2: Max Turns Reached**
```
if turn_number >= max_turns:
  winner = bot with highest energy
  transition to GAME_ENDED
```

### Optional: Pause / Debug / Breakpoint

Three related mechanisms all transition to `GAME_PAUSED`, distinguished by `pauseCause`:

#### Manual Pause

```mermaid
sequenceDiagram
    participant Controller
    participant Server
    participant Bots
    participant Observer

    Controller->>Server: pause-game

    Note over Server: Pause turn loop<br/>Stop sending tick events

    Server->>Observer: game-paused-event {pauseCause: PAUSED}

    Note over Bots: Waiting for next tick<br/>(unaware of pause)

    Controller->>Server: resume-game

    Note over Server: Resume turn loop
    Server->>Bots: tick-event (resumes as normal)
    Server->>Observer: game-resumed-event
```

#### Debug Mode (ADR-033) — Turn-by-Turn Stepping

Debug mode causes the server to **pause after each turn** instead of auto-advancing. The controller drives each step.

```mermaid
sequenceDiagram
    participant Controller
    participant Server
    participant Bot
    participant Observer

    Controller->>Server: enable-debug-mode
    Note over Server: Debug mode = ON

    Note over Server: Turn N
    Server->>Bot: tick-event-for-bot (turn N)
    Bot->>Server: bot-intent
    Note over Server: Process turn → PAUSE
    Server->>Observer: game-paused-event {pauseCause: DEBUG}

    Note over Controller: Developer inspects state

    Controller->>Server: next-turn
    Note over Server: Turn N+1
    Server->>Bot: tick-event-for-bot (turn N+1)
    Bot->>Server: bot-intent
    Note over Server: Process turn → PAUSE
    Server->>Observer: game-paused-event {pauseCause: DEBUG}

    Controller->>Server: resume-game
    Note over Server: Debug mode = OFF, auto-advance resumes
    Server->>Observer: game-resumed-event
```

#### Breakpoint Mode (ADR-034) — Wait for Debugged Bot

Breakpoint mode is a **per-bot** policy. When a bot with breakpoint mode enabled misses the turn timeout, the server pauses and waits for that bot's intent instead of issuing `SkippedTurnEvent`.

```mermaid
sequenceDiagram
    participant Controller
    participant Server
    participant BotX as Bot X (breakpoint mode)
    participant BotY as Bot Y (normal)
    participant Observer

    Controller->>Server: bot-policy-update {botId: X, breakpointEnabled: true}
    Note over Server: Bot X → breakpoint mode ON

    Note over Server: Turn N
    Server->>BotX: tick-event-for-bot (turn N)
    Server->>BotY: tick-event-for-bot (turn N)

    BotY->>Server: bot-intent
    Note over BotX: Breakpoint hit — thread frozen

    Note over Server: Turn timeout expires<br/>Bot Y responded ✓<br/>Bot X missing → breakpoint mode → PAUSE
    Server->>Observer: game-paused-event {pauseCause: BREAKPOINT}

    Note over Controller: Developer steps through Bot X in IDE
    BotX->>Server: bot-intent (after resume)

    Note over Server: Bot X responded → process turn → continue
    Server->>Observer: game-resumed-event
```

**Disabling breakpoint mode while paused:** If the bot is stuck and not actually at a breakpoint, the controller can send `bot-policy-update { breakpointEnabled: false }`. The server stops waiting and resumes, and the bot is told as for any other skipped turn, with one `SkippedTurnEvent` before the next turn of the round.

#### Aborting a Game

A controller can terminate the battle at any time with `stop-game`. No results are produced.

```mermaid
sequenceDiagram
    participant Controller
    participant Server
    participant Bot
    participant Observer

    Note over Server: Server state = GAME_RUNNING
    Controller->>Server: stop-game
    Server->>Bot: game-aborted-event
    Server->>Observer: game-aborted-event
    Server->>Controller: game-aborted-event
    Note over Server: Server state = GAME_STOPPED
```

#### Changing TPS

A controller can change the turns-per-second rate during a battle. Setting TPS to 0 pauses the game; setting it back to a non-zero value resumes it.

```mermaid
sequenceDiagram
    participant Controller
    participant Server
    participant Observer

    Controller->>Server: change-tps {tps: 15}
    Note over Server: Update turn timer
    Server->>Observer: tps-changed-event {tps: 15}
    Server->>Controller: tps-changed-event {tps: 15}

    opt if new TPS = 0
        Note over Server: Server state = GAME_PAUSED
        Server->>Observer: game-paused-event {pauseCause: PAUSED}
        Server->>Controller: game-paused-event {pauseCause: PAUSED}
    end

    opt if TPS becomes non-zero while paused
        Note over Server: Server state = GAME_RUNNING
        Server->>Observer: game-resumed-event
        Server->>Controller: game-resumed-event
    end
```

#### Debug Graphics Policy

A controller can permit or forbid a specific bot from sending graphical debugging information. The setting takes effect on the next tick; no confirmation event is emitted.

```mermaid
sequenceDiagram
    participant Controller
    participant Server
    participant Bot
    participant Observer

    Controller->>Server: bot-policy-update {botId: X, debugGraphicsEnabled: true}
    Note over Server: Update bot's debug-graphics flag
    Note over Bot: Bot may now send debug-graphics messages
    Note over Observer: Learns about permission via next tick-event-for-observer
```

---

## Phase 4: GAME_ENDED

**Duration:** Seconds (cleanup) **Goal:** Distribute results and clean up battle

### Sequence Diagram

```mermaid
sequenceDiagram
    participant Server
    participant Bot1
    participant Bot2
    participant Observer

    Note over Server: Battle ended<br/>(victory or max turns)

    Server->>Bot1: game-ended-event-for-bot {winner, statistics}
    Server->>Bot2: game-ended-event-for-bot {winner, statistics}
    Server->>Observer: game-ended-event-for-observer {results, statistics}

    Bot1->>Bot1: Handle game end
    Bot2->>Bot2: Handle game end

    Note over Server: Record battle<br/>Calculate statistics<br/>Cleanup resources
```

### Game Ended Event (for Bot)

```json
{
  "type": "game-ended-event-for-bot",
  "winner": {
    "botId": "uuid-bot-1",
    "name": "WinningBot"
  },
  "yourResult": "WINNER",
  "numberOfRounds": 1,
  "numberOfTurns": 2500
}
```

### Game Ended Event (for Observer)

```json
{
  "type": "game-ended-event-for-observer",
  "battleId": "uuid-battle-123",
  "winner": {
    "botId": "uuid-bot-1",
    "name": "WinningBot"
  },
  "results": [
    {
      "botId": "uuid-bot-1",
      "name": "Bot1",
      "finalEnergy": 42.5,
      "result": "WINNER",
      "kills": 1
    },
    {
      "botId": "uuid-bot-2",
      "name": "Bot2",
      "finalEnergy": 0,
      "result": "DEAD",
      "kills": 0
    }
  ],
  "statistics": {
    "duration": 2500,
    "totalTurns": 2500,
    "totalBulletsFired": 1250,
    "totalCollisions": 87
  }
}
```

### Cleanup Steps

1. **Record Results**
   - Store battle outcome
   - Archive battle statistics
   - Log participant results

2. **Calculate Statistics**
   - Final energy levels
   - Damage dealt/taken
   - Bullets fired/hit
   - Collision counts

3. **Distribute Results**
   - Send to bots
   - Send to observers
   - Send to controller

4. **Free Resources**
   - Close bot connections (optional)
   - Clean up battle state
   - Release memory

---

## Error Handling

### Bot Disconnects During Battle

```mermaid
flowchart TD
    A[Bot connection closes during GAME_RUNNING] --> B[Server marks bot as DEAD]
    B --> C[Sends game-ended-event to remaining bots optional]
    C --> D{Only 1 bot remains?}
    D -->|Yes| E[End battle]
    D -->|No| F[Continue battle]

    style A fill:#D9534F,color:#fff
    style B fill:#E67E22,color:#fff
    style E fill:#27AE60,color:#fff
```

### Server Issues

```mermaid
flowchart TD
    A[Server crash] --> B[Bots waiting for tick-event]
    B --> C[Connection timeout seconds]
    C --> D[Bots handle disconnect]
    D --> E{Reconnect logic?}
    E -->|Yes| F[Attempt reconnection]
    E -->|No| G[Bot exits]

    style A fill:#D9534F,color:#fff
    style C fill:#E67E22,color:#fff
```

---

## Timeline Example

```mermaid
gantt
    title Battle Timeline Example
    dateFormat ss
    axisFormat %S

    section Connection Phase
    Bot 1 connects           :00, 1s
    Bot 2 connects           :05, 1s

    section Setup Phase
    Controller sends start-game :10, 5s
    Bots ready               :15, 5s

    section Battle Phase
    Game starts, first tick  :20, 3s
    Turn 1 executes         :23, 33ms
    Turn 2 executes         :milestone, 56
    Turn 3 executes         :milestone, 90
    Battle continues        :90, 4930s

    section End Phase
    Turn 2500 executes      :milestone, 5453
    game-ended-event sent   :5455, 5s
    Battle cleaned up       :5460, 40s
```

**Note:** Battle runs at 30 TPS for ~84 seconds (2500 turns)

---

## Related Documentation

- **[Turn Execution Flow](./turn-execution.md)** — Detailed per-turn sequence
- **[Bot Connection Flow](./bot-connection.md)** — Phase 1 (WAIT_FOR_PARTICIPANTS)
- **[Message Schema](../message-schema/README.md)** — WebSocket message contracts
- **[Events](../message-schema/events.md)** — Event message definitions
- **[Commands](../message-schema/commands.md)** — Controller command definitions
- **[ADR-011: Real-Time Game Loop Architecture](/docs/decisions/ADR-011-realtime-game-loop-architecture.md)** — Design rationale
- **[ADR-033: Server Debug Mode](/docs/decisions/ADR-033-bot-debug-mode.md)** — Turn-by-turn stepping
- **[ADR-034: Breakpoint Mode](/docs/decisions/ADR-034-breakpoint-mode.md)** — Per-bot breakpoint pause

---

**Last Updated:** 2026-04-13
