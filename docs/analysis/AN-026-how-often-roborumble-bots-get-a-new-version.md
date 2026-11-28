---
id: AN-026
type: analysis
status: active
links: [P-007, M-039, ADR-059]
title: How often RoboRumble bots get a new version
---

# How often RoboRumble bots get a new version

## Question

How often may a bot get a new version in Tank Royale's Rumble without stopping the way authors normally work? Bot submissions are moderated by people, so the answer sets the [one-published-version-a-day rule](../decisions/ADR-059-one-published-bot-version-a-day.md).

## Method

RoboRumble and LiteRumble take their bots from one wiki page, `RoboRumble/Participants` on robowiki.net. It has one line per bot: name, version and a download address. Its edit history is the record of every new version.

On 2026-11-28 the history was read through the wiki's MediaWiki API, in batches of 50 revisions with pauses between them. First the metadata of every revision was read, then the page text of each revision from 2026-11-28 back three years. One revision with an empty list was left out.

A bot is its name without the version. A new version is a version of a name that the list had not held before; going back to an earlier version was counted apart.

## Findings

- **No limit and no moderation.** The page asks only that an author removes the old version when adding a new one, and lists technical requirements such as a packaged jar that runs on Java 17.
- **Most bots are never updated.** The list held about 1220 bots. In the three years it got 73 new bots and 202 new versions, spread over 49 bots: 4% of the list.
- **Updated bots get few versions a year.** An updated bot typically got 1 version a year. The busiest got 6 a year, and the most in any one week was 9.
- **Updates come in bursts.** The typical time between two new versions of the same bot was 1.7 days:

| Time since the bot's previous version | Share of new versions |
|---|---|
| under 1 hour | 9% |
| under 1 day | 40% |
| under 1 week | 76% |
| under 30 days | 91% |

## Conclusion

A limit of one published version a day leaves the ordinary pace untouched, since a fix can follow the next day, and it stops bursts such as nine versions in a week. A one-week limit would have stopped three quarters of the updates that happened, many of them quick fixes. Since Tank Royale lets a resend replace a version that waits for moderation, a fix before publication costs nothing. The day limit therefore only applies once a version is published.

## Limits

- RoboRumble's authors are a long-standing, small community. A new Rumble may see more first-week bursts from new authors, which the limit then stops by design.
- The measurement covers the one-on-one list only, not the melee and team lists.
