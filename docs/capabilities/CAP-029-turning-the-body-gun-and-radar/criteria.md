---
id: CAP-029-criteria
type: criteria
status: draft
links: [CAP-029]
title: Acceptance criteria for CAP-029 (turning the body, gun and radar)
ac-prefix: TURN
---

```gherkin
Feature: turning the body, gun and radar — parts that carry each other and turn with their own motors

  @TURN-001
  Scenario: Turn each part by what carries it and by its own motor
    Test-type: Unit
    Given a bot asks for a turn of its body, gun and radar
    When the server turns them
    Then each part SHALL turn by what the part below turned plus what its own motor turned
    And the motor of a gun that is independent of the body SHALL also turn the opposite of the body's turn
    And the motor of a radar that is independent of the gun SHALL also turn the opposite of what the gun's motor turned
    And the motor of a radar that is independent of the body SHALL also turn the opposite of the body's turn, unless the radar follows a gun that is independent of the body
    And the turn rates of the gun and radar in the bot's state SHALL be what their motors turned

  @TURN-002
  Scenario: Let the compensation use the motor
    Test-type: Unit
    Given a bot asks for a turn of its body, gun and radar
    When the server turns them
    Then no motor SHALL turn more than its highest turn rate, including the compensation
    And a bot that stands still with its parts locked together and turned the same way at full speed SHALL sweep its radar 75 degrees
    And the radar SHALL scan the whole angle it was turned, whichever motors turned it

  @TURN-003
  Scenario: Leave room for the compensation in the Bot APIs
    Test-type: Unit
    Given a bot has not set a lower maximum turn rate
    When it asks for a gun or radar turn rate in the Java, .NET, Python or TypeScript Bot API
    Then up to 30 degrees SHALL be sent for the gun and up to 75 for the radar
    And the turn rate the bot reads SHALL be at most 20 for the gun and 45 for the radar
    And a lower maximum that the bot has set SHALL limit what is sent

  @TURN-004
  Scenario: Count only the turn that the bot asked for
    Test-type: Unit
    Given a bot has asked the gun or radar to turn a number of degrees in the Java, .NET, Python or TypeScript Bot API
    When a turn has passed
    Then the remaining turn SHALL be reduced by how much of the requested turn the server tells it made
    And if the server does not tell it, the remaining turn SHALL be reduced by how far the part turned beyond what it was carried without compensating, with the settings for independence that the bot sent last before the tick arrived
    And a turn that was made while the bot was stopped SHALL count when the bot resumes

  @TURN-005
  Scenario: Tell the bot how much of its turn was made
    Test-type: Unit
    Given a bot asks for a turn of its gun and radar
    When the server has turned them
    Then the bot's tick SHALL tell how much of the requested turn of the gun and of the radar was made, which is what the motor turned less what it turned to compensate
    And it SHALL tell 0 for a bot that was disabled when the turn began
```
