---
id: CAP-025-criteria
type: criteria
status: draft
links: [CAP-025]
title: Acceptance criteria for CAP-025 (classic-robots-through-the-bridge)
ac-prefix: CRB
---

```gherkin
Feature: classic-robots-through-the-bridge — Classic Robocode robots through the Robocode API bridge

  @CRB-001
  Scenario: The newest bridge that runs with this Tank Royale is kept only when it checks out
    Test-type: Unit
    Given the bridge's published releases on GitHub
    When the program plans and fetches the bridge
    Then it considers only published releases newer than the installed bridge, newest first, and for each reads only its `robocode-api-bridge-<version>.jar`, downloads it under a temporary name, compares its size and SHA-256 with what GitHub reports, asks it for its version and compatibility, and keeps the newest one whose minimum Tank Royale is no later than this one and whose compatible major is this one's
    And a release that needs a later or another major Tank Royale is passed over for the next older one, while a missing release, file or hash, a file that is too big, larger or smaller than reported, a wrong hash and a file that does not answer as that bridge version are refused with a plain message, leaving no file and an earlier good copy untouched, and an installed bridge newer than every release is not replaced

  @CRB-002
  Scenario: The bridge's documents are read by format
    Test-type: Unit
    Given the bridge's version, import and error documents of format 1, with fields this program does not know
    When the program reads them
    Then it finds the version and compatibility, the outcome, the bot root and each jar's path, hash, status, bots and error, and the error code and message, ignoring unknown fields
    And a document of another format, or text that is not one of these documents, is not taken as a result

  @CRB-003
  Scenario: An import makes the robots selectable for a battle
    Test-type: Unit
    Given an import into the program's own bot root
    When the import reports its bot root
    Then that bot root is among the bot root directories and enabled, whether it was missing, already there or disabled, and no other bot root directory changes
    And the bridge is started with the source, the program's own bot root and `--json`, with the Java generated bots start with, and after a bridge update a bot root imported before is imported again from its remembered sources, so its shared runtime library is the new bridge's

  @CRB-004
  Scenario: A bridge failure is told in plain words
    Test-type: Unit
    Given an error code the bridge reports, or one this program does not know
    When the program turns it into a message
    Then each known code, among them a missing full JDK, has its own message, and an unknown code has a general one that keeps the bridge's own message

  @CRB-005
  Scenario: A bridge problem is reported in the bridge's form, prefilled without private paths
    Test-type: Unit
    Given an import whose jars and errors may name folders on the person's computer
    When the person asks to report a problem
    Then the bridge's problem form opens with the bridge, Tank Royale and Java versions, the operating system, the robot jar's file name and SHA-256 and a short import summary filled in
    And no absolute path is in the address and the summary is bounded, so the person reviews short, private-free text in the browser before submitting

  @CRB-006
  Scenario: The maintainer's trial on Windows
    Test-type: Human
    Given the desktop program built from this change on Windows
    When the maintainer fetches the bridge, imports a folder of Classic robot jars that holds a team, and starts a battle with imported robots
    Then the robots join and fight, the team's members play as a team, and reporting a problem opens the prefilled form
```
