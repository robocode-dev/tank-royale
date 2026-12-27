---
id: CH-148
type: change
status: open
links: [P-009, M-057, CAP-027, CAP-005, ADR-065, G-001]
title: Read what a bot writes in the browser
---

The web client gets a simple console for each bot, so that a player can read what the bot writes while the battle is shown. It is the next part of the plan's milestone about watching live and recorded battles in a browser. Encrypted connections and the experimental release come in later changes.

## What the player gets

- **A button beside each bot** in the standing opens the bot's console at the right side of the page. Up to three can be open at once, as in the sketch the maintainer has approved. A fourth takes the place of the one that has been open longest, and the page says so.
- **What the bot writes** to its standard output and its error output, with the turn number at the start of each turn's text. Errors stand out. The colors and styles a bot can give its text look the same as in the Swing client, in the dark and in the light theme.
- **A line for each new round**, and one where the bot was destroyed.
- **The newest text is followed** until the player scrolls up to read. It is followed again when the player scrolls to the bottom.
- **Copy** and **Clear**, and the player can mark a part of the text with the mouse.

## Live battles and recordings

In a live battle the text comes when the turn it belongs to is shown. The page keeps the text of every bot from the moment it is opened, so a console that is opened later also shows what the bot wrote before. The page does not have the text from before it was opened, and the console says from which round and turn it begins. The Swing client still has the earlier text.

In a recording the console holds the text up to the turn that is shown. If the player goes back on the timeline, the later text disappears, and if the player jumps ahead, the text in between is added. **Clear** hides the text up to the turn shown until the player goes back before it.

## How it is built

The server already sends each bot's text to viewers with the turn, and a recording holds it too. The server, the protocol, the recorder, the Bot APIs and the Swing client do not change.

The 16 terminal colors come from the file the Swing client reads, so the two cannot drift apart. The code for the console text is new in the web client and follows the rules of the Swing client's reader of terminal text. The same examples are tested in both. Only the newest lines are put on the page until the player scrolls up to read, so a long text does not slow the battle down. In a live battle the newest 100,000 characters of each bot are kept, as many as the Swing client keeps by default.

## What could go wrong

- **Assumption most likely to fail:** that bots that write a lot do not make the battle stutter. This is tested first, with a battle where all bots write many lines each turn, before the panel gets its final look. If it is not smooth, the text on the page is brought up to date a few times a second instead of with every picture.
- **Alternative:** let the Swing client hand over the text it has kept, so that the page also has what was written before it was opened. That would tie the console to the Swing client, which the plan wants to do without later. It can be added if players miss it.
- **It could meet every criterion and still fail the player** if the panel covers the battle or the text runs past too fast to read. The maintainer therefore tries it before accepting, as Human evidence.
- **The text can come from somebody else's bot.** It is only ever shown as text and never as part of the page.

## What changes in the accepted requirements

New criteria for the web client (CAP-027). No accepted criterion changes.

- **WEB-016, Integration:** the player opens the consoles of up to three bots and reads what they write to both outputs, with turn numbers, rounds and the same colors as in the Swing client. The console says where it begins when the page was opened during the battle. What a bot writes never becomes a part of the page.
- **WEB-017, Integration:** the newest text is followed until the player scrolls up, and what is being read stays in place. The text that is kept has a limit, and the battle goes on evenly when bots write a lot.
- **WEB-018, Integration:** in a recording the console holds the text up to the turn that is shown, also after a jump in either direction.
- **WEB-019, Human:** the player can read a bot's text and watch the battle at the same time, and the battle still moves smoothly.

The description of the web client says today that it cannot show a bot's console. That sentence and the milestone's status in the plan are updated, as are the website and the changelog.

## Not part of this change

The tabs with a bot's properties and events, debug graphics, a timeline in a live battle, control of a live battle from the page, text from before the page was opened, `wss` and a release. The plan's next milestone has the events and the debug graphics.

## Human evidence

Pending. The maintainer tries WEB-019 when the change is built.
