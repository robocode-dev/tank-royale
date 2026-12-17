# Tank Royale GUI CLI

Use the GUI CLI from a terminal or a coding agent to explore a development build with a temporary profile. Follow the [build and display setup for Windows, Linux, and WSL2](../DEVELOPMENT.md#gui-cli-and-window-tests). The launcher prints a JSON readiness message, then reads one command per line and prints one JSON response per command.

On macOS, build with `./gradlew :gui-cli:installDist` and start `./gui-cli/build/install/gui-cli/bin/gui-cli` from the repository root.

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

`inspect` lists visible windows, buttons and menu items, lists, combo boxes, tables, and text controls. It redacts password fields, values from components named for passwords, secrets, tokens, credentials or verification codes, and credentials in URL user info or sensitive query parameters. Use the reported names with `select NAME INDEX [INDEX ...]` to select zero-based list entries or one combo-box entry. For example, `select game.type 4` chooses the fifth game type. Use `screenshot ABSOLUTE_PATH` to render the active Swing window as a PNG. The image contains Swing content and may omit decorations drawn by the operating system. Use `--help` in the session to list commands. End the session with `stop` or close stdin. App logs go to stderr, and a session with a failed command exits with a nonzero status.

Use `activate NAME` to open a top-level menu or invoke a named button or menu item through Swing without moving the system pointer. Follow it with `inspect` to check the visible result.
