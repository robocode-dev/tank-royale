---
id: CAP-027-design
type: design
status: draft
links: [CAP-027]
title: Design notes for CAP-027 (web client)
---

# CAP-027 design

The module `web-ui/client` is written in TypeScript and built to static files. The build packs them in the GUI jar under `web-client`.

## The way to the server

The page connects directly to the Tank Royale server as an observer. The Swing client only hands out the files and tells the page which server to use. That keeps the web client able to work without the Swing client later.

The Swing client's `WebClientServer` listens on `127.0.0.1` on a free port. It has these requests besides the files:

| Request | Use |
|---|---|
| `GET /session` | Stays open for as long as the page is there. The first line gives the page a number, the server's address and secret, and the number and name of the recording the Swing client plays, if any. Later lines tell of another server, of another recording or none, or that the page must rest. An empty line each second makes a closed page show itself as a failed write. |
| `POST /show?page=N` | The page has received a turn and is able to draw it, so it takes over the battle. For a recording its number is added, and the answer is the turn to go on from. |
| `GET /recording?number=N` | The file of the recording. |
| `POST /reached?page=N&recording=N&turn=N&paused=B` | How far the page has played the recording. |

All of them need a random key that is made when the program starts. The key is after the `#` in the address the browser is opened with, a part browsers do not send to servers, and the page removes it from the address bar at once. It keeps the key for its own tab, so it can be loaded again. A request also has to name `127.0.0.1` and the port as its host. Otherwise a foreign web page could point its own name at this computer and be treated as the same site.

A program that runs as the same user on the same computer can read the key and the settings file with the server's secrets alike, so it is not kept out.

### An encrypted connection

The server speaks only `ws`, and a proxy in front of it provides `wss`. `WsUrl` in the Swing client completes every address, with port 443 for `wss` and 7654 for `ws`, and keeps a path. The page and the programs the Swing client starts get the complete address. The settings keep the address as the player wrote it, so the secrets are looked up first by that text and then by the complete address.

`RemoteServer` tries the connection before it is used and tells an untrusted certificate from other failures by the cause of the exception. It waits 3 seconds for an encrypted connection and half a second for others. The page cannot know why an encrypted connection failed, because browsers do not tell. Java and the browser have separate lists of trusted authorities, so they can disagree about a certificate.

A proxy can close a connection that is quiet, although the server sends a ping each minute. The page connects again by itself. The Swing client connects again the next time a battle is started, and stops listening to the earlier connection first.

## One place at a time

The Swing client keeps showing the battle until the page asks for it. A page asks when it has received the first turn. A page that cannot show 3D, cannot reach the server or is opened while the battle is paused therefore never leaves the player without a battle. A page that has to rest closes both its connections and draws nothing. It connects again when the player asks for the battle there. A browser allows six open requests to one address, so at most two pages hold one: the page that shows the battle and the newest one.

The address and secret are read from the settings on the Swing event thread and handed to the web server. Even a read reloads the settings from their file, so a read on another thread can undo a change that is only half saved.

In the Swing client the hidden arena is a card behind the message, so it is not painted. It still receives the turns, so it is up to date when it comes back. In one trial with nine bots at 30 turns a second, the Swing client used about 40 % of one processor core with the arena shown and 2 % while the browser showed the battle.

## What the page knows

`Battle` keeps the state from the server's messages. The list of participants is sent only when a battle starts. A page that comes later takes the names from the turns, which carry each bot's name, and the size of the arena from the server's greeting. The greeting also describes a battle that has ended, so a battle counts as running only when a turn arrives. Bots that were destroyed earlier in the round are not in the turns either, so a late page lists them from the next round. A destroyed bot is missing from the turn it was destroyed in, so its place and colors come from the turn before.

The server is counted as connected at its first message after the greeting, because it closes the connection there if it refuses the secret.

Turns arrive unevenly, and often several at a time. `Playhead` shows a moment a little behind the newest turn and moves at the measured speed of the turns, so that the view can glide between two of them. Sounds are played when the shown moment passes the turn they belong to. The first turn of a new round can arrive before the last turn of the old one has been shown, so the page holds the new round back until then. Otherwise the shot that decided the round would be neither seen nor heard.

A browser can lack sound for pages altogether. The page then shows the battle without sound and does not ask for a click.

Shadows cost the most to draw. The page turns them off and says so when more than one picture in twenty takes too long over three seconds. The player's own choice is never overruled.

## Recorded battles

A recording holds the same messages as the server sends to an observer, with one on each line. `Battle` therefore keeps the state of a recorded battle too, and the view and the sounds are the same.

`Recording` reads the file. It goes through all the messages once to find the rounds and the turns where bots were destroyed, and keeps each turn as text until it is shown. In one trial in Edge on Windows, ten rounds with 20 bots, 119 MB unpacked, opened in 0.7 seconds, and 712 MB in 3.2 seconds. A recording of more than 1.5 GB unpacked is refused.

A turn cannot be drawn alone. Wrecks, explosions and bullet tails come from up to 90 turns before it, and how far the tracks have rolled comes from the whole round. `Recording` therefore remembers the state after the first turn of each round and every 64 turns. `Playback` begins at least 89 turns before the wanted one, or at the start of the round, and plays from there. Going to a turn took 2 milliseconds at the median and 4 at the 95th percentile in the same trial.

At high speed several turns pass between two pictures. The last turn of a round and the first of the next are always shown, so that the shot that decided the round is seen and heard.

When the page opens a recording, it closes its connection to the Swing client, just as if the page had been closed. The live battle is then back in the Swing client, and the page asks for it again when the player wants it.

A recording can come from somebody else. The numbers it needs are checked while it is read, an arena more than twice as wide or high as the rules allow is refused, colors that are not colors are ignored, and names are only ever shown as text.

A recording that began during a battle does not hold the size of the arena. The page uses 800 x 600, the size the Swing client uses, or as many hundreds more as the bots have needed.

## A recording that moves between the Swing client and the page

The page shows what the Swing client shows: the recording it plays, or else the battles on its server. A recording that has been stopped or played to its end is no longer offered. If the player opens a file while the page is reading the recording from the Swing client, the reading goes on until the file has been read, so a damaged file changes nothing.

The Swing client goes on playing until the page has read the file and asks for it. It then stops at its turn and answers with that turn, so nothing is skipped while a large file is read. Both count the turns through all rounds in the same way, so the count is enough.

The page controls the recording while it shows it, and the Swing client shows a line of text where its controls are. The page tells how far it has come four times a second and when it is closed. The Swing client goes on from there when it gets the recording back. At very high speed it can be some turns behind when the player takes it back in the Swing client. If the page had come to the last turn, the results are shown in the Swing client first when the player goes on, because they have already been seen.

The speed is not taken along, because the two have different steps.

## What a bot writes

The server sends what each bot has written with the turn, and a recording holds it too. `BotTexts` keeps it for all bots as notes, each with the moment it belongs to. In a live battle the moment is made of the round and the turn, and the notes of each bot are limited to its newest 100,000 characters, as many as the Swing client keeps by default. In a recording the moment is the number of the turn from the beginning, and `Recording` keeps all notes, so the text until any turn is found with a binary search.

The Console tab shows the notes until the moment that is shown on the page. Each note begins on a new line without the style of the one before it. `terminalLines` reads the colors and styles by the same rules as `AnsiLineParser` in the Swing client, and both are tested with the examples in [`terminal-text.json`](../../../lib/look/src/test/resources/terminal-text.json). The 16 colors come from [`bot-console.json`](../../../lib/look/src/main/resources/bot-console.json), which both clients read.

`Listing` is the list on this tab and on the Events tab. Only the newest 150 lines are on the page while the player follows them. With all of them there, the battle stuttered in the first trial. With the newest only it kept 60 pictures a second in Edge on a processor slowed down to a quarter, with 20 bots that wrote ten lines each turn and three consoles open. The earlier lines, up to 5,000 in all, are put on the page when the player scrolls up. Nothing is added while the player reads or has marked text, so nothing can move. The text goes on when the player is back at the end.

A list takes a scroll away from its end as the player reading only when the player has touched the list, with the wheel, a key, a finger or the pointer. WebKit tells of a place the list had before, a moment after the list got another height, as when another console is opened. Without this rule the list then stopped following the battle for good. Some browsers tell a page nothing of a drag on the scroll bar, so scrolls that keep coming are believed from the third one, and the first two take the list back to its end.

The page does not have what was written before it was opened, and the Swing client does not hand it over, because the web client is meant to work without the Swing client later. The page also starts over, for text and events alike, when it comes back to the server after it has been away or has lost the connection. Nothing in the messages tells whether the battle is still the same one. A bot that is destroyed is not among the bots of that turn, so what it writes in its last turn is in neither client.

## A bot's events and properties

Which events concern a bot, what they are called, which values they show and which properties there are, come from [`bot-console.json`](../../../lib/look/src/main/resources/bot-console.json), as in the Swing client. `bot-events.ts` reads the rules as `BotConsoleRules` does there, and both are tested with the examples in [`bot-events.json`](../../../lib/look/src/test/resources/bot-events.json).

`BattleLog` does not keep the events as objects. It remembers which kinds of events each bot had in which turn, and reads the turns it is asked about: the turns of the 150 lines on the page, or the one turn whose properties are shown. In a recording the turns are already there as text. In a live battle `LiveLog` keeps them as text too, without the debug graphics, up to 50 million characters. That is about 2,000 turns with 20 bots that write ten lines each turn, and many more with two. In trials in Edge, Chrome and Firefox on Windows with ten bots, three lists of events with every turn shown and the timeline dragged quickly through a recording, the page kept 59 or 60 pictures a second. The rows out of sight are not laid out, which matters on a processor slowed down to a quarter: with 20 bots, three such lists then cost no more than three lists of text.

A list holds still from the moment an event is opened, because the event would otherwise move away while it is read. It follows the newest event again when the player scrolls to the end or presses End. An opened event is closed when it is no longer among the newest 150 lines, or when the player hides or shows a kind of events. The event that comes every turn is hidden at first, because it would push the others away.

A destroyed bot is not among the bots of a turn, so its properties are those of the last turn it was in. In a live battle they are kept when the turn itself is removed.

## Dropping a recording on the Swing client

`ReplayDropHandler` belongs to the main window and does the same as **Replay from File**. It always asks for a copy, because the program a file is dragged from may otherwise remove the file after a move. The small field for the speed takes text itself, so a file dropped there is not played.

## Languages

The texts are in one JSON file for each language in `web-ui/client/texts`, in the same languages as the Swing client. A test fails when a language lacks a text or a place for a value. The page uses the language of the Swing client that opened it, or else the browser's. There is no translation library, because the page has few and short texts. i18next is the likely choice if plural forms or many more texts are needed, and it can use the same kind of files. The maintainer has decided to wait with a choice of language on the page while it is opened from the Swing client.

## Sound needs a click

Browsers play no sound on a page before the player has clicked on it or pressed a key. While the sound is on and the browser holds it back, the page shows a button over the battle that asks for a click (WEB-028). A click anywhere on the page starts the sound, and the button goes away when the browser reports that the sound runs. It is also hidden behind the cover, when there is no battle to hear. The page does not try the sound before the first click, so it asks also in a browser that is set to allow it.

The page starts with the sound setting of the Swing client, so it does not ask for a click either when the sound is off there. [Battle sounds](../CAP-032-battle-sounds/design.md) describes this, the files and how loud they are.

## Experimental, with a place for feedback

The form is `.github/ISSUE_TEMPLATE/web_client_feedback.yml`, and its label keeps the answers together. The label must exist on GitHub, since a form does not create it. The Swing client puts its version in the address of the page, and the page puts it in the link to the form, where GitHub fills it in in the field with the id `version`. The page and the Swing client each have the address of the form, and tests on both sides compare it with the same text. Nothing is counted or sent by the program.

## Not the same as in the Swing client

The setting for which colors to use on bots, the switches for each kind of sound, the player's own sounds, debug graphics and the switches for debug graphics and breakpoints among a bot's properties are in the Swing client only.
