---
id: CH-143
type: change
status: open
links: [CAP-005, G-001]
title: Show each bot event on one line until it is opened
---

The Events tab of a bot's console in the Swing client writes every event with all its fields, so an event takes 4 to 20 lines and only a few of them fit in the window. This change shows each event on one line and unfolds the rest when the player opens it, as the web client sketch does. It is plan-less: it improves the Swing client while the web client is being built. It serves the [vision](../../docs/vision.md) that a player can understand from the battle's evidence why a tank lost.

## What the player sees

A line has the turn, the name of the event as the bot sees it, and its most important values:

```
▸ 34  TickEvent         round 1 · bullets in flight 1
▾ 34  ScannedBotEvent   16 (Crazy 1.0) · energy 100 · x 877.7 · y 122.9
        turnNumber: 34
        scannedBotId: 16 (Crazy 1.0)
        energy: 100.0
        x: 877.7247677514254
        y: 122.99872606610715
        direction: 192.20745897293992
        speed: 0.0
▸ 35  HitByBulletEvent  bullet from 7 (Fire 1.0) · power 1 · damage 4
```

- A click on the line opens or closes the event. The arrow keys do the same for the chosen event: up and down choose, right opens and left closes.
- An opened event stays open while the battle runs.
- The list follows the newest event only while the player is at the bottom of it. Today it jumps to the bottom every time something is written, which would move an opened event out of sight.
- **Copy to clipboard** still copies every event with all its fields, opened or not, in the same text as today.
- **Clear**, the round and seek banners and the colours keep working.
- The tab keeps the newest 10,000 events, and the oldest are dropped first. The setting for the largest number of characters no longer applies to this tab: its default of 10,000 characters is about 50 events, so an opened event would be gone within a second or two of a running battle. The setting still applies to the Console tab.

The Console and Properties tabs do not change. The web client's switches that hide scans and turns are not part of this change.

## What changes in the accepted requirements

The [criteria for the bot console](../../docs/capabilities/CAP-005-gui-bot-console/criteria.md) say that each event is displayed with all its fields (GBC-006) and that the bullets in flight are listed for every turn (GBC-007). Both are retired and replaced:

- **GBC-009, Integration:** every event that concerns the bot is one line with the turn, the name and the most important values, and the other fields are not shown until the event is opened.
- **GBC-010, Integration:** opening an event by mouse or keyboard shows all its fields, with the bot's own bullets grouped under `bulletStates`, and closing it leaves the one line.
- **GBC-011, Integration:** while new events arrive, an opened event stays open and what the player is reading stays in view for as long as the tab keeps it, and at the bottom of the list the newest event is followed until the player chooses or opens an event.
- **GBC-012, Integration:** copying gives every event in the list with all its fields, whether it is opened or not.

The requirements for speed, limited memory use, only the current turn's events, and the indentation of nested fields stay as they are.

## How it is built

The one-line summary is described in the shared file `bot-console.json`, next to the rules both clients already read, so the two clients give the same summary. The web client sketch has that rule in its own code today and is moved to the file.

The Events tab becomes a list that draws only the lines on screen, instead of one long text. The fields of an event are formatted when it is opened or copied.

The website's page about the battle view gets the new behaviour and new pictures of the tab in both themes, and the changelog gets an entry. New texts in the user interface, if any, go in the resource files for all languages.

## Challenge

The assumption most likely to undermine this work is that a list which can be opened and closed stays quick when a bot scans on every turn and the battle runs at full speed. The cheapest test is to send a recorded battle of 20 bots and 1801 turns through the new tab as fast as possible and measure how long the user interface is blocked at a time. If it is blocked longer than with today's text, the approach is changed before the rest is built.

Measured on 2026-12-26 on the maintainer's desktop, drawing included, for the bot with most scans (841): the new list blocked the user interface for at most 1.8 ms at a time, and today's text for up to 50.6 ms. The gap is largest when 100 turns arrive at once. With 3 turns at once the longest were 3.4 ms and 5.0 ms. The approach stands.

A credible alternative is to keep the long text and add a switch between short and full. It is less work, but the player then cannot see one event in full among short ones, which is what makes the list useful.

The change could meet every criterion and still fail the player if the one line leaves out what they are looking for, so they must open event after event. The values on the line are therefore chosen per event type and tried on a recorded battle, and the maintainer looks at the result before it is accepted.
