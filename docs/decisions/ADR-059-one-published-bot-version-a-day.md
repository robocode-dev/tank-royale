---
id: ADR-059
type: decision
status: verified
links: [CAP-014, CAP-016, ADR-051, AN-026]
title: A bot gets at most one published version per UTC day, and a resend before publication replaces the waiting version
author: agent
accepted-by: Flemming N. Larsen (2026-11-28, Claude Code conversation)
---

# One published bot version a day

## Context

People moderate the bot submissions that the automatic moderation cannot clear ([automated moderation](ADR-051-automated-rumble-bot-moderation.md)), and their time is the scarce part of the Rumble. A new version also starts its ranking over, so frequent versions spend contributors' battles on rankings that never settle. Nothing limited how often a bot got a new version. RoboRumble and LiteRumble, which have no limit and no moderation, show that most bots are never updated and that updated bots come in bursts: a version, then a fix soon after ([measurements](../analysis/AN-026-how-often-roborumble-bots-get-a-new-version.md)).

## Decision

A bot gets at most one published version per UTC day. The bot repository refuses a submission of a bot whose folder a merge into main already changed on the same UTC day. It names the next day on which the bot can be sent. It reads main's merges rather than the catalog, which is regenerated only after a merge. The rule applies only when a submission is checked, never when the catalog is regenerated.

Before a version is published, the author may send again as often as they like. The new version replaces the waiting one in the same pull request, so only the last one counts and a moderator sees only that one.

The upload screen and the Rumble's documentation state the rule and its reason: people moderate the changes. They advise the author to make sure the version is good enough first, to train against other Rumble bots, and to fix bugs before sending.

## Alternatives

- **A week.** It would have stopped most quick fixes, which are most of the updates that do happen.
- **Several published versions a day, with only the last counting.** Every published version is run in contributors' battles at once, so this publishes, runs and discards versions, and the moderators see each one.
- **A rolling 24 hours.** The desktop program's pre-check reads only the catalog's dates, so the two sides would disagree. A calendar day stops the bursts just as well.
