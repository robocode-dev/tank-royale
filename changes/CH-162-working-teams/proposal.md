---
id: CH-162
type: change
status: open
links: [G-001, CAP-011, CAP-002, CAP-033]
title: Teams work in TypeScript and C#
---

A team of TypeScript bots can have droids and give them orders, and a team of C# bots starts the first time. Neither works today. The TypeScript faults are old, and the C# one was hidden because the C# sample bots of 1.7.0 could not be built at all.

The maintainer asked for this on 2026-12-28, after the faults were found while the team leader was tried in all languages. The change is plan-less: it comes from that request, not from a milestone.

## What was found

- **A TypeScript bot is never a droid.** The Bot API always tells the server that the bot is not a droid. It cannot see it either: `implements Droid` is only for the compiler, and nothing of it is left when the bot runs. MyFirstDroid in TypeScript has 100 energy and a radar, where the other languages have 120 and none.
- **A TypeScript bot gets team messages in a form that the guide does not describe.** The guide says to send `JSON.stringify(message)` and to read it with `JSON.parse(e.message)`. The Bot API writes the text as JSON once more when it is sent, and does not undo that when it arrives. The first `JSON.parse` therefore gives a text and not the message, and MyFirstDroid never fires. The messages of a batch are read back correctly, and so are single messages in Java, .NET and Python.
- **A C# team fails the first time it is started.** The booter starts the four droids of MyFirstTeam at the same time, and each of them builds the bot in the same folder. In a test with four copies, two stopped with error CS2012 because another one had the file open. The next start works, because the bot is built by then.

## What changes

### Droids in TypeScript

`Droid` gets one property, which the bot must have:

```typescript
class MyFirstDroid extends Bot implements Droid {
    readonly isDroid = true;
}
```

The Bot API reads it when the bot connects. The compiler reports a droid that lacks it, so the author is told what to write. A droid that is started without being compiled first goes on as an ordinary bot, as today.

### Team messages in TypeScript

`e.message` is what the teammate sent. A text arrives as the same text, and an object as an object with the same content. The guide's way of doing it then works as written. An object can also be sent as it is, without `JSON.stringify` and `JSON.parse`.

This can break a bot that has worked around the fault. A bot that sends an object and calls `JSON.parse(e.message)`, or that calls `JSON.parse` twice, must drop one `JSON.parse`. The changelog says so.

What is sent over the network stays the same, so bots with older Bot APIs understand the messages as before.

### C# teams

When several members of a team are the same .NET bot, the booter builds it once before it starts them. A single bot is started as today. If the build fails, the booter reports why, and none of the copies are started.

## How it is checked

- TBA-140: a TypeScript bot with `isDroid = true` connects as a droid, and one without it does not.
- TBA-141: a text, an object, a number and a list sent as a team message arrive as they were sent, alone and in a batch.
- BFD-009: several copies of a .NET bot that is not built yet are built once and all start.
- MyFirstTeam plays itself in TypeScript and in C#, the C# one from files that are not built. The droids have 120 energy, fire and mostly hit.
- The check of the C# sample bots also starts a team that is not built.

## Documentation

- The documentation of `Droid`, of team messages and of the event in the TypeScript Bot API.
- The website's article on team messages, with what a droid needs in TypeScript.
- The changelog, with what authors of TypeScript teams must change.

## Behavior version

No rule of the game changes, and only TypeScript bots behave differently. The version number that the Rumble uses has already gone up for 1.8.0 and does not have to go up again.

## What could go wrong

- **Assumption most likely to fail:** that few TypeScript teams work around the message fault today. The package has been on npm since April 2026 and was downloaded 993 times in the last month, but that number includes automatic downloads and does not say who has a team.
- **Alternative for messages:** leave the Bot API as it is, and let the guide and the sample bots send objects. No existing bot would break, but single messages would still differ from batches and from the other languages, and a text would still arrive with extra quotation marks.
- **Alternative for droids:** a setting in the bot's JSON file. It would also be seen without compiling, but the other languages say it in the code, and a bot could then say one thing in the file and another in the code.
- **Alternative for C#:** build every .NET bot before it is started. That is simpler, but makes every start of a single bot slower.
