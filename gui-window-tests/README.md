# Desktop window tests

See the [build and display setup for Windows, Linux, and WSL2](../DEVELOPMENT.md#gui-cli-and-window-tests) for the commands to run the test. It activates named Swing controls in the real Tank Royale window through the development CLI.

The test opens About through the Help menu, checks for OK, dismisses the dialog and verifies that the main window remains visible. It uses a temporary profile and checks that the session and profile are gone afterward. The window test runs separately from the normal Gradle test task.

To check failure diagnostics, add `-PfailAboutAssertion=true`. The test should fail with the About dialog still open and write its image and session logs to `gui-window-tests/build/window-test-diagnostics/`. Gradle writes the test report to `gui-window-tests/build/reports/tests/windowTest/`.
