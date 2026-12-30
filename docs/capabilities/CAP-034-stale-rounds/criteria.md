---
id: CAP-034-criteria
type: criteria
status: draft
links: [CAP-034]
title: Acceptance criteria for CAP-034 (stale rounds)
ac-prefix: STALE
---

```gherkin
Feature: stale rounds — a round where nobody hits anybody comes to an end

  @STALE-001
  Scenario: Take energy from every bot when no bullet has hit for too long
    Test-type: Unit
    Given a battle with a maximum number of inactivity turns
    When no bullet has hit a bot for more than that number of turns in a row
    Then every bot SHALL lose 1 energy in each turn
    And that SHALL stop, and the turns be counted from the start, when a bullet hits a bot or a new round starts
    And moving, ramming, and firing without hitting SHALL NOT start the count again
    And the Java, .NET, Python and TypeScript Bot APIs SHALL give the same number in their constant for it

  @STALE-002
  Scenario: End the round when no bot can fight
    Test-type: Unit
    Given more than one bot is left, and every one of them is disabled
    When no bullet is in the air
    Then the round SHALL end at once, without a last survivor
    And the round SHALL go on while a bullet is in the air, or a bot is not disabled
```
