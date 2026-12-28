---
id: CAP-027-criteria
type: criteria
status: draft
links: [CAP-027]
title: Acceptance criteria for CAP-027 (web client)
ac-prefix: WEB
---

```gherkin
Feature: web client — watch live and recorded battles in the browser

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

  @WEB-006
  Scenario: Keep other pages and computers out
    Test-type: Integration
    Given the Swing client serves the web client
    When a request comes from a page the Swing client did not open, or from another computer
    Then it SHALL NOT be given the address or secret of the server, or the recording that is played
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

  @WEB-009
  Scenario: Play a recorded battle
    Test-type: Integration
    Given a recording made by Tank Royale, compressed or not
    When the player chooses it on the page or drops it there
    Then the page SHALL play it with the names of the bots, the rounds and the turn numbers, and show the results at the end
    And a recording that ends without results SHALL be played as far as it goes
    And a recording that does not say how large the arena is, because it began during the battle, SHALL be shown in an arena of the usual size, or a larger one if the bots have been outside it
    And neither a server nor the Swing client SHALL be needed once the page is open

  @WEB-010
  Scenario: Decide which turn of a recording is shown
    Test-type: Integration
    Given the page plays a recording
    When the player pauses, steps one turn forward or back, changes the speed or goes to a turn on the timeline
    Then the page SHALL do so, and the battle SHALL look the same at a turn whether it is played to or gone to
    And the timeline SHALL show where each round begins and where bots were destroyed
    And turns that are jumped over SHALL NOT be heard

  @WEB-011
  Scenario: Say why a file is not played
    Test-type: Integration
    Given the page shows a battle or a message
    When the player opens a file that is not a recording, is damaged or is too large
    Then the page SHALL say so
    And it SHALL go on showing what it showed before

  @WEB-012
  Scenario: Leave the live battle while a recording plays
    Test-type: Integration
    Given the page shows a live battle
    When the player opens a recording on the page
    Then the live battle SHALL be back in the Swing client within a few seconds
    And the page SHALL show live battles again when the player chooses it

  @WEB-013
  Scenario: Watch a recording that moves well
    Test-type: Human
    Given a recording on a computer that can show 3D
    When the player plays it and drags the timeline
    Then the picture and the sounds SHALL be as in a live battle
    And the battle SHALL follow the timeline without noticeable delay

  @WEB-014
  Scenario: Drop a recording on the Swing client
    Test-type: Integration
    Given the window of the Swing client is open
    When the player drops a recording on it
    Then the recording SHALL be played in the Swing client as if it had been chosen in the Battle menu
    And another kind of file SHALL NOT be played, and the player SHALL be told why

  @WEB-015
  Scenario: Play the recording of the Swing client on the page
    Test-type: Integration
    Given the Swing client plays a recording
    When the player opens the web client, or a page already shows the battles
    Then the page SHALL play the same recording from the same turn, and SHALL be paused if it was paused
    And the Swing client SHALL neither draw it nor play its sounds, SHALL say where it is shown, and SHALL NOT control it
    And the Swing client SHALL go on from the turn the page had reached, paused if it was paused there, when it gets the recording back
    And a recording the page cannot play SHALL stay in the Swing client, and the page SHALL say why

  @WEB-016
  Scenario: Read what a bot writes
    Test-type: Integration
    Given the page shows a live battle or a recording
    When the player opens the console of a bot
    Then the page SHALL show what the bot has written to its standard output and its error output, with the turn it was written in, the rounds and where the bot was destroyed
    And the colors and styles of the text SHALL be read as in the Swing client
    And the console SHALL say where the text begins if the page or the recording began during a round
    And the consoles of three bots SHALL be able to be open at once, and the player SHALL be told when another one is closed to make room
    And the player SHALL be able to copy and clear the text
    And what a bot writes SHALL NOT become a part of the page in any other way than as text

  @WEB-017
  Scenario: Read while the bot goes on writing
    Test-type: Integration
    Given a console with more text than can be seen
    When the bot writes more
    Then the newest line SHALL be kept in view while the player is at the end of the text
    And what the player is reading or has marked SHALL stay in place, until the player is back at the end or no longer marks it
    And the text that is kept of each bot SHALL have a limit, and the oldest SHALL be removed first

  @WEB-018
  Scenario: Read what a bot wrote in a recording
    Test-type: Integration
    Given the console of a bot is open while the page plays a recording
    When another turn is shown, by playing, stepping or going to it
    Then the console SHALL show what the bot had written until and with that turn, and nothing from later turns

  @WEB-019
  Scenario: Read and watch at the same time
    Test-type: Human
    Given a battle where bots write a lot
    When the player has consoles open and watches the battle
    Then the text, the events and the properties SHALL be easy to read and follow
    And the battle SHALL still move smoothly and SHALL NOT be covered

  @WEB-020
  Scenario: See the events of a bot
    Test-type: Integration
    Given the console of a bot is open
    When the player chooses to see the events
    Then the page SHALL show one line for each event that concerns the bot, with the turn, the name of the event as the bot sees it and its most important values, by the same rules as in the Swing client
    And all the fields of an event SHALL be shown below its line when the player clicks on it, until the player clicks on it again
    And the player SHALL be able to hide kinds of events, and the event that comes every turn SHALL be hidden at first
    And the player SHALL be able to copy the events with all their fields, and to clear them
    And names and values SHALL NOT become a part of the page in any other way than as text and colors

  @WEB-021
  Scenario: Follow the events of a bot
    Test-type: Integration
    Given the page shows the events of a bot
    When another turn is shown, in a live battle or in a recording
    Then the events SHALL be those until and with that turn, and nothing from later turns
    And the newest event SHALL be kept in view while the player is at the end of the list
    And an event the player has opened SHALL stay open and in place until the player goes to the end of the list, or back before the event
    And the turns that are kept of a live battle SHALL have a limit, and the oldest SHALL be removed first

  @WEB-022
  Scenario: See the properties of a bot
    Test-type: Integration
    Given the console of a bot is open
    When the player chooses to see the properties
    Then the page SHALL show the same properties as the Swing client, with their values in the turn that is shown
    And a bot that is destroyed SHALL be shown with its last values, and the page SHALL say that it was destroyed

  @WEB-023
  Scenario: Use a server over an encrypted connection
    Test-type: Integration
    Given a remote server that is reached through a proxy with a certificate that is trusted
    When the player adds its `wss` address in the Swing client, with or without a port and with or without a path, and uses it
    Then the Swing client and the page SHALL both connect to it over the encrypted connection and show its battle
    And both SHALL use the secret of that server, however the port is written
    And the port SHALL be 443 for a `wss` address without one, and 7654 for a `ws` address without one
    And addresses that were saved before SHALL work without being changed

  @WEB-024
  Scenario: Refuse a server whose certificate is not trusted
    Test-type: Integration
    Given a remote server with a `wss` address
    When its certificate is not trusted, or belongs to another address
    Then neither the Swing client nor the page SHALL connect to it, and nothing SHALL offer to connect anyway
    And the Swing client SHALL say that the certificate is the reason, and SHALL NOT say so when there is another reason
    And the page, which cannot know the reason, SHALL name the certificate as a possible one

  @WEB-026
  Scenario: Say on the page that it is experimental, and ask for feedback
    Test-type: Integration
    Given the page is open
    When it shows a battle, or no battle is shown
    Then it SHALL say that it is experimental, and SHALL have a link to the form for feedback about it
    And the link SHALL open in a new tab, so that the battle goes on
    And the address of the link SHALL have the version of Tank Royale when it is known, but no address of a server, secret or name of a bot

  @WEB-027
  Scenario: Say in the Swing client that the page is experimental, and ask for feedback
    Test-type: Integration
    Given the Swing client in any of its languages
    When the player looks in its menus
    Then the command that opens the page SHALL be marked as experimental
    And a command for feedback about the page SHALL open the same form with the version of Tank Royale

  @WEB-028
  Scenario: Ask for a click when the browser keeps the sound off
    Test-type: Integration
    Given a battle is shown on the page with the sound turned on
    When the browser allows no sound because the player has not touched the page yet
    Then a button over the battle SHALL ask the player to click for sound
    And it SHALL go away when there is sound, when the player turns the sound off and when no battle is shown
```
