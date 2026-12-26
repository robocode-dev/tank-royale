# Sketch of the web client

A clickable sketch of the Tank Royale web client, with a 3D battle view and pages for playing, watching, studying a battle, bots and the Rumble. Open `tank-royale-web-sketch.html` in a browser. It is one file and needs no server.

The sketch shows how the web client should look, sound and feel. It is not the start of the product: the code is compact, has no unit tests and is not part of the Gradle build. The [3D view decision](../../docs/decisions/ADR-066-web-battle-view-renders-in-3d.md) describes the look, and the [plan](../../docs/plans/P-009-web-first-battles.md) describes the work.

## Theme and battle indicator

The sketch has the dark and the light theme of the Swing client, with the same colours. It follows the system until the viewer chooses one at the top of the page. The battle itself is dark in both themes, as in the Swing client. The battle indicator (REC, LIVE or REPLAY, round and turn) and the skulls on the timeline are taken over from the Swing client, where Jan Durovec designed them. As there, LIVE is red while the battle is recorded and blue when it is not, a skull marks each turn where a bot was destroyed, and the skull that ends the round is bright. In the sketch a click on a skull goes to that turn.

## What is not real

- Every battle is the same recorded melee round with 20 sample bots, whatever is chosen on the Play page.
- The console text is made up from battle events, except the line that says the bot is connected, because the sample bots write nothing else. The events and nearly all properties come from the recording, rounded to one or two decimals.
- Breakpoint mode does nothing, and the debug graphics are a sample drawing.
- The Rumble numbers are invented.
- It never connects to a server, and some buttons only say that the sketch stops there.

## Bot console

Each bot has a console with the same three tabs as in the Swing client: what the bot writes, its properties, and its events. The web client may show them differently. Events are one line each until they are opened, and kinds of events can be hidden.

What the tabs contain is described once, in [`bot-console.json`](../../lib/look/src/main/resources/bot-console.json): which events concern a bot, what they are called seen from that bot, which fields they have and in what order, the list of properties, and the 16 ANSI colours for the dark and the light theme. The Swing client reads the same file. Both read it when they are built or started, and nothing is written to it during a battle. `console.js` turns the rules into data and knows nothing about how the page looks.

On 2026-12-25 the rules for events were compared with the events tab of the Swing client, build 1.6.0, on the whole recording and for all 20 bots. The 283,773 lines of text were the same, apart from how whole numbers are written (`100.0` in the Swing client and `100` here) and with bot names left out. All nine event types occurred. That build still had the rules written in Kotlin.

## Benchmark

The Benchmark page measures how fast a computer draws the battle. Close other programs, press **Run benchmark** and leave the page open for about a minute. Then take a screenshot or press **Copy result**.

It plays the busiest nine seconds of the battle from above, from the side and from behind one bot, with and without shadows, and also the whole battle at the fastest playback, where turns are skipped. Every test warms up for a second, shows the battle for six seconds and then times the drawing by itself for two seconds. The picture is always drawn at 1920x1080 or 2560x1440, whatever the size of the screen, so computers can be compared.

| Column | Meaning |
|---|---|
| FPS | Frames shown per second. It cannot be higher than the screen's refresh rate, and Safari may halve it in low power mode. |
| 95% of frames within | Time between two frames, leaving out the slowest five percent. |
| Drawing takes | Time to draw one frame and wait for the graphics card, also leaving out the slowest five percent. It is measured on many frames in a row that are not shown, so waiting for the screen does not count. A fast graphics card may slow itself down to save power, so small differences here mean little. |
| Limit | The [limits set for the 3D view](../../docs/analysis/AN-030-3d-engine-for-the-battle-view.md): 30 FPS at 1920x1080 without shadows for a low-end laptop, and 60 FPS at 2560x1440 with shadows for a desktop. |

Only the battle view is measured, without the names above the bots, the consoles and the sound.

## Shadows on slow computers

While a battle is shown, the sketch turns shadows off by itself if more than five percent of the frames in three seconds take longer than about 1/30 second. It says so, and the viewer can turn them on again under **Show**. After that the choice stands until the page is loaded again. The benchmark is not affected, because each of its tests sets shadows itself.

## Build and check

```bash
npm ci
npm run build
npm run check
```

The checks click through the sketch in Microsoft Edge and Google Chrome. Set `BROWSER_2` to the path of another Chromium-based browser to use it instead of Chrome. Pictures are written to `out/`.

| File | Content |
|---|---|
| `app.js`, `app.css` | Pages and controls |
| `scene.js` | The 3D battle view |
| `bench.js` | The benchmark page |
| `console.js` | Reads the description of what a bot's console contains |
| `sound.js`, `../sounds/` | Playback, and MP3 copies of version 1.1.0 of the [sounds](https://github.com/robocode-dev/sounds) |
| `data.b64` | The recorded battle, compressed. `prep.mjs` makes it from a recording. |
| `licenses/` | Licences of Three.js and the Saira fonts, which are included in the HTML file |
