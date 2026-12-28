# Recording and replaying battles

The GUI can record battles automatically and replay saved recordings later.

## Recording battles

Enable auto-recording with the **Recording** toggle in the **Start Battle** dialog:

<ThemeImage
  dark-src="/images/gui/dark/recording.png"
  light-src="/images/gui/light/recording.png"
  alt="Recording"
/>

When enabled, each battle is saved to its own recording file in the `recordings` directory under your user data
directory.

- **Windows:** `%LOCALAPPDATA%\Robocode Tank Royale\recordings`
- **macOS:** `~/Library/Application Support/Robocode Tank Royale/recordings`
- **Linux:** `~/.config/robocode-tank-royale/recordings`

For more about user data locations and the recordings directory, see
[User data locations](user-data-locations.md).

## Replaying battles

Open recorded battles with **Battle → Replay from File...**:

<ThemeImage
  dark-src="/images/gui/dark/replay-from-file.png"
  light-src="/images/gui/light/replay-from-file.png"
  alt="Replay from File"
/>

The file dialog opens in the recordings directory within your user data folder.

<ThemeImage
  dark-src="/images/gui/dark/select-replay-file.png"
  light-src="/images/gui/light/select-replay-file.png"
  alt="Select replay file"
/>

Click **Open** to start playback:

<ThemeImage
  dark-src="/images/gui/dark/replay.png"
  light-src="/images/gui/light/replay.png"
  alt="Replaying"
/>

You can also drop a recording on the window to play it.

The timeline shows battle progress and bot deaths, marked by skulls. Click anywhere on the timeline to jump directly to
that turn.

Replay controls match the live battle controls for pause or resume, stepping, and stopping.

## Replaying in the browser

Choose **Battle → Open in Browser (experimental)** while the GUI plays a recording to see it in 3D in your web browser. The page goes on
from the same turn:

<ThemeImage
  dark-src="/images/gui/dark/browser-replay.png"
  light-src="/images/gui/light/browser-replay.png"
  alt="A recorded battle in the browser"
/>

Drag the timeline to go to any turn. Each line across it shows where a new round begins, and each skull is a turn where a bot
was destroyed. Click on a skull to go to that turn.

| Key                | What it does              |
|--------------------|---------------------------|
| **Space**          | Plays and pauses          |
| **←** and **→**    | One turn back and forward |

The recording is controlled on the page while it is shown there. Click **Show the battle here** in the GUI, or close the
page, and the GUI goes on from the turn you had reached.

You can also open a file directly on the page. Click **Open Recording**, or drop the file on the page. What the GUI shows
then goes on in the GUI. Click **Back to the Battle in Tank Royale** to see it on the page again.

The page plays the file on your own computer and does not send it anywhere.
