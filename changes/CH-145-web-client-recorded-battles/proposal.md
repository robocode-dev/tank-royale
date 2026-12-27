---
id: CH-145
type: change
status: open
links: [P-009, M-057, CAP-027, ADR-065, ADR-066, G-001]
title: Watch a recorded battle in the browser
---

The web client can open a recording of a battle and play it in 3D, with a timeline to move back and forth. It is the second part of the plan's milestone about watching live and recorded battles in a browser. The bots' consoles, encrypted connections and the experimental release come in later changes.

## What the player gets

- **Open Recording** on the page lets the player choose a recording from the computer. A recording can also be dropped on the page. Both the compressed files that Tank Royale saves (`.battle.gz`) and uncompressed ones (`.battle`) work.
- The recording is shown with the same look, sound, views and standing as a live battle. The indicator says REPLAY instead of LIVE.
- **Playback on the page:** play and pause, one turn forward or back, and speed. The space bar plays and pauses, and the arrow keys step.
- **A timeline over the whole recording** with a mark where each round begins and a skull where a bot was destroyed, as in the Swing client. The player drags it or clicks on it to go to a turn.
- A way back to the live battle, when the page was opened from the Swing client.
- A plain message when the file is not a recording or is damaged. What was on the page before stays there.

A recording that ends without a result, because the battle was stopped, is played as far as it goes.

## What changes in the Swing client

A recording can also be dropped on the window of the Swing client. It is played there, just as when it is chosen with **Replay from File**. Until now nothing happened when a file was dropped.

## Who shows what

The page reads the file itself. Neither a server nor the Swing client takes part, so a page that is already open can play recordings after Tank Royale has been closed.

When the page opens a recording, it lets go of the live battle. If one is running, it goes on in the Swing client with its sounds, just as when the page is closed. The page takes it over again when the player goes back to it.

## A recording played in the Swing client

The maintainer tried the first version, missed this part and approved it on 2026-12-27.

- **Open in Browser** while the Swing client plays a recording opens the page with the same recording at the same turn. It is paused there if it was paused in the Swing client.
- If a page already shows the battles, a recording that is opened in the Swing client is played on that page.
- The Swing client then neither draws the recording nor plays its sounds, and says that it is shown in the browser, as for a live battle.
- When the player takes the battle back or closes the page, the Swing client goes on from the turn the page had reached.

While the page shows the recording, the page controls it, and the controls for playback in the Swing client are off. A live battle is still controlled from the Swing client. Two timelines that have to follow each other would easily stutter or disagree.

The Swing client gives the file to the page over the same connection as the server's address, with the same key, so other pages and computers cannot read it.

## How it is built

The recording holds the same messages as the server sends to an observer, so the page can use the same code for the state of the battle and for drawing it. Two things are new: a reader for the file, and a playback that decides which turn is shown instead of following the newest one. Going to a turn builds the state again from the turns just before it, so that wrecks, explosions and bullet tails look the same as when the battle is played to that point. Nothing is heard while the player drags the timeline.

The server, the protocol, the recorder and the Bot APIs do not change. In the Swing client the drop and the handing over of a recording are new. The page gets no new library, because browsers can unpack the files themselves.

## What could go wrong

- **Assumption most likely to fail:** that a browser can hold a long recording. One round of 1,801 turns with 20 bots is 1 MB as a file and 12 MB unpacked, so ten such rounds are about 120 MB. This is tested first with a recording of at least that size. The page is expected to keep the messages as they are in the file and to read only the turns it needs. If that is not enough, the page says that the recording is too large instead of failing.
- **Alternative:** let the Swing client read the file and send it to the page turn by turn. That would save memory, but recordings could then not be played without the Swing client, which the plan wants to be possible.
- **It could meet every criterion and still fail the player** if the timeline feels slow or the battle jumps when it is dragged. The maintainer therefore tries it before accepting, as Human evidence.
- **A recording may come from somebody else.** Names and other texts in it are shown as text and never as part of the page.

## What changes in the accepted requirements

New criteria for the web client (CAP-027). WEB-005 says today that a recorded battle played in the Swing client is always shown there. That part is replaced by WEB-015. WEB-006, which keeps other pages and computers out, now covers the recording too.

- **WEB-009, Integration:** a recording chosen or dropped on the page is played with the right names, arena, rounds and results, compressed or not, also when it began in the middle of a battle or ends without a result, and without a server or the Swing client.
- **WEB-010, Integration:** the player can play, pause, step both ways, change the speed and go to any turn on the timeline, which shows the rounds and where bots were destroyed. A turn looks the same whether it is played to or gone to.
- **WEB-011, Integration:** a file that cannot be played gives a message that says so, and leaves what the page showed.
- **WEB-012, Integration:** a live battle goes back to the Swing client while the page plays a recording, and the player can return to it on the page.
- **WEB-013, Human:** a recording plays smoothly, and the timeline follows the hand without noticeable delay.

- **WEB-014, Integration:** a recording dropped on the window of the Swing client is played there, and other files are not. No capability covers replay in the Swing client, so the criterion is kept here with the same action on the page.
- **WEB-015, Integration:** a recording played in the Swing client is shown on the page from the same turn, the Swing client is quiet and its playback controls are off meanwhile, and it goes on from the page's turn afterwards.

The milestone's status in the plan is updated. The next milestone adds each bot's console, events and debug graphics to the timeline, and playback of a live battle. Its text does not change.

## Also in this change

- A small fault found in the review of the live battle: when a new battle replaces the old one at the end of a round, the page can fail to draw one picture.
- What the trial on Ubuntu showed is written in the documentation.

## Not part of this change

Consoles, events and debug graphics from the recording, control of a live battle from the page, links to a turn, recording from the page, and a release.

## Human evidence

**WEB-013, a recording that moves well.** On 2026-12-27 Flemming N. Larsen tried recordings in the jar built from `dc4770deb` on the Windows desktop and reported that it runs smoothly, that the sound fits and that the battle follows the timeline. The report does not say which browser or which recordings were used, or whether a file was dragged from the file manager.

**A recording that moves between the Swing client and the browser.** On 2026-12-27 the maintainer tried the jar built from `9e86f299a` on the Windows desktop and reported that it seems to work fine. The report does not say which steps or which browser were used.
