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

The maintainer directed the next slice to proceed with read-only startup checks. Execute each individual bot from its pinned source with the existing isolated moderation battle and verify the source hash first. Prove the reference bots can run on the image before classifying a bot's failed battle. Results distinguish passed battles, bot failures, infrastructure errors and teams awaiting their own check. The current moderation image predates the runner's support for catalog team member identities, so a report records those teams without assigning a startup verdict. Retries, full team checks, catalog updates, triggers and owner notifications belong to later slices. The plan serves participation without infrastructure administration. The corpus has no vision document.

Both branches stay local. The configured Tank Royale allocator records the permanent identity reservations. This work opens no hosted pull request and runs no public recheck.
