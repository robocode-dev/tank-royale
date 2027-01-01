---
id: CAP-035-criteria
type: criteria
status: draft
links: [CAP-035]
title: Acceptance criteria for CAP-035 (bullets in flight)
ac-prefix: BULLET
---

```gherkin
Feature: bullets in flight — when a bullet hits, what it hits first, and where it was

  @BULLET-001
  Scenario: Find what a bullet hits in the step it has just made
    Test-type: Unit
    Given a bullet moves one step of its speed in each turn, and its first step in the turn it is fired
    When the server handles a turn
    Then it SHALL move the bullets and find what they hit in that step before the bots turn and move
    And a bullet SHALL hit in the turn its step reaches a bot or the step of another bullet, and not in a turn before
    And a bot that a bullet destroys SHALL NOT move, ram or be rammed in that turn
    And it SHALL stay destroyed, also when its own bullet hits a bot in the same turn
    And a bot that a bullet leaves with 0 energy SHALL stand still in that turn
    And the team messages and colors that such a bot sent for the turn SHALL count

  @BULLET-002
  Scenario: Let a bot stop a bullet before anything behind it does
    Test-type: Unit
    Given a bullet can hit more than one thing in the same step
    When one of them is a bot
    Then the bullet SHALL hit the bot, and SHALL NOT hit another bullet or the wall
    And the other bullet SHALL fly on, unless it hits something itself
    And a bullet that reaches another bullet and the wall SHALL hit the other bullet

  @BULLET-003
  Scenario: Tell where a bullet was when it hit
    Test-type: Unit
    Given a bullet hits something
    When the bots and the observers are told
    Then the position of a bullet that hit a bot SHALL be where its step ended, or where the step began if that was already inside the bot
    And the position of each bullet that hit another bullet SHALL be where its step began
    And the position of a bullet that hit a wall SHALL be where its step ended
```
