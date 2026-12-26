---
id: CAP-005-criteria
type: criteria
status: draft
links: [CAP-005]
title: Acceptance criteria for CAP-005 (gui-bot-console)
ac-prefix: GBC
provenance: inferred
reversal-cost: low
---

```gherkin
Feature: gui-bot-console — Define behavior and quality requirements for GUI panels that display bot-related console output (events, logs,

  # Requirement: Responsive bot console rendering under heavy logging
  # The GUI bot console (e.g. events/log output panels) MUST remain responsive while appending large volumes of
  # ANSI-formatted text.

  @GBC-001
  Scenario: Continuous high-volume ANSI log append
    When the GUI receives a continuous stream of bot log/event output containing ANSI styling
    And the total retained console text grows large
    Then the GUI MUST remain interactive (no sustained UI freezes)
    And appending new content MUST NOT cause progressively worse slowdowns over time

  @GBC-002
  Scenario: User scrolls while logs are streaming
    When the user scrolls the bot console while new ANSI-formatted lines are still being appended
    Then scrolling MUST remain usable without multi-second stalls

  # Requirement: Bounded resource usage for bot console logs
  # The GUI bot console MUST avoid unbounded resource consumption when bots produce large amounts of console output.

  @GBC-003
  Scenario: Console output exceeds retention threshold
    When the retained bot console output exceeds an implementation-defined threshold
    Then the console MUST apply an implementation-defined retention policy to keep CPU and memory use bounded
    And the GUI MUST continue to render new output without freezing

  # Requirement: Preserve common ANSI styling
  # The GUI bot console MUST preserve common ANSI styling sequences used for colored log output.

  @GBC-004
  Scenario: Colored output using standard SGR sequences
    When the console receives ANSI SGR sequences for foreground/background colors and reset
    Then the console MUST render the corresponding styling correctly

  # Requirement: Bot-specific event logging optimization
  # The bot events console SHALL only log events that occur in the current game turn to avoid redundant processing and
  # maintain clarity.

  @GBC-005
  Scenario: Multiple turns events received
    When a TickEvent is received containing events from the current turn
    Then the console SHALL only process and log those events
    And it SHALL skip any events that do not belong to the current turn if they were somehow included

  # Requirement: Comprehensive bot event dumping
  # The bot events console SHALL dump all events relevant to the specific bot being monitored, including all their relevant
  # fields.

  # GBC-006 retired (CH-143): an event is one line until the player opens it. Replaced by GBC-009, GBC-010 and GBC-012.
  @GBC-006 @retired
  Scenario: Bot involved in multiple events
    When events like hits, scans, or firing occur involving the monitored bot
    Then all such events SHALL be displayed in the console
    And each event log SHALL include all its mandatory and relevant fields (e.g., bullet states, coordinates, energy
    # levels)

  # Requirement: Detailed TickEvent field logging
  # The bot events console SHALL log relevant fields from the TickEvent itself, specifically including bullet states grouped
  # under a `bulletStates` header.

  # GBC-007 retired (CH-143): an event is one line until the player opens it. Replaced by GBC-010.
  @GBC-007 @retired
  Scenario: TickEvent contains bullet states
    When a TickEvent is processed
    Then the console SHALL list all bullet states relevant to the monitored bot from that tick
    And they SHALL be grouped under a `bulletStates` field
    And each bullet state SHALL be listed as a `bulletState` entry indented under `bulletStates`

  # Requirement: Consistent indentation and formatting
  # The bot events console SHALL use a consistent and clear indentation style for nested event data to ensure readability.

  @GBC-008
  Scenario: Nested data in event dump
    When an event contains complex objects like BulletState
    Then the nested fields SHALL be indented relative to the parent event
    And the formatting SHALL follow a standardized pattern for all fields

  # Requirement: One line for each event until it is opened
  # The bot events console SHALL list all events that concern the monitored bot with one line for each, and SHALL show
  # all the fields of an event when the player opens it. This replaces GBC-006 and GBC-007.

  @GBC-009
  Scenario: An event is one line with its most important values
    Test-type: Integration
    When a turn has events that concern the monitored bot
    Then the console SHALL show one line for the turn and for each of those events, with the turn number, the name of the event as the bot sees it and its most important values
    And its other fields SHALL NOT be shown until the event is opened
    And events that do not concern the bot SHALL NOT be shown

  @GBC-010
  Scenario: Opening and closing an event
    Test-type: Integration
    When the player clicks on the line of an event, or chooses it and presses the right arrow key
    Then all the fields of that event SHALL be shown below its line, and the bot's own bullets SHALL be grouped under `bulletStates`
    And the other events SHALL stay as they are
    And clicking on the line again, or pressing the left arrow key, SHALL leave the one line

  @GBC-011
  Scenario: Reading an event while the battle runs
    Test-type: Integration
    Given a list of events that is longer than the window
    When new events arrive
    Then an opened event SHALL stay open, and what the player is reading SHALL stay in view for as long as the console keeps it
    And the newest event SHALL be kept in view while the player is at the bottom of the list and has not chosen or opened an event, and again when the player scrolls back to the bottom or presses the End key

  @GBC-012
  Scenario: Copying the events
    Test-type: Integration
    When the player copies the events to the clipboard
    Then the text SHALL hold every event in the list with all its fields, whether the event is opened or not
```
