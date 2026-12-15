# Tank Royale GUI CLI

Use the GUI CLI from a terminal or a coding agent to explore a development build. It requires an active graphical desktop and moves the mouse pointer when it clicks a control. Each session starts Tank Royale with a temporary profile.

Build the launcher with `./gradlew :gui-cli:installDist`. Run `gui-cli/build/install/gui-cli/bin/gui-cli` on Linux or macOS, or `gui-cli\build\install\gui-cli\bin\gui-cli.bat` on Windows. The launcher prints a JSON readiness message, then takes one command per line and prints one JSON response per command.

```text
inspect
click menu.help
inspect
click item.about
inspect
click about.ok
inspect
stop
```

`inspect` lists visible windows and their visible buttons and menu items. A named control can be clicked when it is visible and enabled. Use `screenshot ABSOLUTE_PATH` to render the active Swing window as a PNG. The image contains Swing content and may omit decorations drawn by the operating system. Use `--help` in the session to list commands. End the session with `stop` or close stdin. App logs go to stderr, and a session with a failed command exits with a nonzero status.

Use `activate NAME` to open a top-level menu or invoke a named button or menu item through Swing without moving the system pointer. Follow it with `inspect` to check the visible result.
