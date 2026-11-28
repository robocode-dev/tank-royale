---
id: CH-119
type: change
status: open
links: [P-007, M-039, CAP-014, CAP-016, G-004]
title: Keep contributors and moderators safe before the Rumble release - one new version a day, no build code in C# bots, a warning before contributing, and the sign-in App only on the bot copy
---

# Keep contributors and moderators safe before the Rumble release

This is a slice of the milestone that releases the complete Rumble menu (M-039) in the [Rumble participation plan](../../docs/plans/P-007-rumble-participation.md). It proceeds under the [simple-participation goal](../../docs/goals/G-004-simple-rumble-participation.md). It comes from a security review on 2026-11-28 of what runs on a contributor's computer, and from the maintainer's decision the same day on how often a bot may get a new version.

## Why

- **People moderate the bots.** Every new version that the automatic moderation cannot clear waits for a person. Nothing limits how often a bot gets one. A new version also starts its ranking over. The maintainer decided on 2026-11-28 that a bot gets at most one new version a day. The upload screen and the Rumble documentation must say so, and why. They must also advise the author to make sure the version is good enough first: train against other Rumble bots, and fix bugs before sending. In RoboRumble and LiteRumble, which have no limit and no moderation, 40% of new versions came within a day of the bot's previous version, and the typical updated bot got one version a year. A one-day limit would have stopped only the bursts. A one-week limit would also have stopped most quick fixes.
- **A C# bot could run code while it is built.** A C# bot is started with `dotnet run`, which builds it first on every contributor's computer. The bot repository's moderation compared launchers with the templates, but not the project file. A clean pull request could therefore be merged by the moderator App even when its project referenced an unrelated NuGet package or ran a command at build time. The same went for a `global.json` naming another SDK. This was fixed directly in the bot repository on 2026-11-28 (commit 86ba560), because it restores the existing rule that dependencies are limited to the official API. That fix has no criterion of its own yet. The desktop program's own check before sending does not know the rule either, so it would call such a bot fine and the Rumble would then refuse it.
- **Contributing runs other people's code with the contributor's rights.** Outside a container, a contribution session runs the catalog's bots as the contributor's own user. Such a bot can read and change what that user can, the saved sign-in included. The design accepts this, but says the contributor must accept it knowingly. The Download bots screen warns about other people's code. The Contribute battles screen, which runs that code unattended, does not.
- **A stolen sign-in reaches as far as the App is installed.** The sign-in App may write files, issues and pull requests. The readiness check accepts an installation on all of the account's repositories without a word. With such an installation, a sign-in read by a bot reaches every repository of the account, not only the bot copy.

## What changes

- **One published version a day, and only the last one before that counts.** A bot gets at most one published version per UTC day.
  - **Before a version is published**, the author may send again as often as they like. The new version replaces the waiting one in the same pull request. The desktop program and the command line already update the open pull request rather than open a new one. Moderation runs again on the new head, and a moderator's approval only ever binds the exact commit it saw, so a moderator sees only the last version.
  - **The bot repository's gate** refuses a submission when a merge into `main` already changed that bot's folder on the same UTC day, and the refusal names the next day it can be sent. It reads main's own merges, not the catalog, because the catalog is regenerated only after a merge, so a second pull request checked in between would not see the first. It applies only when a submission is checked, never when the catalog is regenerated after a merge.
  - **The fifth step of Submit or update bot** checks the same rule from the catalog, which lags main by the catalog's own pull request. It offers nothing to send and says when it can be sent. The bot repository's gate stays the one that decides.
  - **The submit screen** states the rule and the reason: people moderate the changes. It says that a version can be sent again until it is published, and the new one replaces the waiting one. It gives the advice: make sure the version is good enough, train against other Rumble bots first, and fix bugs before sending.
  - The bot author guide on robocode.dev and the bot repository's contributing guide say the same.
  - A decision record holds the rule and why; an analysis holds the RoboRumble numbers and how they were measured.
- **The C# build rule gets its criteria.** The bot repository's rule from 86ba560 is recorded: one project file of the template's shape referencing only the official API at one exact version, with no build steps, imports, conditions or build-changing files, and moderation for a project that differs from the template.
  - The desktop program's check before sending reports the same problems with stable codes and fixes, as it does for TypeScript dependencies.
- **A warning before contributing.** The Contribute battles screen says, before a session starts, that the bots are other people's code and run with the contributor's rights, that moderation does not make them safe, and that running the Rumble in its container is the safer way. It links to the container instructions.
- **The sign-in App only on the bot copy.** The readiness check no longer accepts an installation on all of the account's repositories.
  - It says why, and opens GitHub's page for changing the installation, where the person chooses only their copy of the bot repository.
  - The step that asks to install the App says to choose only that repository.
  - The command line gets the same answer, since it uses the same library.
- **Every text** is in English, Danish, Spanish and Catalan.

## Challenge

- **Assumption most likely to be wrong:** that a UTC calendar day is close enough to "a day". Two versions can come minutes apart across midnight UTC, and an author in another time zone sees the day change at another hour. A rolling 24 hours would be possible in the bot repository, from its merge times, but the desktop program reads only the catalog's dates. The calendar day stops bursts, which is the point, and both sides then say the same, so the change uses it and says "UTC day" where the author reads it.
- **Considered and taken: the last version counts.** The maintainer asked whether people could send several versions in a day with only the last one counting. Before publication that is how it works: a resend replaces the waiting version in the same pull request. After publication it is not taken. A published version is run in contributors' battles at once, and replacing it the same day would publish, run and discard versions, which is several versions a day for the moderators.
- **Second assumption:** that refusing an all-repositories installation does not drive people away. Changing an installation is one page on GitHub, which the screen opens. The cost is one extra step for a person who chose "all" and a much smaller reach for a stolen sign-in.
- **Credible alternative:** only warn about an all-repositories installation. A warning is read once and clicked away, while the reach of a stolen sign-in stays. A refusal with the way out shown is the honest default for a beta that runs strangers' code.
- **Cheapest test:**
  - the bot repository's daily rule against a catalog with a version added today and yesterday;
  - the fifth step with the same catalog in a fake;
  - the readiness check with an all, a selected-with-copy and a selected-without-copy installation in a fake;
  - the texts in every language.
- **Result that revises the work:** if the publication workflow, which regenerates the catalog after a merge, also runs the daily rule, a merged version could be refused after the fact and the catalog would stop. The rule must then run only when a submission is checked, never when the catalog is regenerated.
- **How it could pass every criterion and still fail the person:**
  - Someone who opens two pull requests for the same bot by hand on GitHub could have both waiting at once.
    - If both are checked before either merges, the one merged second finds that main has moved, and moderation sends it to a person.
    - If the second is checked after the first merged, the gate refuses it, since it reads main's merges.
    - The programs never open a second pull request for a bot.
  - The contribute warning can be read past. It is shown each time the screen opens, next to the button, not in a dialog.

## Out of scope

- Moderation with AI, a local moderation prompt, a time of day in the catalog, an arm64 container, and limits on how many results a contributor may send.
- Anything that stops a bot from reading files on the contributor's computer outside a container.

## Acceptance criteria

Test class Unit unless stated.

- **RBC-039: A bot gets at most one published version per UTC day.** The bot repository refuses a submission of a bot whose folder a merge into main already changed on the same UTC day, and names the next day. A resend that updates the waiting pull request is checked as that pull request. The rule is not applied when the catalog is regenerated after a merge. (Integration, in the bot repository; `@draft` until its external evidence can be registered, as the catalog's other bot repository criteria.)
- **RBC-040: A C# bot's project is limited to the template's shape.** The bot repository rejects a project that references anything but the official API at one exact version or holds build steps, imports, conditions or build-changing files. Moderation sends a project that differs from the template to a person. (Integration, in the bot repository; `@draft` as above.)
- **RBC-041: The desktop program's check reports the C# project rules** with a stable code, the file and a fix for each problem, and passes the template's project.
- **RCL-173: The Contribute battles screen warns before a session starts** that the bots are other people's code running with the contributor's rights, that moderation does not make them safe, and that the container is the safer way, with a link to its instructions; the text is in every language file.
- **RCL-174: An installation of the sign-in App on all of the account's repositories is not accepted.** The readiness check says why and names GitHub's page for changing the installation, the step that asks for the App says to choose only the copy, and an installation on selected repositories that holds the copy is ready as before.
- **RCL-175: The fifth step of Submit or update bot applies the one-version-a-day rule.** A bot that the catalog gave a version on the same UTC day gets a text with the day it can be sent and nothing offered to send; a catalog that cannot be read stops nothing, as for the other rules.
- **RCL-176: Submit or update bot states the rule, its reason, that a version can be sent again until it is published and then replaces the waiting one, and the advice** (good enough first, trained against other Rumble bots, bugs fixed) in every language, and the bot author guide says the same.

## Identity allocation

The change, the decision, the analysis and the criteria were reserved through the repository's Git coordination (`clue/id-allocator`).

## Human evidence

None of the criteria is a Human criterion. The maintainer's recorded trial of each screen belongs to the release milestone.
