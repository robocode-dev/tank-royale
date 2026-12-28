---
id: CAP-032-criteria
type: criteria
status: draft
links: [CAP-032]
title: Acceptance criteria for CAP-032 (battle sounds)
ac-prefix: SND
---

```gherkin
Feature: battle sounds — hear the battle in the Swing client and on the page without installing anything

  @SND-001
  Scenario: Hear the battle in the Swing client without any files
    Test-type: Integration
    Given there are no sound files beside the jar
    When one of the six events happens in a battle that the Swing client shows
    Then the Swing client SHALL have a sound for it that Java can play
    And the player SHALL be able to turn off the sound of each kind of event
    And each sound SHALL have the same level, and the same volume setting SHALL mean the same, as on the page

  @SND-002
  Scenario: Use the player's own sounds
    Test-type: Integration
    Given the player has WAV files in the `sounds` folder where the Swing client is started
    When the Swing client loads the sounds
    Then a file there SHALL be used instead of the built-in sound with the same name
    And the built-in sound SHALL be used for each file that is missing or cannot be read

  @SND-003
  Scenario: Have the sounds in the jar once
    Test-type: Integration
    Given the finished jar of the Swing client
    When the build checks it
    Then it SHALL have each of the six sounds from `/sounds` exactly once, and no other sounds, or the build SHALL fail
    And the page SHALL get the same files from it

  @SND-004
  Scenario: Start the page with the sound setting of the Swing client
    Test-type: Integration
    Given the player has turned the sound on or off and set the volume in the Swing client
    When the player opens the page from there
    Then the page SHALL start with the sound on or off, and with the volume, as in the Swing client
    And a change of the sound on the page SHALL NOT change the Swing client's settings
    And a page that is opened without these settings SHALL start with the sound on

  @SND-005
  Scenario: Hear a battle in a new installation
    Test-type: Human
    Given a new installation with the default settings and no sound files
    When the maintainer watches a battle in the Swing client and then on the page
    Then the battle is heard in both, equally loud, at a volume that is comfortable
```
