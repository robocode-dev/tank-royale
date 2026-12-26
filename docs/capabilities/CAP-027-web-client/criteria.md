---
id: CAP-027-criteria
type: criteria
status: draft
links: [CAP-027]
title: Acceptance criteria for CAP-027 (web client)
ac-prefix: WEB
---

```gherkin
Feature: web client — watch a live battle in the browser

  @WEB-001
  Scenario: Open the web client from the Swing client
    Test-type: Integration
    Given the Swing client uses a server, on this computer or elsewhere, with or without a secret
    When the player chooses to open the web client in the Battle menu
    Then a page SHALL open in the player's browser in the language of the Swing client
    And the page SHALL be given the address and secret of that server, and SHALL connect to the server directly
    And the page SHALL be told when the Swing client begins to use another server

  @WEB-002
  Scenario: Show a live battle turn by turn
    Test-type: Integration
    Given the page is connected to a server
    When a battle is played
    Then the page SHALL show the bots, bullets, names and energy of each turn, the round and the turn number
    And it SHALL show the hits, collisions and destroyed bots of the turn
    And it SHALL start over with each round and show the results when the battle ends

  @WEB-003
  Scenario: Open the page in the middle of a battle
    Test-type: Integration
    Given a battle began before the page connected to the server
    When the next turn is played
    Then the page SHALL show the battle in an arena of the right size with the names of the bots

  @WEB-004
  Scenario: Say why no battle is shown
    Test-type: Integration
    Given the page is open
    When no battle is running, the server cannot be reached or the server refuses the secret
    Then the page SHALL say which of them it is
    And it SHALL connect by itself when a server that could not be reached is back
    And it SHALL NOT try again by itself with a secret that was refused

  @WEB-005
  Scenario: Leave the battle to the browser
    Test-type: Integration
    Given a page is open
    When the page begins to show live battles
    Then the Swing client SHALL neither draw the battle nor play its sounds, and SHALL say where the battle is shown
    And the player's sound settings SHALL NOT change
    And the battle and its sounds SHALL be back in the Swing client within a few seconds after the page is closed
    And a recorded battle played in the Swing client SHALL be shown there, also while a page is open

  @WEB-006
  Scenario: Keep other pages and computers out
    Test-type: Integration
    Given the Swing client serves the web client
    When a request comes from a page the Swing client did not open, or from another computer
    Then it SHALL NOT be given the address or secret of the server
    And it SHALL NOT be able to decide where the battle is shown
    And no files other than those of the web client SHALL be served

  @WEB-007
  Scenario: Show the battle in one place at a time
    Test-type: Integration
    Given the battle is shown on a page
    When the player chooses to show it in the Swing client, or another page begins to show it
    Then the first page SHALL stop drawing, stop its sounds and leave the server
    And it SHALL say that the battle is shown elsewhere and offer to show it there again

  @WEB-008
  Scenario: Watch a battle that moves well
    Test-type: Human
    Given a battle at normal speed on a computer that can show 3D
    When the player watches it from above, from the side and from behind a bot
    Then the picture SHALL move smoothly and the sounds SHALL come with what is seen
    And the battle SHALL look and sound as decided for the web client
```
