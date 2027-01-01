---
id: CAP-006-criteria
type: criteria
status: draft
links: [CAP-006]
title: Acceptance criteria for CAP-006 (protocol)
ac-prefix: PRO
provenance: inferred
reversal-cost: low
---

```gherkin
Feature: protocol — WebSocket protocol

  # Requirement: Bot Connection Lifecycle
  # The protocol SHALL support a defined bot connection lifecycle, including handshaking and session identification.

  @PRO-001
  Scenario: Bot joins the server
    When a Bot opens a WebSocket connection
    Then the Server SHALL send a `server-handshake` containing a `session-id`
    And the Bot SHALL respond with a `bot-handshake` containing that `session-id`

  # Requirement: Game Start Synchronization
  # The protocol SHALL ensure all participating bots are ready before starting a turn-based battle.

  @PRO-002
  Scenario: All bots become ready
    When the Server sends `game-started-event-for-bot` to all selected bots
    And all bots respond with `bot-ready` within the `ready-timeout`
    Then the Server SHALL transition to `GAME_RUNNING` state

  # Requirement: Turn-Based Main Loop
  # The protocol SHALL advance the game in discrete turns (ticks), where each turn requires a reactive exchange of state and
  # intent.

  @PRO-003
  Scenario: Running next turn
    When the Server state is `GAME_RUNNING`
    Then the Server SHALL send a `tick-event-for-bot` to each bot
    And each Bot SHOULD respond with a `bot-intent` before the turn timeout
    And the Server SHALL advance the physics simulation based on received intents

  # Requirement: Language Agnostic Schemas
  # All protocol messages SHALL follow the JSON schemas defined in `schema/schemas/`, ensuring cross-language compatibility
  # for all Bot APIs.

  @PRO-004
  Scenario: Schema validation
    Test-type: Integration
    When a message is sent or received by any client or server
    Then it MUST validate against its corresponding `.schema.yaml` definition

  # Requirement: Behavior Compatibility Metadata
  # The server SHALL expose the server-owned behavior epoch independently of the release version.

  @PRO-005
  Scenario: Server advertises the behavior compatibility version
    Test-type: Integration
    When a client opens a WebSocket connection to a current Tank Royale server
    Then the `server-handshake` SHALL contain a positive integer `behaviorVersion`
    And the value SHALL identify the game-observable compatibility epoch
    And a handshake that omits the field SHALL remain readable by a compatibility client

  # Bot team messages support ordered payload batches under explicit per-turn count and byte limits.

  @PRO-006
  Scenario: Deliver a compatible team-message batch
    Test-type: Integration
    Given a sender and its teammates advertise batch protocol version 1
    When the sender submits a broadcast or directed batch with up to 128 logical payloads
    And the complete intent uses at most 64 packets, 49,152 UTF-8 bytes per encoded packet, and 262,144 UTF-8 bytes for its compact `teamMessages` array
    Then each intended recipient SHALL receive one team-message event on the next turn
    And the event SHALL contain all batch entries in send order

  @PRO-007
  Scenario: Reject an invalid team-message intent atomically
    Test-type: Unit
    Given a bot submits an empty batch, a null entry, a malformed packet, or a message over a count or UTF-8 byte limit
    When the server validates the complete intent
    Then the server SHALL reject the intent without delivering any message from it

  @PRO-009
  Scenario: Keep the sender connected when a directed receiver has left the game
    Test-type: Unit
    Given a bot's teammate was listed in its game-started event and has since disconnected
    When the bot sends a directed team message or batch to that teammate
    Then the server SHALL NOT close the sender's connection
    And the server SHALL NOT deliver the message
    And a receiver that was not a teammate at game start SHALL still be rejected as a policy violation

  @PRO-016
  Scenario: Keep the team messages of every intent a bot sends for one turn
    Test-type: Unit
    Given a bot's intent with team messages reached the server after the turn it was meant for
    And the bot sends a further intent before the server processes the next turn
    When the server merges the further intent into the stored one
    Then the stored team messages SHALL be kept, followed by the further intent's team messages in send order
    And a further intent with an empty or absent team-message list SHALL NOT remove the stored messages
    And the merged messages SHALL stay within one turn's packet, logical-message and byte limits, the further intent's messages being dropped from the first one that does not fit

  @PRO-021
  Scenario: A bot is told of a skipped turn before it gets the next turn
    Test-type: Integration
    Given a bot that has sent no intent for a turn when the server goes on to the next turn of the round, and that is not destroyed in that next turn
    When the server sends the notice of the skipped turn and the next turn
    Then the bot SHALL get the notice before the next turn, also when the server is busy with other work
    And the bot SHALL get one notice for the turn, also when the server waited for it at a breakpoint until a controller turned breakpoint mode off
    And a bot that sent its intent in time SHALL NOT get a notice
    And a bot whose connection has closed SHALL NOT keep the other bots from getting the turn

  @PRO-008
  Scenario: Reject an oversized incoming WebSocket text message before parsing
    Test-type: Unit
    When a client sends a text message larger than 1,048,576 UTF-8 bytes
    Then the server SHALL close the connection with a message-too-big status before JSON parsing

  # Requirement: First-Turn Timeout
  # The first turn of every round has its own, longer deadline, so a bot's cold start and round setup do not cost it
  # the turn (ADR-060).

  @PRO-017
  Scenario: The first turn of every round waits for the first-turn timeout
    Test-type: Unit
    Given a game setup whose first-turn timeout is longer than its turn timeout
    When the server starts turn 1 of any round, the first or a later one
    Then it SHALL wait for intents until the first-turn timeout before it skips a bot that has not sent one
    And it SHALL wait only until the turn timeout in every later turn of the round

  @PRO-018
  Scenario: The server fills in and checks the first-turn timeout of a game setup
    Test-type: Unit
    Given a start-game request with a game setup
    When the game setup has no first-turn timeout
    Then the server SHALL use the larger of 300,000 microseconds and the game setup's turn timeout
    And a game setup whose first-turn timeout is lower than its turn timeout SHALL be rejected
    And a game setup whose first-turn timeout equals its turn timeout SHALL be accepted

  @PRO-019
  Scenario: Bot APIs report the first-turn timeout
    Test-type: Unit
    Given a bot receives a game setup in its game-started event
    When the bot reads the first-turn timeout from its game setup
    Then Java, .NET, Python, and TypeScript APIs SHALL return the game setup's first-turn timeout
    And when the game setup has no first-turn timeout they SHALL return its turn timeout
    And during turn 1 of any round the time left they report SHALL be counted from the first-turn timeout
    And during every later turn it SHALL be counted from the turn timeout

  # Requirement: Team Bot Identity
  # The server SHALL provide team bots with their own and teammate names without exposing opponent names.

  @PRO-010
  Scenario: Server assigns battle names to a bot and its teammates
    Test-type: Integration
    Given a start-game request contains bot addresses in battle order
    And participants advertise a name and an optional version
    When the server sends `game-started-event-for-bot`
    Then `botNames` SHALL contain the bot's own id and every teammate id
    And each name SHALL combine the advertised `teamMemberName`, or the display name when `teamMemberName` is absent or blank, with its optional version
    And repeated full names SHALL receive ` (n)` suffixes numbered from 1 in battle order across the full roster

  @PRO-010a
  Scenario: Server hides opponent names from bot events
    Test-type: Integration
    Given a participant is not the bot itself or one of its teammates
    When the server sends `game-started-event-for-bot`
    Then `botNames` SHALL NOT contain that participant's id

  # Requirement: Team Member Identity Metadata
  # Each official Bot API SHALL send the optional unbounded teamMemberName unchanged in bot-handshake.

  @PRO-011
  Scenario: Bot API sends the configured team member name
    Test-type: Integration
    Given BotInfo has a `teamMemberName` longer than 30 characters
    When the Bot API sends `bot-handshake`
    Then `teamMemberName` SHALL preserve the configured value exactly

  @PRO-011a
  Scenario: Bot API omits an unset team member name
    Test-type: Integration
    Given BotInfo has no `teamMemberName`
    When the Bot API sends `bot-handshake`
    Then `teamMemberName` SHALL be omitted

  # Requirement: Bot Name Lookup
  # Every official Bot API SHALL expose the same lookup behavior for the name map supplied at game start.

  @PRO-012
  Scenario: Bot API resolves its own and teammate names
    Test-type: Integration
    Given `game-started-event-for-bot` contains `botNames` entries for the bot and its teammates
    When a bot calls `getBotName(botId)` for one of those ids
    Then Java, .NET, Python, and TypeScript APIs SHALL return the same corresponding name

  @PRO-012a
  Scenario: Bot API returns null for an id without a name
    Test-type: Integration
    Given `game-started-event-for-bot` has been received
    When a bot calls `getBotName(botId)` for an unknown id or an opponent id omitted from the map
    Then Java, .NET, Python, and TypeScript APIs SHALL return null or the language-equivalent `None`

  # Requirement: Colour Text
  # Colour text is the same in every Bot API, so a colour sent from one API reads the same in another.

  @PRO-013
  Scenario: Bot APIs read the four colour text forms in either letter case
    Test-type: Unit
    Given colour text that starts with `#` and has 3, 4, 6 or 8 hexadecimal digits, written with capital or small letters and optionally surrounded by spaces
    When a Bot API reads it as a colour
    Then `#RGB` and `#RRGGBB` SHALL give a fully opaque colour and `#RGBA` and `#RRGGBBAA` SHALL give the stated transparency
    And each digit of a short form SHALL be doubled, so `#09C` and `#0099CC` give the same colour
    And Java, .NET, Python, and TypeScript APIs SHALL give the same colour for the same text
    And text without the leading `#`, with another number of digits, or with a character that is not a hexadecimal digit SHALL be refused

  @PRO-014
  Scenario: A colour in a team message is written as colour text that every Bot API reads back
    Test-type: Unit
    Given a team message payload that holds a colour
    When any Bot API writes the payload
    Then the colour SHALL be written as the text `#RRGGBB` when it is fully opaque and as `#RRGGBBAA` otherwise, in capital letters
    And reading that text in any Bot API SHALL give the same colour back
    And a colour read from any of the four forms and written again SHALL give the same text in every Bot API

  @PRO-015
  Scenario: Colours set by a bot are sent to the server as RGB text
    Test-type: Unit
    Given a bot sets a colour for its body, turret, radar, bullets, scan arc, tracks or gun
    When the Bot API puts the colour in the bot intent
    Then the intent SHALL hold the text `#RRGGBB` with two hexadecimal digits per component and no transparency

  @PRO-020
  Scenario: The number of enemies counts the living bots outside the bot's own team
    Test-type: Integration
    Given a battle has bots assigned to teams, with unteamed bots treated as individual teams
    When the Server sends a turn to a bot or an observer
    Then the `enemyCount` of each bot SHALL be the number of living bots that are not the bot itself and not on its team
    And this SHALL also hold for a bot that is destroyed, in the turn it is destroyed and in later turns of the round
```
