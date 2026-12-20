---
id: P-008
type: plan
status: draft
links: [G-001, G-004, CAP-010, CAP-017]
title: Automated desktop GUI tests
---

# Automated desktop GUI tests

Give maintainers a repeatable way to catch regressions in the desktop workflows people use to start battles and participate in Rumble. The campaign serves [learning through competition](../goals/G-001-programming-game-for-learning-and-competition.md) and [participating in Rumble without administering it](../goals/G-004-simple-rumble-participation.md). This campaign predates the draft 2.0 vision.

## Starting point and scope

The GUI module already tests resources, settings and individual Swing components. For example, the TwinDuel dropdown test selects a game type on Swing's event dispatch thread and checks the preset. The campaign adds tests that open a desktop window and drive user-visible controls. Keep the existing fast tests in the normal test task and run the window tests separately. Use the existing JVM test stack and assess AssertJ Swing against the [test framework criteria](../capabilities/CAP-010-test-framework-stack/criteria.md) during the trial.

Use a temporary profile, bundled or test-owned bots, and deterministic test data. Exercise the real window with local services where the result depends on their integration. Use fixtures at the Rumble network boundary and keep live GitHub authentication and public submissions outside this suite. Native package installation and detailed arena rendering remain outside the initial campaign.

## Milestones

| ID | Milestone | Depends on | Exit criterion | Status | Evidence |
|---|---|---|---|---|---|
| M-041 | Prove visible-window testing locally and in CI | None | A documented Gradle command opens an application window, uses a named control to open and dismiss a dialog, and verifies the visible result. Run it on Windows and one hosted runner with a display. Ten consecutive executions on each environment pass without retries. A deliberately broken assertion fails the command and produces a screenshot and logs. A missing display is reported explicitly. The test stops its application and leaves no running processes or changes in the normal user profile. | done | [The documented Gradle command](../../DEVELOPMENT.md#gui-cli-and-window-tests) passed 10 consecutive Windows runs on 2026-12-17; each run checked application exit and temporary-profile cleanup. An intentional assertion failure produced a screenshot and session logs, and forced headless mode reported that a graphical display is required. Local evidence is in `gui-window-tests/build/windows-evidence-20261217/`. Linux passed 10 consecutive runs and the diagnostic check in [the hosted workflow](https://github.com/robocode-dev/tank-royale/actions/runs/50094879607). |
| M-042 | Verify starting and completing a local battle | M-041 | From the desktop, select bundled bots, start a short battle against a local server, and observe results. Verify that starting with an invalid selection is prevented and that TwinDuel controls enforce the roster requirement. Record the visible assertions and run the scenarios through the same command locally and in CI. | done | The Windows window tests passed. New Battle booted four bundled bots, disabled Start Battle when all bots were removed, and showed all four results with shared ranks for tied scores. TwinDuel enabled Start Battle with four selected bots and disabled it with three or five. On commit `6de544bc5`, the [hosted Linux workflow](https://github.com/robocode-dev/tank-royale/actions/runs/50646426918) passed ten consecutive runs and verified the expected diagnostics after an intentional failure. |
| M-043 | Verify representative Rumble desktop journeys | M-041 | Against fixed local responses, open the Rumble menu, browse and download a test bot into a temporary directory, and start and stop a fixture-backed contribution session from the GUI. A failed catalog response displays an error and allows recovery. The tests verify the downloaded files and session state. The suite passes with public endpoints unavailable and requires no account or credential. | todo | Pending |
| M-044 | Integrate the suite into routine verification | M-042, M-043 | A dedicated CI job reports results and preserves failure diagnostics. The documented commands let another maintainer reproduce a failure locally. Record the platform coverage and remaining manual checks. Before recommending a required check, show ten consecutive hosted runs without retries and measure runtime against a five-minute test execution budget, separate from environment and dependency setup. | todo | Pending |

## Trial and stopping point

The biggest uncertainty is whether real Swing input and window focus behave predictably on a hosted display. The first milestone tests that assumption with a single dialog before investing in battle or Rumble fixtures. If either environment misses the repeatability target or cannot provide actionable failure evidence, pause expansion and compare a smaller window smoke test plus existing component tests with a dedicated desktop runner. Choose a wider suite only after the trial establishes that it can be maintained.

A suite could open every screen and still miss a broken user workflow. Verify outcomes a user can recognize, including a battle result, downloaded files, and a stopped session. Use control identifiers and state-based waits so the suite can survive translated labels and ordinary layout changes.
