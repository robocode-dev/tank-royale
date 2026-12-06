---
id: CH-124-tasks
type: tasks
status: open
links: [CH-124]
title: Verify and activate public Rumble startup checks
---

- [ ] Record the public rollout criteria before changing workflow behavior.
- [ ] Adapt the verified development workflow and exercise a read-only check on the public catalog.
- [ ] Confirm the public merge rule rejects stale catalog branches before enabling publication.
- [ ] Verify image dispatch, the monthly schedule, and the publication and notification safeguards before closing the milestone.

A local read-only run used the development recheck implementation to verify public catalog commit `4438e35d1ac82e0aef3b8f4aec3e17e2b1bc2ff7` with Rumble client 0.5.1 at `sha256:720e73dac0b8e95265c474ba61ce741fb0203c8a7371ae349b16192e96793447`. Both reference checks and all 12 active entries passed. The public catalog still had blob `7a1dc15e15de34b03a211bbb926f54e28b1ed445` after the run. The public workflow itself remains to be implemented and verified.
