---
id: CAP-036-criteria
type: criteria
status: draft
links: [CAP-036]
title: Acceptance criteria for CAP-036 (battle command line)
ac-prefix: BCL
---

```gherkin
Feature: battle command line — run battles with commands that each end at once

  @BCL-001
  Scenario: Start a battle between the bots in folders
    Test-type: Integration
    Given folders that each hold a bot or a team
    When the player runs the start command with the folders and a game type
    Then the command SHALL answer when the battle has started, and the battle SHALL go on after the command has ended
    And the battle SHALL run on a Tank Royale server that is started for it
    And a folder that does not exist, or a game type that does not exist, SHALL be refused and start nothing

  @BCL-002
  Scenario: Ask how the battle goes
    Test-type: Integration
    Given a battle was started
    When the player runs the status command
    Then the answer SHALL tell the state of the battle, the round and the turn it has reached, and who takes part
    And it SHALL give the rank and scores of each participant as they were when the last round ended
    And the standings SHALL be empty until the first round has ended

  @BCL-003
  Scenario: Watch the battle in a browser
    Test-type: Integration
    Given a battle is running
    When the player opens the address the status command gives
    Then the web client SHALL open and show that battle
    And the address SHALL NOT work for a web page or a program that does not have its key

  @BCL-004
  Scenario: Stop the battle
    Test-type: Integration
    Given a battle is starting or running
    When the player runs the stop command
    Then the battle SHALL end, and the bots and the server that were started for it SHALL be stopped before the command answers
    And the command SHALL be refused when no battle is running

  @BCL-005
  Scenario: One battle at a time
    Test-type: Integration
    Given a battle is starting or running
    When the player runs the start command again
    Then it SHALL be refused
    And the running battle SHALL go on as before

  @BCL-006
  Scenario: Fetch the result with what ran
    Test-type: Integration
    Given a battle has ended
    When the player runs the result command
    Then the answer SHALL have the rank and scores of each participant
    And it SHALL have each bot's name, version, folder and a hash of the files in the folder, and for a team also of the files of its members
    And it SHALL have the Tank Royale version, the engine behavior version and the complete battle setup
    And the result SHALL still be given after the service has ended
    And while the battle runs the command SHALL answer that it is not finished, or with the wait option answer when it has ended

  @BCL-007
  Scenario: Answer with JSON and an exit code
    Test-type: Integration
    When any command has run
    Then it SHALL have written exactly one JSON document with the command, what came of it and a schema version
    And the document SHALL follow the JSON Schema that the program carries
    And it SHALL end with 0 when done, 1 when failed, 2 when refused or given bad input, and 4 when not finished
    And bad input SHALL be answered the same way and never with a question

  @BCL-008
  Scenario: Say why a battle did not start
    Test-type: Integration
    Given one of the bots cannot start
    When the player runs the start command
    Then the answer SHALL name the bot that did not connect and carry the last lines the bots wrote as errors
    And the bots that did start SHALL be stopped
    And a battle whose bots all connect SHALL carry no such problem

  @BCL-009
  Scenario: Keep others out
    Test-type: Integration
    Given the service runs
    Then it SHALL answer a request that comes from this computer, names the service as its host and has its key
    And it SHALL refuse a request without the key, one that names another host, and one from a web page
    And it SHALL NOT be reachable from another computer
    And the server of a battle SHALL refuse a client that does not have its secret

  @BCL-010
  Scenario: Leave no bots behind
    Test-type: Integration
    Given a battle is running
    When the service is killed, or the program that starts the bots is killed
    Then the bots that were started for the battle SHALL be stopped
    And when the program that starts the bots was killed, the status SHALL say that the battle failed and why
    And a command that is interrupted SHALL leave the battle running
```
