# Contribute battles

Contributing means that your computer plays ranked battles between the Rumble's bots and sends the results. You do not need to own a bot. [Sign in with GitHub](gui.md#github-account) first.

> **Safety.** The bots are other people's code, and a session in the desktop program or the command line runs them with your rights on your computer, where they can read and change your files. Review by moderators does not make them safe. To keep them away from your files, [run in the container](#run-in-the-container).

## From the desktop program

Open **Rumble > Contribute battles**.

<ThemeImage
  dark-src="/images/gui/dark/rumble-contribute.png"
  light-src="/images/gui/light/rumble-contribute.png"
  alt="Contribute battles"
/>

- **Which bots:** all bots, prefer your chosen bots, or only battles with your chosen bots.
- **Formats:** 1v1, TwinDuel and melee.
- **How long:** a number of battles, or until you stop it.
- **How the running session shows itself:** an icon in the system tray (or its own window where there is no tray), a small window, or only on this screen.
- **When Tank Royale closes:** what happens to a session that Tank Royale started.

Press **Start**. The first time, the program asks to fetch the Rumble program from the Tank Royale release on GitHub and checks it before it is used. The session runs as a program of its own, so you can keep using Tank Royale meanwhile. A bot needs its language runtime on your computer (Java, .NET, Python or Node.js). The session sets up Python for Python bots, and leaves out a bot that does not start.

<ThemeImage
  dark-src="/images/gui/dark/rumble-contribute-running.png"
  light-src="/images/gui/light/rumble-contribute-running.png"
  alt="A session running"
/>

While it runs you can **Pause**, **Stop after battle** or **Stop now**. **Keep running after Tank Royale closes** lets the session continue on its own. Results are sent between battles and at the end.

<ThemeImage
  dark-src="/images/gui/dark/rumble-contribute-done.png"
  light-src="/images/gui/light/rumble-contribute-done.png"
  alt="A finished session"
/>

**Kept** counts the battles whose result was recorded. **Not kept** counts battles that did not complete. **Accepted** results are the ones the Rumble has confirmed.

## Results and queue

**Rumble > Results and queue** shows what your computer holds and what happened to each batch it sent. A result that is not yet sent is kept on your computer and sent by the next session.

<ThemeImage
  dark-src="/images/gui/dark/rumble-results.png"
  light-src="/images/gui/light/rumble-results.png"
  alt="Results and queue"
/>

Accepted results appear on the [dashboard](https://robocode-dev.github.io/rumble-data/). See [when rankings update](index.md#when-rankings-update).

## From the command line

Download `robocode-tankroyale-rumble-cli-<version>.jar` from the [Tank Royale release](https://github.com/robocode-dev/tank-royale/releases) and run it with `java -jar`:

```shell
rumble login                 # shows a code and an address to open
rumble login --finish
rumble register
rumble contribute --battles 5
rumble session status        # from another terminal
```

`rumble contribute` runs until the battle count is reached, or until Ctrl+C. The first Ctrl+C finishes the running battle; a second ends it at once. `--bot`, `--mode` and `--format` choose what to play. Run `rumble contribute --help` for all options.

## Run in the container

The container client runs the battles with every language runtime inside a container, with the bots kept away from your files. It needs Docker or Podman, not any runtimes on your computer. Use the client ID that **GitHub Account** shows, and follow the [quickstart of the rumble-client repository](https://github.com/robocode-dev/rumble-client#quickstart-docker-recommended), which is the full and current description.

## Troubleshooting

| Problem | What to do |
|---------|------------|
| The screen says it cannot read the bot catalog | GitHub limits requests without sign-in. Wait a while and open the screen again. |
| The sign-in could not be renewed | Sign out and in again under **GitHub Account**. |
| A bot does not start | Install or update the language runtime it needs. The session leaves such a bot out. |
| The engine version differs | Update Tank Royale (or pull the newest container image) and try again. |

Report anything else in the [Rumble feedback form](https://github.com/robocode-dev/tank-royale/issues/new?template=rumble_feedback.yml), without any secret in it.
