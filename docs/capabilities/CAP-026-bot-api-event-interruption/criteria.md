---
id: CAP-026-criteria
type: criteria
status: draft
links: [CAP-026]
title: Acceptance criteria for CAP-026 (interruptible event handlers in the Bot APIs)
ac-prefix: EVH
---

```gherkin
Feature: interruptible event handlers — the same in the Java, .NET, Python and TypeScript Bot APIs

  @EVH-001
  Scenario: Interrupt an interruptible handler when an event of its priority occurs
    Test-type: Unit
    Given an event handler has made itself interruptible
    And no event ahead of the newer one in the queue is waiting for the handler
    And the newer event is not too old by the time it could interrupt the handler or be handled
    And the round goes on, the bot does not clear its events, and the handler does not catch the interruption
    When an event with the priority of the handled event occurs during a blocking call in the handler
    Then the handler SHALL end at the blocking call
    And the newer event SHALL be handled afterwards
    And this SHALL hold when events of higher priority, such as the turn's tick event, are handled first inside the handler
    And it SHALL hold when the two events are of different types with the same priority
    And it SHALL hold when another handler was itself interrupted inside the handler

  @EVH-002
  Scenario: Let a handler finish when nothing may interrupt it
    Test-type: Unit
    Given an event handler makes a blocking call
    And the queue holds critical events first, then events of older turns before newer, then higher priorities before lower
    And no event becomes too old, the round goes on, and the bot does not clear its events, except where a line below says otherwise
    When an event occurs during the call that does not interrupt the handler
    Then an event of higher priority SHALL be handled inside the handler, which then continues, unless an event ahead of it in the queue is waiting
    And an event of the same priority SHALL wait for a handler that is not interruptible
    And an event of lower priority SHALL wait for the handler, interruptible or not
    And an event that waits SHALL hold back every event behind it in the queue, also one that would interrupt the handler
    And an event that waits SHALL be handled after the handler has ended
    And an event that is not critical SHALL be dropped when it becomes too old, and SHALL then no longer hold back others
    And a handler SHALL NOT be interruptible because an earlier handler was, in the same round or the one before
    And the last events of a round SHALL be handled even when a handler is still running

  @EVH-003
  Scenario: Make a scan handler interruptible while it rescans
    Test-type: Unit
    When a bot calls the blocking rescan
    Then a running handler with the priority of scan events SHALL be interruptible until the rescan returns
    And afterwards the handler SHALL be as interruptible as it was before the rescan
    And a rescan outside such a handler SHALL NOT make any handler interruptible

  @EVH-004
  Scenario: End only the handler when a blocking call has no turn left to wait for
    Test-type: Unit
    Given the bot has had a turn
    And the round has ended, the game has ended, or the connection is lost, whether it is closed, cut off or fails
    And the handler for that event does not catch what ends it
    When the handler makes a blocking call
    Then the handler SHALL end at the blocking call
    And the last events of the round that have not been handled SHALL be handled afterwards
    And after the end of a round the bot SHALL take part in the next round
    And after the loss of the connection the bot SHALL stop
    And after the end of a game a Java, .NET or Python bot SHALL take part in the next game on the same connection
    And when its handler for the start of that game calls `go()`, the call SHALL return without waiting for a turn

  @EVH-005
  Scenario: Handle the start of a round before the bot's run, without waiting for a turn
    Test-type: Unit
    Given a round has started and has not had a turn
    When the bot's handler for the start of the round makes a blocking call, such as `go()` or a call that repeats it until the bot has moved
    Then the call SHALL send the bot's intent and return without waiting for a turn
    And the handler SHALL have ended before the bot's run starts in that round
```
