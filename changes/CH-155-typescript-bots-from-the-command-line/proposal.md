---
id: CH-155
type: change
status: open
links: [G-001, CAP-011, CAP-008]
title: TypeScript bots start from the command line, and a bot that cannot connect says why
---

A TypeScript or JavaScript bot started from the command line reads its JSON file and joins the server, however the package is loaded. A bot that cannot connect says why in every language, and does not stay behind as a silent process.

## What was found

This was seen on 2026-12-28 with the published 1.7.0 packages, while bots were tried over encrypted connections. None of it is caused by the encryption.

- **The JSON file is not read.** A TypeScript bot set up as in the tutorial connects to the server but never joins, because it has no name, version or authors. The file is read before the Bot API has its access to Node's modules, and the missing access is taken as a missing file. Bots started by the Swing client are not affected, because it gives them the same details as environment variables.
- **The bot says nothing.** With no server, a wrong address, a certificate that is not trusted or missing details, a TypeScript bot writes nothing, and its process goes on until somebody stops it. Its default event handlers are empty, where those of Java, .NET and Python write a message.
- **The package cannot be loaded with `require`.** `package.json` offers it, but the file for it contains `import.meta`, which is a syntax error there. The tests run the source and not the built package, so they did not find it.
- **Java and .NET hide the reason.** They say that they could not connect, but throw away the error that tells whether nobody answered or the certificate was refused. Python already gives the reason.

## What the bot author gets

- The tutorial works as written: `<ClassName>.json` in the folder the bot is started from is read, with `import` and with `require`. Environment variables are still used when there is no such file.
- `require("@robocode.dev/tank-royale-bot-api")` works, as the package says.
- A TypeScript bot writes when it is connected, disconnected or has a connection error, as in the other languages. A bot that overrides these handlers decides for itself, as now.
- A TypeScript bot that cannot connect ends its process with an error code, as in the other languages.
- In all four languages, the message about a failed connection includes the reason from below, such as a refused connection or a certificate that is not trusted.

## How it is built

- The Node part of the TypeScript Bot API gets its access to Node's modules in a way that works at once and in both forms of the package, so that `import.meta` is not needed. The browser part does not change, and the package must still be usable by tools that build for the browser.
- After a failed connection the port to the bot's worker is closed, so that Node ends by itself. The Bot API does not stop the process by force, because it can hold more than the bot.
- Java and .NET pass the original error on as the cause of their `BotException`, and put its text in the message. The type of the exception does not change.
- A test packs the package as it is published, installs it in an empty folder and starts a bot with each form against a server. It is the only way to find this kind of fault.

The server, the protocol and the Swing client do not change.

## What could go wrong

- **Assumption most likely to fail:** that Node's modules can be reached at once in both forms on every Node version we support, which is 22 and later, and that `ws` is still found where the bot author installed it. This is built and tested first.
- **Alternative:** leave `require` out of `package.json` and support `import` only. It is less work, but takes away something the package has offered, and the fault with the JSON file would remain.
- **It could meet every criterion and still fail the author** if the reason is there but drowns in a long stack trace. The reason is therefore in the message itself.
- **More text in the bot's console.** TypeScript bots now write a line when they connect. It is what the other languages do.
- **A bot could have relied on staying alive after a failed connection.** It could do nothing in that state, since the Bot API does not try again.

## What changes in the accepted requirements

This change is plan-less: no milestone asks for it. Four new criteria, and no accepted criterion changes. Three belong to the TypeScript Bot API (CAP-011), and the last to what every Bot API checks when a bot connects (CAP-008).

- **TBA-137, integration:** a bot started from the command line with the published package and a `<ClassName>.json` in its folder joins the server with the details in the file, both when it loads the package with `import` and with `require`. Without the file, the environment variables are used.
- **TBA-138, integration:** a bot that does not override the handlers writes a line when it is connected and when it is disconnected, and writes a connection error with its reason, also when a required detail such as the name is missing.
- **TBA-139, integration:** when a bot cannot connect, its process ends by itself with an error code.
- **RCV-003, integration:** in Java, .NET, Python and TypeScript, the message about a failed connection tells the address and the reason, and never the secret. It tells a server that does not answer from a certificate that is not trusted.

## Not part of this change

- Trying to connect again after a failure.
- A setting to ignore a certificate that is not trusted. There is to be none.
- Trying a .NET bot over an encrypted connection on Windows, which would need a change of the computer's certificates. It is tried on Linux.

## Found while building

- `onDisconnected` never got the status code and the reason in Node.js, although an accepted criterion (TBA-022) promises both. A wrong secret could therefore not be told from a server that was stopped. It is corrected here, and the line about a disconnection has the reason.
- Node.js can give its own modules at once from version 22.3 for bots that use `import`. The documentation of the package now says 22.3 instead of 22. With an older one, such a bot must have its details in the environment or in its constructor, as before.
- Python did not have the reason in the message itself, only in the error behind it. It now has both, as Java and .NET.

## Human evidence

None needed. All four criteria are tested automatically.
