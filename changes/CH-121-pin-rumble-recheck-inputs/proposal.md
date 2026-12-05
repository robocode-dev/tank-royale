---
id: CH-121
type: change
status: open
links: [P-007, M-040, CAP-014]
title: Pin the catalog and image for Rumble bot rechecks
---

# Pin the catalog and image for Rumble bot rechecks

The recheck of all active Rumble bots needs a stable list of exact bot versions and one container image for the run. The catalog can change while a batch is running, and a mutable image tag can point to different runtime contents between attempts. Start with a read-only command in the development bot repository that produces a manifest from one Git revision and one image digest. Include active individuals and teams, with their expected source hashes and member identities. Keep the bot source commit from the published catalog in the manifest.

The main risk is checking an obsolete version or an incomplete batch and treating the result as evidence against the current catalog. Reading the current working tree before each attempt would be simpler but could mix versions. Verify with a fixture that a catalog change after a snapshot cannot change the manifest for that snapshot. Stop when the catalog or image identity is missing or malformed. Even a reproducible manifest would fail a maintainer if it silently omitted teams or let a retired entry become a candidate.

The maintainer directed the read-only startup checks for individuals and then for teams. Execute individuals from the pinned source with the existing isolated moderation battle and verify each source hash first. For TwinDuel, verify the team's definition and both member versions, preserve repeated members, and use a reference team with disjoint members. A reference battle for each format must pass before the report assigns a failed battle to an entry. The current moderation image predates the runner's support for catalog team member identities. Verify the team checks with an immutable local image built from the Rumble client revision that uses Tank Royale 1.5.0. Retries, catalog updates, triggers and owner notifications belong to later slices. The plan serves participation without infrastructure administration. The corpus has no vision document.

Retry a failed individual or team battle once with the same verified files and image, using a fresh container. Record the attempt outcomes in order. A successful retry clears the failure. An infrastructure error stops the check for that entry without a bot failure verdict. Keep reference checks separate from bot retries.

Generate a catalog candidate from a complete trusted recheck report for the exact catalog revision and image. Record confirmed startup failures as temporary inactivity, keep versions available for future checks, and project inactive members onto dependent teams. A confirmed pass clears a startup hold. Normal catalog regeneration carries a direct hold to a replacement version until that version passes. Preserve retirement, disqualification, ownership and result history. The candidate is written to standard output for review. Hosted publication, owner notifications and the language-wide failure safeguard stay outside this step.

Before preparing catalog changes for a new image, stop if at least two active individual bots and at least half the active individuals of any one platform have confirmed startup failures. Exclude teams and previously inactive entries from this count. Treat a missing previous image as an unverified rollout. Return a distinct error with the affected platforms and counts.

Connect the safeguard to a manually dispatched workflow on the development repository's default branch. The recheck job can read the pinned catalog. Only a separate Issues job can send the alert, and only after the safeguard reports a platform failure cluster. Assign the issue to the configured maintainer or the operator who dispatched the run, and record a link to the run. The workflow never publishes a catalog candidate. Scheduled runs, catalog publication and bot-owner notifications remain separate work.

Work continues on the existing change branches. The configured Tank Royale allocator records permanent identity reservations. Publication follows the maintainer's explicit direction.

The hosted development trial needs the TwinDuel-compatible client. Until a compatible image is published, the development workflow can build the already tested client revision on its own runner and use the resulting immutable image ID. A run with unchecked entries cannot report a successful trial.

The review of the development workflow found that the candidate command could still accept skipped entries, a failed reference battle could stop the run without notifying the operator, and the hosted report was lost with the runner. Refuse skipped checks in the candidate command. Route reference failures to a distinct operator issue without attributing them to individual bots. Retain the completed report as a workflow artifact, including when candidate evaluation stops.

Allow the operator to opt in to publishing startup holds and recoveries in the development workflow. A separate job consumes the completed report from its own run and recalculates the catalog from the checked base before requesting App credentials. A comparison can change only the catalog, with the original bot source revision, ownership and history intact. Reuse the Publisher App to open the generated pull request and the Moderator App to approve its exact head. GitHub must require the pull request branch to be up to date at merge so the report cannot overwrite a later catalog. Keep the platform drill and ordinary previews read-only. Do not open a pull request for an unchanged catalog. Bot-owner notifications and scheduled triggers remain separate work.

Notify the catalog owner of a directly held bot version after its repeated startup failure is reflected in the published development catalog. Use a separate Issues job and look for the same bot version in both open and closed notices, so retrying the workflow or observing the same failed version does not send a second notice. Include the tested image and runtime details, an exact source-recheck command, and diagnostic evidence stripped of arbitrary output. Use retained passing reports for the last known working image when one is available. The dependency hold of a team is explained in the member's notice when it applies and does not become a separate startup-failure accusation. Test drills do not notify owners.
