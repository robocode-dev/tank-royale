# Sketch of the web client

A clickable sketch of the Tank Royale web client, with a 3D battle view and pages for playing, watching, studying a battle, bots and the Rumble. Open `tank-royale-web-sketch.html` in a browser. It is one file and needs no server.

The sketch shows how the web client should look, sound and feel. It is not the start of the product: the code is compact, has no unit tests and is not part of the Gradle build. The [3D view decision](../../docs/decisions/ADR-066-web-battle-view-renders-in-3d.md) describes the look, and the [plan](../../docs/plans/P-009-web-first-battles.md) describes the work.

## What is not real

- Every battle is the same recorded melee round with 20 sample bots, whatever is chosen on the Play page.
- The console text is derived from battle events, not from what the bots wrote.
- The Rumble numbers are invented.
- It never connects to a server, and some buttons only say that the sketch stops there.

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
| `sound.js`, `sounds/` | Playback, and MP3 copies of version 1.1.0 of the [sounds](https://github.com/robocode-dev/sounds) |
| `data.b64` | The recorded battle, compressed. `prep.mjs` makes it from a recording. |
| `licenses/` | Licences of Three.js and the Saira fonts, which are included in the HTML file |
