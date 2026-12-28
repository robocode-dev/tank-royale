---
id: CH-163
type: change
status: open
links: [G-001, CAP-006]
title: Do not count a destroyed bot's teammates as its enemies
---

The server tells each bot how many enemies are left. For a bot on a team that has just been destroyed, the number also includes its teammates that are still in the battle. This plan-less change makes the number mean the same for a destroyed bot as for a living one: the bots that are still in the battle and are not on its team.

## What was found

The Robocode API bridge runs classic robots on Tank Royale, and its robots read this number. In a team battle it became too high in the turn a robot was destroyed. The server looks up the bot's team in a list that holds only living bots. It finds no team for a destroyed bot, so every living bot counts as an enemy.

- **Who sees it:** the bot itself, through `getEnemyCount()` in its event handlers in the turn it is destroyed and in a later turn where it still gets an event, and observers such as the GUI, which get the number for every bot in every turn.
- **Who does not:** living bots, and bots without a team. Their number is right today and stays the same.

The protocol documents the number as the enemies that are alive in the round, so the documentation is already right. No acceptance criterion covers it, so this change adds one.

## The rule

The number is the count of living bots that are not the bot itself and not on its team, whether the bot itself is alive or destroyed. Bots and observers get the same number.

## How it is checked

- A test of the server with two teams and a bot without a team reads the messages sent to bots and to observers, before and after a bot on a team is destroyed.
- It also covers a destroyed bot without a team and a team whose bots are all destroyed.

## What could go wrong

- **Assumption most likely to fail:** that nobody relies on the higher number. A bot could only see it after its own destruction, when it can no longer act.
- **Bridge:** the bridge corrects the number itself for a destroyed robot, and does so for published servers. It has to look at the server's version, or work the number out in another way, before it is used with a server that has this change. That is a change in the bridge's own repository.
- **Alternative:** say in the documentation that the number is undefined after the bot is destroyed. That is cheaper, but observers show it, and the right number is just as easy to send.
