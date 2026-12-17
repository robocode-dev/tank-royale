---
id: ARCH-025
type: architecture
status: draft
links: [ADR-049, CAP-016]
title: "Rumble Design: User Documentation and Onboarding"
provenance: inferred
reversal-cost: low
---

# Rumble Design: User Documentation and Onboarding

> **Status: DRAFT** - design direction captured.
> Part of the [Tank Royale Rumble umbrella design](./README.md).

**Implementation note:** CH-034 delivered the audience quickstarts and landing page under `/web/docs/rumble/`. CH-045 adds `rankings.md` as the canonical scoring, version-eligibility, freshness, and history reference linked by the dashboard. The moderator guide stays with the published Rumble docs and links to repository governance. A separate onboarding page remains aspirational; onboarding instructions are currently folded into the client guide.

## Scope

The documentation the rumble ships for its users: what documents exist, who they serve, where they live, and the onboarding journeys they support. The other design documents describe how the system works; this one describes how a person finds out what to do. Documentation is participation infrastructure: every workflow that lacks a guide costs participants, and the rumble's health is measured in participants.

## Principles Applied to Docs

- **Separate internal docs from published docs.** In the Tank Royale repository, `/docs` is for architecture, design, the corpus records, and developer-facing material for maintainers, coding agents, and contributors. Published documentation for bot developers and battle contributors belongs under `/web`, consistent with the rest of the project.
- **Published docs fork with the system (P2).** User-facing Rumble documentation is plain Markdown under `/web/docs/rumble/` and is published with the Tank Royale website. A fork gets the complete manual automatically, and docs stay versioned in lockstep with the behavior they describe.
- **Repo-local policy stays near the repo it governs.** Submission rules that GitHub surfaces during PRs, such as `CONTRIBUTING.md` and `GOVERNANCE.md`, live at the root of `rumble-bots`. Data-repo operational material that is primarily for maintainers may live under `rumble-data/docs/`.
- **Task-oriented quickstarts first, reference second.** Each audience gets one "do this now" path with copy-paste commands; background and policy are linked, not inlined.
- **Docs follow the Tank Royale version.** Both rumble repositories are tagged at every engine pin change. The docs always describe the currently pinned engine, and old tags serve old readers without per-section "as of" markers.

## Audiences and Their Journeys

Three audiences, three journeys. Each journey below is also the table of contents of that audience's quickstart.

```mermaid
flowchart TD
    subgraph authorJ["Bot author"]
        A1["Read bot-author quickstart"] --> A2["Develop bot with official Bot API<br/>(practice mode against rumble bots)"]
        A2 --> A3["Declare license (SPDX field)"]
        A3 --> A4["Open PR to rumble-bots"]
        A4 --> A5["Fix validation findings,<br/>pass moderator review"]
        A5 --> A6["Merged: name reserved,<br/>bot enters matchmaking"]
        A6 --> A7["Watch ranking converge<br/>(run a client for priority)"]
    end

    subgraph runnerJ["Battle contributor"]
        B1["Read client quickstart"] --> B2["Pull client container<br/>(or run install script)"]
        B2 --> B3["One-time onboarding PR<br/>(register forge account + client id)"]
        B3 --> B4["Configure rumble-client.json"]
        B4 --> B5["Run a ranked battle<br/>and prepare pending batches"]
        B5 --> B6["Paste complete batches<br/>through the result form"]
        B6 --> B7["Collect receipts,<br/>check rankings and back up evidence"]
    end

    subgraph modJ["Moderator"]
        C1["Read moderator handbook"] --> C2["Review submissions<br/>(checklist + flagged findings)"]
        C2 --> C3["Handle name flags, disputes,<br/>quarantine, bans"]
        C3 --> C4["Operations runbook<br/>(cron re-enable, recovery checks, compaction)"]
    end

    style A6 fill:#27AE60,color:#fff
    style B5 fill:#27AE60,color:#fff
    style C4 fill:#2980B9,color:#fff
```

## The Document Set

| Document | Audience | Lives in | Content |
|----------|----------|----------|---------|
| Rumble ADRs | Maintainers, contributors, coding agents | `docs/decisions/` | One to several MADR decision records for the durable architecture choices: GitHub-backed serverless operation, repository split, event-sourced results, `behaviorVersion` epochs, supported ranked formats, and trust model. |
| Rumble architecture overview | Maintainers, contributors, coding agents | `docs/architecture/` | Contributor-facing architecture description of how `rumble-bots`, `rumble-data`, the client, CI workflows, and static dashboard fit together. |
| Rumble operational flows | Maintainers, contributors, coding agents | `docs/architecture/models/flows/` | Mermaid flow/sequence documents for bot submission, result submission, ingestion, aggregation, quarantine, compaction, and dashboard publication. |
| Rumble data model notes | Maintainers, contributors, coding agents | `docs/architecture/models/message-schema/` or adjacent architecture model docs | Stable descriptions of result records, batch envelopes, projections, matchmaking advice, client registration, and engine pin files without duplicating the capability criteria. |
| `README.md` (bots repo) | Everyone | `rumble-bots` | What the rumble is, links to every quickstart, link to dashboard |
| `CONTRIBUTING.md` | Bot authors | `rumble-bots` | Submission rules in full: booter convention, validation checks, SPDX field binding statement, DCO-style responsibility, review expectations |
| `GOVERNANCE.md` | Everyone | `rumble-bots` | Moderator team and rotation, bans and appeals, name disputes, lost-account adjudication |
| `web/docs/rumble/bot-author-guide.md` | Bot authors | Tank Royale web docs | Quickstart: first bot from template to merged PR; practice mode; 1v1, TwinDuel, and Melee entry rules; versioning rules; slots; license how-to |
| `web/docs/rumble/client-guide.md` | Battle contributors | Tank Royale web docs | Quickstart: container pull or install script, onboarding PR, configuration, ranked vs. practice, plain-text batch preparation, credential-free form posting, receipt collection, rankings, evidence backups and engine upgrades |
| `web/docs/rumble/onboarding.md` | Battle contributors | Tank Royale web docs | The one-time registration PR: what to add under `clients/`, which GitHub account posts the batch and what happens next; no submission token is required |
| `web/docs/rumble/rankings.md` | Everyone | Tank Royale web docs | Exact APS, samples and pairings, active bot versions, behavior epochs, update cadence, publication freshness, and immutable cumulative month snapshots |
| `docs/moderator-handbook.md` | Moderators | `rumble-data` | Review checklists, quarantine and ban procedures, spam handling, operations runbook (cron re-enablement, compaction, recovery checks) |
| Dashboard "Participate" page | Everyone | `rumble-data/site` | Static entry page linking every document above; the only doc that lives on the Pages site itself |

Notes:

- Internal Rumble architecture and ADR material belongs under `docs/`, because it is for game developers, contributors, and coding agents. User-facing docs for bot authors and battle contributors belong under `web/`.
- The moderator handbook doubles as the **bus-factor runbook** (P8): everything a successor needs is a document, not tribal knowledge. A maintainer can follow the docs in an isolated test environment whenever a recovery check is needed.
- The rankings guide owns APS, active-version eligibility, behavior epochs, update cadence, freshness, and historical snapshots. Audience quickstarts link to it rather than maintaining separate versions of the algorithm.
- Error messages link into the docs: every validation rejection and client refusal (engine-pin mismatch, unregistered account, license missing) carries the URL of the section that resolves it. Documentation nobody can find might as well not exist; error messages are where users actually are.
- `rumble-bots` ships a per-platform template bot directory (copy, rename, go) as the first step of the author quickstart, derived from the sample bots in the main Tank Royale repository.
- The dashboard links its APS explanation to the rankings guide; one public reference stays authoritative instead of drifting tooltip copy.

## Onboarding Friction Budget

The two journeys that must stay short, measured in steps a newcomer performs:

| Journey | Steps | Where it can go wrong |
|---------|-------|----------------------|
| First bot submitted | copy template, write bot, set license field, open PR | Validation failures must be self-explanatory; the guide shows the exact commands to run `validate_bot.py` locally first |
| First battle contributed | pull container, onboarding PR, configure, run, prepare and paste complete batches through the form, collect receipts and check rankings | Registration waits for moderator merge; every batch also needs contributor posting. Instructions must distinguish a prepared batch, a posted issue, accepted receipts and published scores. |

The accepted [browser-form submission decision](../../decisions/ADR-049-rumble-browser-form-submission.md) adds a manual posting step per batch in exchange for requiring no client submission credential or repository privileges. This is an explicit trade-off against the original automatic-submission journey, not an unattended workflow. Further growth needs a corresponding cut elsewhere; the friction budget remains a review criterion for future design changes. A future GitHub App requires its own evaluated authentication decision.
