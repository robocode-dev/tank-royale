---
type: index
title: Analysis
---

# Analysis

Findings from spikes, investigations, and extractions — risks and unknowns retired *before* they are built on.

An analysis document (AN-xxx) records what was investigated, what was found, and what it means for plans and changes. Findings are **historical records**: written once at the end of a spike, then never rewritten — a later spike that learns more writes a new document. Plans and proposals cite findings instead of re-arguing them.

<!-- clue:index:start -->
- [AN-001 — OpenSpec extraction report](AN-001-openspec-extraction.md) · `active`
- [AN-002 — CombatTeam scoring and skipped-turn retest](AN-002-combatteam-retest.md) · `active`
- [AN-003 — SittingDroidTeam's zero score is compatible with a draw, but death timing is unobserved](AN-003-sittingdroidteam-inactivity-score-draw.md) · `active` — Source review found a valid path to a zero-scoring draw but no per-bot death timeline proving it occurred.
- [AN-014 — Rumble public onboarding and announcement readiness](AN-014-rumble-announcement-readiness.md) · `active` — Cross-repository audit identifies outside-contributor intake blockers and missing bot submission instructions before announcement.
- [AN-015 — Browser-submission implementation risks before outside-account verification](AN-015-rumble-browser-submission-review.md) · `active` — Does the prepared browser-form client implementation justify completing the outside-contributor result milestone?
- [AN-016 — Browser-submission regression evidence and prepared outside-account batch](AN-016-rumble-browser-submission-verification.md) · `active` — Client regressions and a locally validated real battle are prepared; outside-account posting and published-ranking evidence remain outstanding.
- [AN-017 — Outside-account result accepted, recovered and published in rankings](AN-017-rumble-outside-account-result-evidence.md) · `active` — The non-member's genuine form submission is receipted, acknowledged after transient API failures and reflected in public ranking data; human integration remains outstanding.
- [AN-018 — Four-language starter verification before live catalog submissions](AN-018-rumble-starter-validation.md) · `active` — Actual starter smoke, catalog generation and separate battles are verified; live first-bot and version-update merges remain outstanding.
- [AN-019 — Live Rumble bot submissions reach superseded and active catalog entries](AN-019-live-rumble-bot-submission.md) · `active` — The outside owner’s first bot and version update are merged and published; initial publisher failures were recovered manually, and the new association retry awaits a later live exercise.
- [AN-020 — Rumble contributor walkthrough and image verification](AN-020-rumble-contributor-walkthrough-verification.md) · `active` — At the recorded verification, the local browser-form path passed on Windows while the then-current published image still used the superseded token-based release.
- [AN-023 — Can an outside account join the Rumble with a browser sign-in and no hosted service](AN-023-outside-account-sign-in-experiment.md) · `active` — The Rumble participation plan (milestone M-028) needs proof that an ordinary GitHub account with no rights in the organization can sign in through a browser, register, submit a bot, submit a result…
- [AN-024 — Can the GitHub sign-in be saved in one Java-only file that works the same on every operating system](AN-024-saving-the-github-sign-in-in-one-java-only-file.md) · `active` — After a person signs in to GitHub, the program should keep the sign-in between runs so they are not asked every time.
- [AN-026 — How often RoboRumble bots get a new version](AN-026-how-often-roborumble-bots-get-a-new-version.md) · `active` — How often may a bot get a new version in Tank Royale's Rumble without stopping the way authors normally work?
- [AN-027 — A 300 ms first-turn timeout removes the turn-1 skips of heavy Classic robots run through the bridge](AN-027-first-turn-timeout-against-heavy-classic-robots.md) · `active` — Does the first-turn timeout at its 300 ms default stop heavy robots from skipping the first turn of a round?
- [AN-028 — The four Bot APIs need no warm-up before ready, and the TypeScript Bot API lost its tick 1 wake-up](AN-028-first-turn-cold-start-in-the-four-bot-apis.md) · `active` — Should the Bot APIs warm themselves up before they report ready?
- [AN-029 — Sharing battle control across clients and running bots from Rumble or GitHub](AN-029-battle-api-and-hosted-bots.md) · `active` — Can a CLI, agents, Swing and a web client share battle control when a local runner, a hosting service or another player might own the bots?
- [AN-030 — Comparing Three.js and Babylon.js for the web battle view](AN-030-3d-engine-for-the-battle-view.md) · `active` — Can a common web 3D engine show a full Tank Royale battle smoothly from above and from the side, and which one suits a solo maintainer best?
- [AN-031 — Who owns each bot when a local service runs a battle](AN-031-who-owns-each-bot-in-the-local-service.md) · `active` — Should the booter coordinate a battle session itself, or should a separate session owner use the booter to launch bots?
- [Trial of who owns each bot](AN-031-trial/README.md) — The throwaway code behind the finding on the local service.
<!-- clue:index:end -->
