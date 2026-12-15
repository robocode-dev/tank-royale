# Desktop window tests

Run `./gradlew :gui-window-tests:windowTest` on a graphical desktop. On Windows, use `gradlew.bat :gui-window-tests:windowTest`. On Linux CI with a virtual display, run `xvfb-run -a ./gradlew :gui-window-tests:windowTest`. The test activates named Swing controls in the real Tank Royale window through the development CLI.

The test opens About through the Help menu, checks for OK, dismisses the dialog and verifies that the main window remains visible. It uses a temporary profile and checks that the session and profile are gone afterward. The window test runs separately from the normal Gradle test task.

To check failure diagnostics, add `-PfailAboutAssertion=true`. The test should fail with the About dialog still open and write its image and session logs to `gui-window-tests/build/window-test-diagnostics/`. Gradle writes the test report to `gui-window-tests/build/reports/tests/windowTest/`.
