---
id: CAP-014-design
type: design
status: draft
links: [CAP-014, ARCH-022, P-003, ADR-051]
title: Design notes for CAP-014 (rumble-bot-catalog)
provenance: inferred
reversal-cost: low
---

# CAP-014 design

The external `rumble-bots` repository is the authoritative source of reviewed bot source, while this corpus records its capability and contract. Its repository layout, validation policy, ownership model, license policy, governance, and source-run smoke checks are defined by [ARCH-022](../../design/rumble/bot-submission.md).

## Catalog contract

`bots/index.json` is generated after accepted changes and is never edited by contributors. Its top-level object contains a positive integer `schemaVersion`, an ISO-8601 `generatedAt` timestamp, the immutable generating Git `commit`, and a `bots` array.

Each bot entry contains `name`, `version`, `platform`, `path`, `sourceHash`, `owner`, `authors`, `addedAt`, and `status`. It also contains `teamMembers`, an immutable ordered list of catalog identities written as `name version`; the list is empty for an individual bot and contains exactly two active individual identities for a TwinDuel team. A member identity may occur twice because Battle Runner preserves repeated team slots. `sourceHash` uses the `sha256:<hex>` form and covers the entry's source tree, while the member identities let clients obtain and verify every source tree the team executes. Only `status: active` entries are eligible for matchmaking; `superseded`, `retired`, and `disqualified` entries remain historical metadata.

The catalog schema is additive within a schema version: readers ignore fields they do not understand, while a breaking structural change requires a new `schemaVersion`. Readers treat an absent `teamMembers` field as an empty list for compatibility. A client verifies every selected entry's source-tree hash after obtaining the cataloged source and must reject a mismatch.

## Automatic startup rechecks

The public catalog workflow rechecks bot startup monthly and when the Rumble client publishes an image. It pins the catalog commit and image digest in the retained report. Two startup failures in one run put a bot on hold. The entry stays in the catalog with status `inactive` and an `inactiveReason`, and its prior results remain in the ranking history. Later checks include held entries. A successful check clears the hold, and a team returns when both members and the team itself pass.

The workflow checks the current catalog and the client image digest immediately before preparing the availability pull request. GitHub requires the update branch to be current with main and the moderation check to pass. GHCR can publish a newer image between the digest check and the merge. The draft criterion for preventing publication from an outdated report stays unverified for that interval. When a platform-wide failure on a new or unverified image trips the safeguard, the workflow blocks publication and opens an issue for the moderators with the digest, failure counts, and a link to the report. An individual startup hold can open one owner issue per bot version after the public catalog confirms the hold.

## Runnable submission starters

The bot repository's `templates/` directory sits outside the active `bots/` tree. Individual starters contain matching configuration and launcher names, an official API source entry point and pinned dependency declarations. Authors copy and rename those inputs; JSON-only TwinDuel starters contain two explicit active member identities and no source or launchers. Shell scripts are committed executable, including when prepared on Windows.

The [runtime-dependency decision](../../decisions/ADR-050-official-bot-api-runtime-dependencies.md) permits the API's declared runtime dependencies while preserving the exclusion of unrelated bot libraries. TypeScript's official API needs its declared `ws` peer. Its launcher restores the committed lockfile in an isolated temporary run directory and uses Node's native TypeScript support; Java caches its official JAR externally, C# restores through `dotnet run` with generated output outside the source tree, and Python uses the interpreter and API environment prepared by the author. C# disables the native app host so it can run through `dotnet` when the generated output resides on a `noexec` temporary filesystem.

The validator checks TypeScript dependency manifests, lockfile consistency, the approved peer names and official registry resolutions, and rejects generated dependency directories in submissions.

A C# bot is built by `dotnet run` on every contributor's computer, and building can run code. So the validator also limits a C# bot to the template's project shape:
- one `<Name>.csproj` with `Sdk="Microsoft.NET.Sdk"`;
- known settings, and `Compile` globs inside the bot's folder;
- `Robocode.TankRoyale.BotApi` at one exact version;
- no other packages, targets, imports or conditions;
- no files that change how a project is built or restored, such as `global.json`, `NuGet.config`, `Directory.Build.*`, `.props`, `.targets` or `.rsp`.

Moderation sends a project that differs from the template to a person, as it does for launchers. The desktop program's own check before sending reports the same project rules with stable codes. It does not report the build-changing files, which its staged copy leaves out.

This is a deterministic review gate, not a security sandbox or a general dependency resolver. Future changes to the API's runtime dependency set require reviewing and updating that gate. Local smoke checks load the entry point and API, emit the expected ready marker and exit. GitHub's separate moderation path runs the submitted bot against a trusted reference through an embedded server for a complete round, inside a restricted container without credentials; only a clean, bot-only PR can be auto-merged by the moderator App. The trusted publisher pushes a generated branch, a narrowly scoped Publisher App opens its PR, and a separate credential-free check regenerates the catalog from `main` and compares the exact files before the moderator App approves and merges that PR. Uncertain source, team metadata and non-bot changes go to the Tank Royale Rumble moderators. The App verifies active membership in the organization's moderator team before accepting a human decision on a pending head; it leaves the human merge and required review in place. The [moderation decision](../../decisions/ADR-051-automated-rumble-bot-moderation.md) owns the trust boundary. Criteria remain draft in this corpus until external executable evidence can be registered.

A bot gets at most one published version per UTC day, because people moderate the submissions ([one-version-a-day decision](../../decisions/ADR-059-one-published-bot-version-a-day.md)). The moderation's assessment refuses a submission when a merge into main already changed the bot's folder on the same UTC day. It reads main's first-parent history rather than the catalog, which follows only after the catalog's own pull request. The refusal names the next day and says that closing and reopening the pull request, or pushing to it, checks it again. The rule lives only in the assessment, never in the catalog generator, so a merged version is never refused when the catalog is regenerated. A moderator's removal of a bot is not a submission and is never held by it. Until a version is published, a resend replaces the waiting version in the same pull request. The desktop program's pre-check reads the catalog's `addedAt`, the UTC day on which the catalog was generated. A version merged just before midnight UTC, or republished on a later day, is dated a day later than its merge, so the pre-check can stop such a bot one day longer than the gate does. It is rare and clears itself the next day.

The development catalog recheck can publish startup holds and recoveries through a separate job. The read-only job runs the battles and uploads its report. The publisher recomputes availability from that report and the checked catalog commit, then uses the existing Apps to open and verify a catalog-only pull request if statuses changed. GitHub requires an up-to-date pull request branch at merge. A publication may identify a previous image only if its digest matches the repository's recorded accepted image. When no previous image is supplied, the platform safeguard treats the image as unverified. The catalog retains its source commit, so result synchronization and bot downloads still refer to the correct sources.

The development workflow also accepts a release dispatch carrying the digest confirmed by the client publication job. On the first day of each month at 03:23 UTC, it resolves the public package's `latest` tag to a digest and runs the same check. Automatic runs select the current catalog at startup and preserve the exact digest and catalog revision throughout the check. Only the image still recommended by the package can change availability automatically. The image and catalog are checked again before publication. Configure the dispatch credential in the client repository and the alert assignee in the development catalog repository. GitHub can delay monthly runs or disable the schedule after 60 days without repository activity.

The owner-notice job runs after publication and checks the current catalog again before opening each issue. It matches the held bot's name, version and source hash, then uses the current catalog owner. Open and closed earlier notices suppress duplicates. Teams held only because of a member are listed in that member's notice. The uploaded report keeps the full sanitized trace from the latest attempt that produced one. The issue names that attempt and shows the first hundred lines. It records the tested image and links to the most recent available passing report even when its runtime versions were not recorded. If the history lookup fails, the notice still gives the current diagnosis. A runner-local image cannot be pulled by its ID. Its reproduction command builds a fresh image from the same client revision and prints the runtime versions for comparison.

## External evidence

The [distinct-entry participation policy](../../decisions/PDR-017-distinct-rumble-entries.md) allows human moderators to reject derivatives that retain substantially the same strategy without a substantial independent strategic contribution, including rewritten or camouflaged copies, while admitting licensed derivatives with substantial strategic contributions. The [submission design](../../design/rumble/bot-submission.md#distinct-ranked-entries) owns the moderation procedure. This judgment is separate from the existing automatic checks and can be raised through a dispute after automatic acceptance. The Human-class criterion RBC-012 is proven by the acceptance brief rather than an automated similarity classifier.

The external `robocode-dev/rumble-bots` repository holds the implementation and focused integration tests for RBC-001 through RBC-003 at merged commit `c735e6ff4`. [rumble-bots#3](https://github.com/robocode-dev/rumble-bots/pull/3) at `d58e6b5` adds RBC-004 positive and negative evidence for TwinDuel membership. Merged [rumble-data#12](https://github.com/robocode-dev/rumble-data/pull/12) adds RBC-005 evidence that normalized unchanged polls are not rewritten or aggregated and that changed bot/version catalogs enter the serialized publication path. Run each external repository's Python test suite to reproduce the evidence; criteria remain draft here until the external evidence can be registered in this corpus.
