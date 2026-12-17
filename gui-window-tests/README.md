# Desktop window tests

See the [build and display setup for Windows, Linux, and WSL2](../DEVELOPMENT.md#gui-cli-and-window-tests) for the commands to run the test. It activates named Swing controls in the real Tank Royale window through the development CLI.

The About test opens the dialog through the Help menu, checks for OK, dismisses it, and verifies that the main window remains visible. The local battle test uses a temporary profile and copies of the four bundled Java bots. It starts an extra Walls process to test the TwinDuel limit above capacity. The test checks that an empty Custom roster cannot start, runs a one-round Custom battle, and verifies all four result rows. It also checks that TwinDuel keeps Start Battle disabled with three or five selected bots and enables it with four. Both tests run separately from the normal Gradle test task.

To check About failure diagnostics, add `-PfailAboutAssertion=true`. The About test should fail with the dialog still open and write its image and session logs to `gui-window-tests/build/window-test-diagnostics/`. A battle-test failure writes `battle-failure.png` and session, server, and bot logs below `gui-window-tests/build/window-test-diagnostics/local-battle/`. Gradle writes the test report to `gui-window-tests/build/reports/tests/windowTest/`.
