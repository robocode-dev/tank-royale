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
    And if the bot drove past its goal and has come to a speed of 0, nothing SHALL be left
    And a turn that the server made before it knew of the order SHALL NOT count, nor SHALL hitting a wall or ramming another bot in it end the order

  @MOVE-003
  Scenario: Stand still when stopped
    Test-type: Unit
    Given a bot that moves and turns has called setStop() or stop()
    When turns pass
    Then every intent of the bot SHALL ask for a target speed of 0 and no turns of its body, gun and radar, until the bot gives a new order
    And the remaining distance and turns SHALL be 0 until then
    And an order that the bot gives while it is stopped SHALL be carried out, also when the bot still brakes

  @MOVE-004
  Scenario: Take up what was left
    Test-type: Unit
    Given a bot has stopped
    When it calls setResume() or resume()
    Then it SHALL go on with the orders it had when it stopped, with what was left of them
    And a turn that the server made with those orders before it knew of the stop SHALL count
    And a turn that the server made with other orders SHALL NOT count
    And hitting a wall or ramming another bot in a turn that the server made with those orders SHALL end a move over a distance, but not a target speed
    And if the bot stopped again without asking to overwrite, the orders from the first stop SHALL be the ones it goes on with
    And if it stopped again and asked to overwrite, the orders it had at that stop SHALL be the ones it goes on with

  @MOVE-005
  Scenario: Turn before moving
    Test-type: Unit
    Given a bot that is not disabled asks for a turn of its body and a target speed
    When the server carries out the turn
    Then the body SHALL turn first, by at most what the speed the bot had when the turn began allows
    And the bot SHALL then change its speed and move in the direction it turned to
    And a bot that hits a wall in that move SHALL keep the direction it turned to

  @MOVE-006
  Scenario: Use the last maximum
    Test-type: Unit
    Given a bot has asked for a move, a target speed or turns in this turn or an earlier turn of the round in the Java, .NET, Python or TypeScript Bot API
    When it sets the maximum speed or a maximum turn rate before the intent is sent
    Then the intent SHALL be limited by the last maximum that the bot set, and not by an earlier one
    And a bot that is stopped SHALL stay stopped

  @MOVE-007
  Scenario: Pay for each ramming
    Test-type: Unit
    Given two bots collide
    When the server handles the collision
    Then both bots SHALL lose 0.6 energy for each of them that drives towards the other
    And no bot SHALL lose energy if neither drives towards the other

  @MOVE-008
  Scenario: Start a round without old orders
    Test-type: Unit
    Given a bot asked for a target speed, turn rates or a shot in a round in the Java, .NET, Python or TypeScript Bot API
    And it sent at least one intent in that round
    When the next round or game starts
    Then the first intent of that round SHALL NOT ask for them
    And if the bot extends BaseBot directly, the target speed and turn rates it asks for before its first turn SHALL count in the first turn, limited by the maximums

  @MOVE-009
  Scenario: Go on when the turn is counted
    Test-type: Unit
    Given a bot that extends Bot in the Java, .NET or Python Bot API waits for a turn, at the start of a round or in go()
    When the tick of the turn arrives
    Then the bot SHALL go on only when the Bot API has counted what was made in the turn
    And the orders the bot gives at the start of run() SHALL count in the first turn
```
