---
id: CAP-030-criteria
type: criteria
status: draft
links: [CAP-030]
title: Acceptance criteria for CAP-030 (moving, stopping and resuming)
ac-prefix: MOVE
---

```gherkin
Feature: moving, stopping and resuming — a bot moves as far as it asked for and stands still when it has stopped

  @MOVE-001
  Scenario: Speed up and brake
    Test-type: Unit
    Given a bot that is not disabled asks for a target speed
    When the server moves the bot in a turn
    Then its speed SHALL change towards the target speed, by at most 1 when it speeds up and at most 2 when it brakes
    And if it brakes to a speed of 0 within the turn and the target speed is the other way, it SHALL speed up the other way in what is left of the turn
    And its speed SHALL NOT pass the target speed or 8 units per turn

  @MOVE-002
  Scenario: Count the distance as it is made
    Test-type: Unit
    Given a bot has asked for a distance in the Java, .NET, Python or TypeScript Bot API
    When a turn has passed
    Then the remaining distance SHALL be reduced by the speed the bot had in that turn
    And a turn that the server made before it knew of the order SHALL NOT count

  @MOVE-003
  Scenario: Stand still when stopped
    Test-type: Unit
    Given a bot that moves and turns has called setStop() or stop()
    When turns pass
    Then every intent of the bot SHALL ask for the same as if it had asked to move 0 units and turn its body, gun and radar 0 degrees
    And the remaining distance and turns SHALL be 0 when the bot stops
    And an order that the bot gives while it is stopped SHALL be carried out

  @MOVE-004
  Scenario: Take up what was left
    Test-type: Unit
    Given a bot has stopped
    When it calls setResume() or resume()
    Then it SHALL go on with the orders it had when it stopped, with what was left of them
    And a turn that the server made with those orders before it knew of the stop SHALL count
    And a turn that the server made with other orders SHALL NOT count
    And if the bot stopped again without asking to overwrite, the orders from the first stop SHALL be the ones it goes on with
    And if it stopped again and asked to overwrite, the orders it had at that stop SHALL be the ones it goes on with
```
