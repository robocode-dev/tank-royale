---
id: CH-166
type: change
status: open
links: [G-001, CAP-001]
title: Let the Battle Runner start bots at the positions they ask for
---

A bot can name its start position in the `initialPosition` field of its JSON file or in its code. The server uses it only when it is started with `--enable-initial-position`, and the Battle Runner cannot start its embedded server that way. This plan-less change adds the option to the Runner. The maintainer asked for it on 2026-12-29, for tests in which bots must not bump into each other or a wall by chance, and for debugging.

## The option

`enableInitialPositions()` on the Runner's builder starts the embedded server with the server's own option. It is off by default, so existing battles keep their random starts.

- The position holds in every round. A coordinate or direction the bot leaves out is random, and a position outside the arena is moved to its edge, as the server does today.
- Bots without a position start at random, and the server does not keep them away from the named positions. The Runner's documentation says so.
- An external server decides for itself, so the option with an external server is refused when a battle is started, as the option for turn timing is.

The server, the booter and the protocol do not change.

## The Bot APIs read the position alike

The first review found that the option alone does not place every bot. A Python or TypeScript bot loses the position in its own JSON file: the TypeScript Bot API leaves it out, and the Python Bot API keeps it as text that the handshake cannot use. Python also moves the values when one is left out, so `"200,,90"` sets y to 90. Java and .NET read the field correctly. The maintainer's rule is that the Bot APIs are the same and that Java is the reference, so Python and TypeScript are corrected here.

## Where users read about it

The maintainer asked that the existing documentation covers start positions too. The page about custom games showed an `initialPositions` list that nothing in Tank Royale reads, so it now shows the real field and the three ways to allow it. The pages about debugging, testing, the GUI options and the booter link to it or to the Battle Runner's section.

## How it is checked

- An integration battle with two copies of a sample bot, each with its own position and direction in its JSON file, over two rounds. The same bots start elsewhere when the option is not used.
- Shared test cases that all four Bot APIs run, with full positions, left-out values and no position.
- A test that the option is refused with an external server.

## What could go wrong

- **Assumption most likely to fail:** that a position in the bot's files is enough. Two bots started from one folder get the same position, so a test needs a folder for each.
- **Alternative:** give the position with each bot in the battle's list. That is easier to use for the same bot in many places, but the booter and its protocol must then carry a position for each process. It can be added later without changing this option.
