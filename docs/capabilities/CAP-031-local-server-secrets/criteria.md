---
id: CAP-031-criteria
type: criteria
status: draft
links: [CAP-031]
title: Acceptance criteria for CAP-031 (secrets of the local server)
ac-prefix: GSS
---

```gherkin
Feature: secrets of the local server — see, copy and renew them in the Swing client

  @GSS-001
  Scenario: See and copy the secrets
    Test-type: Integration
    Given the player has the Server Options open
    When the secrets of the local server are on
    Then the player SHALL be able to show and to copy the bot secret and the controller secret, each by itself
    And they SHALL be hidden until the player asks to see them, also after one of them has been copied
    And they SHALL be the ones a local server that is started with them asks for
    And nothing SHALL be shown or copied when the secrets are off or a remote server is used

  @GSS-002
  Scenario: Renew the secrets
    Test-type: Integration
    Given a local server runs with its secrets on
    When the player renews the secrets and confirms
    Then the bot secret and the controller secret SHALL both be new, and SHALL be hidden
    And the server SHALL start again without another question, let in those with the new secrets and refuse those with the old ones
    And the Swing client SHALL be able to connect to it
    And the new secrets SHALL be kept when the player leaves the Server Options with Cancel

  @GSS-003
  Scenario: Decide not to renew the secrets
    Test-type: Integration
    Given a local server runs with its secrets on
    When the player is asked to confirm new secrets and says no
    Then the secrets SHALL stay as they are, and the server SHALL keep running with them
```
