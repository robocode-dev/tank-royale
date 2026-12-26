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

The Swing client's `WebClientServer` listens on `127.0.0.1` on a free port. It has two requests besides the files:

| Request | Use |
|---|---|
| `GET /session` | Stays open for as long as the page is there. The first line gives the page a number and the server's address and secret. Later lines tell of another server or that the page must rest. An empty line each second makes a closed page show itself as a failed write. |
| `POST /show?page=N` | The page has received a turn and is able to draw it, so it takes over the battle. |

Both need a random key that is made when the program starts. The key is after the `#` in the address the browser is opened with, a part browsers do not send to servers, and the page removes it from the address bar at once. It keeps the key for its own tab, so it can be loaded again. A request also has to name `127.0.0.1` and the port as its host. Otherwise a foreign web page could point its own name at this computer and be treated as the same site.

A program that runs as the same user on the same computer can read the key and the settings file with the server's secrets alike, so it is not kept out.

## One place at a time

The Swing client keeps showing the battle until the page asks for it. A page asks when it has received the first turn. A page that cannot show 3D, cannot reach the server or is opened while the battle is paused therefore never leaves the player without a battle. A page that has to rest closes both its connections and draws nothing. It connects again when the player asks for the battle there. A browser allows six open requests to one address, so at most two pages hold one: the page that shows the battle and the newest one.

The address and secret are read from the settings on the Swing event thread and handed to the web server. Even a read reloads the settings from their file, so a read on another thread can undo a change that is only half saved.

In the Swing client the hidden arena is a card behind the message, so it is not painted. It still receives the turns, so it is up to date when it comes back. In one trial with nine bots at 30 turns a second, the Swing client used about 40 % of one processor core with the arena shown and 2 % while the browser showed the battle.

## What the page knows

`Battle` keeps the state from the server's messages. The list of participants is sent only when a battle starts. A page that comes later takes the names from the turns, which carry each bot's name, and the size of the arena from the server's greeting. The greeting also describes a battle that has ended, so a battle counts as running only when a turn arrives. Bots that were destroyed earlier in the round are not in the turns either, so a late page lists them from the next round. A destroyed bot is missing from the turn it was destroyed in, so its place and colors come from the turn before.

The server is counted as connected at its first message after the greeting, because it closes the connection there if it refuses the secret.

Turns arrive unevenly, and often several at a time. `Playhead` shows a moment a little behind the newest turn and moves at the measured speed of the turns, so that the view can glide between two of them. Sounds are played when the shown moment passes the turn they belong to. The first turn of a new round can arrive before the last turn of the old one has been shown, so the page holds the new round back until then. Otherwise the shot that decided the round would be neither seen nor heard.

Shadows cost the most to draw. The page turns them off and says so when more than one picture in twenty takes too long over three seconds. The player's own choice is never overruled.

## Languages

The texts are in one JSON file for each language in `web-ui/client/texts`, in the same languages as the Swing client. A test fails when a language lacks a text or a place for a value. The page uses the language of the Swing client that opened it, or else the browser's. There is no translation library, because the page has few and short texts. i18next is the likely choice if plural forms or many more texts are needed, and it can use the same kind of files. The maintainer has decided to wait with a choice of language on the page while it is opened from the Swing client.

## Not the same as in the Swing client

The setting for which colors to use on bots, the sound settings and debug graphics apply to the Swing client only.
