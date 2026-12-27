---
id: CH-152
type: change
status: open
links: [G-001, ADR-014]
title: See, copy and renew the secrets of the local server
---

A player who has turned on the secrets of the local server can see, copy and renew them in the Server Options of the Swing client. Today the player can only turn them on, and has to find them in a settings file to give them to a bot or another person.

## What was found

- The dialog has a switch for the secrets and nothing else. The secrets are only in `server.properties`.
- The website said that they could be renewed in the dialog, which has never been possible.
- A class or a group that plays on one person's computer needs the bot secret on every other computer, so this is a common need and not only one of developers.

## What the player gets

In the part of the dialog about the local server, when the secrets are on:

- **Two rows**, one for the bot secret and one for the controller secret, each with a short text that says who should have it. The bot secret lets bots join. The controller secret also lets its owner start and stop battles.
- **The secrets are hidden** as dots until the player clicks **Show**, because the dialog can be on a big screen in front of a class. They are hidden again when the dialog is opened again.
- **Copy** beside each secret copies it without showing it.
- **Renew** makes both secrets new after a question that says what happens: bots and programs with the old ones can no longer join, and a running local server is restarted, which ends its battle. If the player answers no, nothing changes. If the player answers yes, the new secrets are kept also when the dialog is closed with **Cancel**.

When the secrets are off, the rows are disabled and show nothing. The secrets of remote servers are not changed, as they belong to somebody else's server and are already shown when it is edited.

## How it is built

The change is in the Swing client's settings and the Server Options dialog. The server, the protocol and the Bot APIs do not change. The texts come in all the languages the Swing client has. The settings file keeps its format, so secrets that exist already are the ones that are shown. If a player has written several secrets in the file, the first is shown and copied, as it is the one the Swing client uses itself, and the text says that there are more.

## What could go wrong

- **Assumption most likely to fail:** that restarting the server right after the secrets are renewed leaves the Swing client connected with the new controller secret, and not trying with the old one. This is built and tested first.
- **Alternative:** only show and copy, and let the player delete lines in the settings file to renew. That is less work, but a secret that has been seen by the wrong person should be easy to replace.
- **It could meet every criterion and still fail the player** if the player gives the controller secret to those who should only have the bot secret. The bot secret is therefore first, and the texts say who each one is for.
- **A copied secret stays on the clipboard.** That is what copying means, and the player can see it. Nothing is written to a log.

## What changes in the accepted requirements

This change is plan-less: no milestone asks for it. A new capability for the server options of the Swing client (CAP-031) with three criteria. No accepted criterion changes.

- **Integration:** when the secrets of the local server are on, the player can show each of them and copy each of them without showing it, and they are the ones the running server asks for. They are hidden until the player asks to see them, and are neither shown nor copied when they are off.
- **Integration:** when the player renews the secrets and confirms, both are new, a running local server is restarted with them, the Swing client can connect to it, and the old ones are refused.
- **Integration:** when the player does not confirm, the secrets and the running server are left as they were.

## Not part of this change

- Letting someone watch without being able to control the battle, which has its own place later in the plan about battles in the browser.
- Encryption in the local server. A proxy provides it, as the website now describes.

## Human evidence

The maintainer tried the dialog in the Swing client on Windows on 2026-12-27, from a jar built from this change, and said: "dialogen virker fint" (the dialog works fine). The maintainer did not describe which steps were tried. The correction of Cancel below was made afterwards.

## Found while building

**Cancel** in the Server Options did not undo anything, because each save replaced what it was to go back to. It now undoes the changes, except renewed secrets. The maintainer asked for faults to be corrected.
