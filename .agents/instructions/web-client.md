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
| The same on macOS | Start the workflow `Web client browser test` by hand: `gh workflow run "Web client browser test"`. It runs the check in WebKit, Chrome and Firefox and keeps the pictures as an artifact. It is not steady on the hosted Mac yet, so read what failed before believing it. |

`firefox` and `webkit` are the browsers Playwright installs: `npx playwright-core install firefox webkit` in `web-ui/client`. Installing one can remove Playwright browsers of other versions that no project on the computer uses any more.

Look at the pictures in `web-ui/client/out` after a run. A check that passes says nothing about how the page looks.

## What the check cannot tell

- **WebKit is not Safari.** It is newer than the Safari on an older Mac, and it has none of Safari's settings and extensions. A fault that only Safari has is found by a person with a Mac.
- **No sound outside macOS.** Playwright's WebKit for Windows and Linux has no `AudioContext`. The page must work without it, and the check skips the sound there. Sound in WebKit is checked in the macOS workflow only.
- **Speed means nothing on a hosted machine.** It has no graphics card, so the pictures per second the check prints say nothing about a real computer. Whether a battle runs smoothly is judged on a real computer.
- **Nobody hears the sound.** The check knows that the sound has started, and not how it sounds.
- **Gestures on a trackpad** are not tried.

Some checks look at the page at a certain moment, and are now and then wrong on a slow machine or about a bot that is destroyed just as it is looked at. Run the check again before looking for a fault. The macOS workflow runs the check once more before it counts as failed, but the second run has not been able to start there yet. Do not start the check again at once after a run: the server and the bots of the first run need some seconds to end. A check that fails twice in a row is a fault.

In the check, look at the page before asking it anything with `page.evaluate`: Playwright counts the question as the player's first touch, and the page then starts its sound.

## Rules

- The page must keep working in a browser that lacks something, such as sound or 3D. It says what is missing and shows the rest.
- Never add a browser sniff. Ask whether the feature is there.

## Known faults

- In a recording, two of three open consoles now and then stay at the turn they were opened in, while the battle is shown much later. Seen in WebKit on Windows and on the hosted Mac, and once in Firefox on the Mac. The cause is not known. The check prints what the consoles show when it happens.
- On the hosted Mac the bot Chatter has been missing from the battle, and a second run of the check has ended before its battle started.
