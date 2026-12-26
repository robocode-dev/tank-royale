---
id: CH-144
type: change
status: open
links: [P-009, M-056, M-057, ADR-065, ADR-066, G-001]
title: Watch a live battle in the browser from the Swing client
---

The Swing client gets a command that opens a web client in the player's browser, and the web client shows the live battle in 3D. It is the first part of the plan's second milestone, watching live and recorded battles in a browser. Recorded battles, the bots' consoles and the experimental release come in later changes.

## What the player gets

- **Open in Browser** in the Battle menu opens the web client, connected to the server the Swing client uses.
- The live battle in 3D with the look and sound [decided for the web client](../../docs/decisions/ADR-066-web-battle-view-renders-in-3d.md): from above, from the side and behind one bot, the standing with names and energy, the round and turn, a switch and a volume for sound, and the dark and light theme.
- A plain message when there is no battle, when the server is not running and when the connection is lost. The page connects again by itself when the server is back.
- While the browser shows the battle, only the battle view of the Swing client is off, together with its sounds, so the battle is not drawn and heard twice. Everything else in the Swing client works as before: starting, pausing, stopping, speed, the bots at the side, consoles, settings and the Rumble. In place of the battle it says that the battle is shown in the browser, with a button to show it in the Swing client instead.
- The battle view and its sounds come back by themselves when the page is closed or stops answering. A recorded battle played in the Swing client is always shown there, because the web client cannot show it yet.

The pages for playing, bots and the Rumble are left out, so that nothing on the page is without effect.

## How it is built

A new module, `web-ui/client`, holds the web client in TypeScript with its own tests, built to static files and packed in the GUI jar. The [sketch](../../web-ui/sketch/README.md) stays as the model for the rest.

The Swing client serves the files from a small web server that listens only on this computer, because a page opened directly as a file cannot be given the server's address and secret in a safe way on every system. The page keeps a connection to it, which tells the Swing client whether the page is open. The battle itself goes directly from the Tank Royale server to the page over the existing protocol. The server, the protocol and the Bot APIs do not change.

## What could go wrong

- **Assumption most likely to fail:** that a page opened in the middle of a battle can show it properly. The server sends the list of participants only when a battle starts. The names are expected to be found through the session id in the list of connected bots, and the size of the arena in the server's greeting. This is tested first, against a real server. If it fails, the page says that names come with the next battle, or the question goes back to the maintainer, because the plan says that the server does not change.
- **Alternative:** send the battle through the Swing client's web server. It would solve the names, but the maintainer has decided that the browser connects directly to the server, so that it can work without the Swing client later.
- **It could meet every criterion and still fail the player** if the picture stutters or lags behind the sound. The maintainer therefore watches a battle before accepting, as Human evidence.
- **Any web page the player visits can try to reach a web server on the same computer.** The address of the Tank Royale server and its secret are therefore given only to the page the Swing client opened, which gets a random key.

## What changes in the accepted requirements

A new capability, the web client (CAP-027), with these criteria:

- **WEB-001, Integration:** the command opens the page, and the page gets the address and secret of the server the Swing client uses.
- **WEB-002, Integration:** a battle is shown turn by turn with bots, bullets, names, energy, round and turn.
- **WEB-003, Integration:** a page opened during a battle shows the battle with the right names and arena.
- **WEB-004, Integration:** the page says when there is no battle or no connection, and connects again by itself.
- **WEB-005, Integration:** the Swing client's battle view and sounds are off while the browser shows the battle, the rest works, and they come back when the page is gone.
- **WEB-006, Integration:** other web pages and other computers cannot get the address, the secret or control over the page.
- **WEB-007, Integration:** only one place shows the battle at a time, and the player can choose which.
- **WEB-008, Human:** the battle moves smoothly and looks and sounds as decided.

## The milestone for choosing the 3D engine

The first milestone of the plan asks for Babylon.js to be measured on macOS and Linux as well. Three.js has been chosen and approved, and it has been measured on Windows, macOS and Linux, so measuring the engine that was not chosen has no use. The exit criterion is changed to ask for the comparison on one system and the chosen engine on all three, and the milestone is closed. Chrome is checked with the real web client.

## Not part of this change

Recorded battles, consoles, a timeline, control of the battle from the page, debug graphics, a remote server over an encrypted connection, and a release.

## Human evidence

**WEB-008, a battle that moves well.** On 2026-12-26 Flemming N. Larsen watched a live battle in the browser on the Windows desktop, opened from the Swing client in the jar built from this branch. The battle was already running when the page was opened. The maintainer reported that it runs smoothly and that the sound fits, and answered yes to whether it looks and sounds as it should. The maintainer then closed the browser tab and saw the battle go on well in the Swing client.

The report does not say which views were used or which browser. Watching on Linux or macOS and on a slow computer was not reported.
