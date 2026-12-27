---
id: CAP-028-criteria
type: criteria
status: draft
links: [CAP-028]
title: Acceptance criteria for CAP-028 (firing the gun)
ac-prefix: GUN
---

```gherkin
Feature: firing the gun — the limits of the firepower and the time to the next shot

  @GUN-001
  Scenario: Limit the firepower on the server
    Test-type: Unit
    Given a bot has a cool gun
    When it asks for a shot
    Then a firepower above 3 SHALL count as 3
    And a firepower above 0 and below 0.1 SHALL count as 0.1
    And the limited firepower SHALL decide the bullet's power, the energy the shot costs and the gun heat
    And the bot SHALL fire when it has at least the energy of the limited firepower, also when it asked for more than it has
    And a bot whose shot costs all its energy SHALL have 0 energy, be disabled and stand still in the same turn, until a bullet hit gives it energy again
    And the speed and turn rates of such a bot SHALL be 0
    And the bot SHALL NOT fire with less energy than the limited firepower
    And the bot SHALL NOT fire with a firepower of 0 or below, or without one

  @GUN-002
  Scenario: Cool the gun in the turn it fires
    Test-type: Unit
    Given a bot asks for a shot in every turn and has the energy for it
    When its gun fires
    Then the gun SHALL cool once in the same turn
    And the next shot SHALL come as many turns later as in Classic Robocode with the same firepower and gun cooling rate
    And a gun that cools to zero in a turn SHALL NOT fire before the next turn

  @GUN-003
  Scenario: Limit the firepower in the Bot APIs
    Test-type: Unit
    Given a bot has a cool gun
    When it calls setFire in the Java, .NET, Python or TypeScript Bot API
    Then a firepower above 3 SHALL be sent as 3, and one above 0 and below 0.1 as 0.1
    And a firepower of 0 or below SHALL be sent as 0, which asks for no shot
    And setFire SHALL return true only when the bot can spend energy on the shot
    And setFire SHALL return false when the firepower is 0 or below
    And setFire SHALL return false when the bot has less energy than the limited firepower, and SHALL leave an earlier firepower of the same turn unchanged
```
