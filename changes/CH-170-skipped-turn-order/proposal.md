---
id: CH-170
type: change
status: open
links: [G-001, CAP-006]
title: Tell a bot of its skipped turn before it gets the next turn
---

When a bot misses a turn, the server sends it a notice of the skipped turn and then the next turn. The turn is sent at once, but the notice is handed to a pool of threads, so it can arrive after the turn, or even after later turns. The bot is then told of a skipped turn when it is already busy with another one. The two-engine test of the Robocode API bridge that compares the events of a robot fails now and then for this reason, also with the released server 1.8.0.

This is a plan-less change, which the maintainer asked for on 2027-01-01.

## The rule

A bot gets the notice of a skipped turn before the turn that follows it. The server now sends the notice as it sends the turns: at once, in the order the game makes them. The connection only puts a message in its own queue, so the game does not wait for a slow bot.

If the connection of the bot has closed, the other bots still get their turn, and the bot is taken out of the battle as before.

A bot gets one notice for a turn. As before, it gets none when the round was over, or when it is destroyed in the next turn. Today it gets two when a controller turns breakpoint mode off while the server waits for the bot, and one of them names the next turn instead of the missed one. The review of this change found that.

Nothing changes in the messages themselves, in which turns are skipped or in the rules of the game, so the behavior version stays.

## How it is checked

- Tests on the server with every thread of the pool busy. They show that the notice comes before the next turn, that a bot which was in time gets no notice, that a bot the server no longer waits for at a breakpoint gets one, and that a closed connection does not stop the turn for the others.
- All tests of the server.
- A client that counts the order in which the messages arrive, with four bots that miss every turn of 1 ms. Before, 45 to 84 % of about 20,000 notices per run came after the next turn, in six runs. After, none did, in six runs.
- The same runs give the cost. In this worst case the server plays 1 to 2 % fewer turns in the same time, apart from single slow runs on both sides. Without skipped turns nothing is different.
- The bridge's test that fails now and then, in nine runs with each server. It failed once before and never after. That is too few failures to prove anything by itself.

## What could go wrong

- **Assumption most likely to fail:** that sending never makes the game wait. The library puts the message in a queue without a limit, and the turns are already sent this way.
- **Alternative:** send the turns through the pool too, with a fixed order for each bot. That adds a change of thread to every turn of every bot, to solve a problem that only the notice has.
