---
id: CH-122
type: change
status: open
links: [CAP-006]
title: Keep the team messages of every intent a bot sends within one turn
---

# Keep the team messages of every intent a bot sends within one turn

This change is plan-less: it corrects a defect found by the Robocode API bridge's conformance tests and serves no milestone.

## Why

A bot that sends a team message expects its teammates to receive it on the next turn. The server loses messages when a bot's intent reaches it after the turn it was meant for and the bot's next intent arrives before the server processes the following turn. The server clears its stored intents at each new turn, stores the late intent, and merges the next one into it. The merge replaces the stored intent's `teamMessages` with the new intent's list. Every Bot API sends that list on each intent, empty when there is nothing to send, so the late intent's messages are dropped without any error. The sender sees nothing wrong, and its teammates never receive the messages.

The Robocode API bridge found this on 2026-12-03: in its two-engine conformance suite, the messages a sender sent from a status handler during blocking movement vanished in rounds where the sender skipped the following turn, with Tank Royale 1.5.0. It affects every bot that skips a turn, in every language, with 1.4.0 and 1.5.0. Classic Robocode never loses a team message this way.

## What changes

- **The server keeps both intents' team messages.** When it merges a later intent into a stored intent for the same turn, the stored messages are kept, and the later intent's messages follow them in send order. All other intent fields keep their current meaning: a later value replaces an earlier one. The change is confined to the server's merge of incoming intents; the Bot APIs and the protocol schemas do not change.
- **A new criterion, PRO-016,** in the protocol capability states that team messages from every intent a bot sends for one turn are delivered on the next turn in send order. A unit test proves it, and one proves that an empty or absent list in the later intent removes nothing.
- **The changelog** records the correction under the next version.

## Challenge

The assumption most likely to fail is that appending cannot deliver more than the per-turn limits allow. Each intent is validated alone, so two merged intents can together carry more than one intent's count or byte budget. The messages are still delivered as separate events to teammates, and each sender's budget is spent per intent it sent in time for some turn; in practice the second set is the one the bot meant for the next turn. The credible alternative is to deliver the late intent's messages at once in a separate step, which needs more state in the turn loop for the same result. Another alternative is to make every Bot API omit an empty list, which would need a change in four languages and would still lose messages when both intents carry some. The cheapest useful test is a unit test of the merge, plus the bridge's two-engine team-message test with a locally built runner. If the bridge test still loses messages with the corrected server, the cause is elsewhere and this change stops.

An implementation could pass these tests and still fail bot authors by keeping messages from an intent the server later rejected. Validation happens before the merge and rejects a whole intent, so a rejected intent never reaches the stored one.

The same replacement also drops a late intent's standard output and error text. That is a separate, smaller loss and is left out of this change.
