---
id: CAP-033-criteria
type: criteria
status: draft
links: [CAP-033]
title: Acceptance criteria for CAP-033 (team leader)
ac-prefix: TEAM
---

```gherkin
Feature: team leader — a team that protects its first member is rewarded, as in Classic Robocode

  @TEAM-001
  Scenario: Give the leader more energy
    Test-type: Unit
    Given a team has a leader
    When a round starts
    Then the leader SHALL have 100 more energy than it would have without being the leader
    And that SHALL be 200, or 220 when the leader is a droid
    And its teammates and a team without a leader SHALL have the usual energy

  @TEAM-002
  Scenario: Take energy from the team when its leader is destroyed
    Test-type: Unit
    Given a team has a leader and teammates that are still in the battle
    When the leader is destroyed, whatever the reason
    Then each of those teammates SHALL lose 30 energy in the same turn, and only once
    And a teammate with 30 energy or less SHALL be left with 0, disabled but not destroyed
    And no bot SHALL score for the energy that is lost
    And the round SHALL go on as long as bots of more than one team are left, unless all of them are disabled and no bullet is in the air

  @TEAM-003
  Scenario: Know who the leader is
    Test-type: Unit
    Given a team is started from its list of members
    When its bots connect to the server
    Then the first member in the list, and no other, SHALL be told by the booter that it is the leader
    And the Java, .NET, Python and TypeScript Bot APIs SHALL pass this on to the server, and leave it out for other bots
    And if more than one bot of a team says it is the leader, only the one with the lowest bot id SHALL be
    And a team where no bot says so, or with only one bot in the battle, SHALL have no leader

  @TEAM-004
  Scenario: Play a battle between two teams with droids
    Test-type: Human
    Given the maintainer starts a battle between two copies of MyFirstTeam in the GUI
    When a leader is destroyed
    Then the maintainer sees that its droids lose 30 energy each
    And the droids of a team with a living leader hit what they are told to fire at
```
