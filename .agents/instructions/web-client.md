# Web Client

<!-- KEYWORDS: web client, web-ui, browser, Safari, WebKit, Chrome, Edge, Firefox, Playwright, check-browsers, macOS, 3D, sound, AudioContext, page -->

The web client is in `web-ui/client`. Its design is in `docs/capabilities/CAP-027-web-client/design.md`.

## Check every change in three engines

A change to the page is tried in a Chromium browser, in Firefox and in WebKit before it is handed over. WebKit is the engine of Safari, and it is the only way to get near Safari without a Mac. It has found faults the other two did not show.

| What | How |
|---|---|
| Unit tests of the page | `npm test` in `web-ui/client` |
| A real battle and a recording in real browsers | `node scripts/check-browsers.mjs msedge firefox webkit` in `web-ui/client`. Build the web client, the server and the Java sample bots first. |
| A battle started with the command line | `node scripts/check-command-line.mjs` in `web-ui/client` |
| The same on macOS | The workflow `Web client browser test` runs the check in WebKit, Chrome and Firefox on every push and pull request, and keeps the pictures as an artifact |

`firefox` and `webkit` are the browsers Playwright installs: `npx playwright-core install firefox webkit` in `web-ui/client`. Installing one can remove Playwright browsers of other versions that no project on the computer uses any more.

Look at the pictures in `web-ui/client/out` after a run. A check that passes says nothing about how the page looks.

## What the check cannot tell

- **WebKit is not Safari.** It is newer than the Safari on an older Mac, and it has none of Safari's settings and extensions. A fault that only Safari has is found by a person with a Mac.
- **No sound outside macOS.** Playwright's WebKit for Windows and Linux has no `AudioContext`. The page must work without it, and the check skips the sound there. Sound in WebKit is checked in the macOS workflow only.
- **Speed means nothing on a hosted machine.** It has no graphics card, so the pictures per second the check prints say nothing about a real computer. Whether a battle runs smoothly is judged on a real computer.
- **Nobody hears the sound.** The check knows that the sound has started, and not how it sounds.
- **Gestures on a trackpad** are not tried.

The check is sometimes wrong about a bot that is destroyed just as it is looked at. Run it again before looking for a fault.

## Rules

- The page must keep working in a browser that lacks something, such as sound or 3D. It says what is missing and shows the rest.
- Never add a browser sniff. Ask whether the feature is there.
