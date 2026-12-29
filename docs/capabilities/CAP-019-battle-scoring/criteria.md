---
id: CAP-019-criteria
type: criteria
status: active
links: [CAP-019]
title: Acceptance criteria for CAP-019 (battle scoring)
ac-prefix: SCR
---

```gherkin
Feature: battle scoring — Classic-compatible team scoring

  @SCR-001
  Scenario: Award survival points once for each newly defeated opponent
    Test-type: Unit
    Given a battle has bots assigned to teams, with unteamed bots treated as individual teams
    When one or more bots are newly defeated
    Then each defeated bot SHALL award 50 survival points to every bot that remains alive on another team
    And a bot SHALL NOT earn survival points for a teammate's defeat
    And simultaneous defeats SHALL award points once for each newly defeated bot
    And reporting an already defeated bot again SHALL NOT award survival points again

  @SCR-002
  Scenario: Award last-survivor points to every member of the last team
    Test-type: Unit
    Given a battle has bots assigned to teams, with unteamed bots treated as individual teams
    When only one team has living bots after a defeat
    Then each living member of that team SHALL receive 10 last-survivor points for every bot on opposing teams
    And the last-survivor award SHALL be applied no more than once in the round
    And results for a team SHALL equal the sum of its members' individual scores
    And a draw SHALL award no last-survivor points

  @SCR-003
  Scenario: Give no points for hitting a teammate
    Test-type: Unit
    Given a battle has bots assigned to teams, with unteamed bots treated as individual teams
    When a bot hits or destroys another bot with a bullet or by ramming it
    Then the bot SHALL get points for the damage, and a bonus for destroying the other bot, when that bot is on another team
    And the bot SHALL get neither when the other bot is its teammate

  @SCR-004
  Scenario: Count the whole team's damage in the bonus for destroying an enemy
    Test-type: Unit
    Given a battle has bots assigned to teams, with unteamed bots treated as individual teams
    When a bot destroys a bot on another team
    Then it SHALL get 20% of the damage its team has done to that bot in the round when it did so with a bullet, and 30% when it did so by ramming
    And that damage SHALL include both bullets and ramming, and what destroyed teammates have done
    And it SHALL NOT include damage registered after the bot was destroyed
    And it SHALL NOT include damage done by other teams, or damage done to other bots
    And the bot's teammates SHALL NOT get a bonus for it
```
