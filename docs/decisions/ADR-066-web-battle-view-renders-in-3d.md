---
id: ADR-066
type: decision
status: verified
links: [VIS-001, P-009, ADR-065, AN-030]
title: The web client renders battles in 3D with Three.js
author: agent
accepted-by: Flemming N. Larsen (2026-12-26, Claude Code conversation)
supersedes: [ADR-064]
---

# ADR-066: The web client renders battles in 3D with Three.js

## Context

The Swing client shows a battle in one 2D view from above. The [web client](ADR-065-web-client-beside-swing.md) should offer several views of a battle, including one from the side. Building a 2D renderer first and a 3D renderer later would mean two renderers for one battle state.

## Decision

Every battle view in the web client renders one 3D scene with [Three.js](https://threejs.org/). The view from above is a camera looking straight down on that scene and keeps today's overview. The view from the side and any later view are other cameras on the same scene. No separate 2D renderer is built for the web client.

Bots are animated, and the scene has lighting and shadows.

Three.js was chosen over Babylon.js after a [trial with the same recorded battle in both](../analysis/AN-030-3d-engine-for-the-battle-view.md). Both showed the battle. Three.js needed about a third of the download and less code, and speed did not separate them clearly. Babylon.js offers more built in, but the trial needed none of it.

The choice is made before a test on a low-end laptop. If Three.js cannot reach the frame rate set for such a laptop, this decision is taken up again.

## How a battle looks and sounds

The maintainer settled the look with a [clickable sketch](../../web-ui/sketch/README.md) that plays a recorded battle. The web client follows it:

- A bot has the proportions of the [Tank Royale logo](../../gfx/Tank/Tank-logo.svg) seen from above, so it is as wide as it is long, tracks included. Each track sits tightly around four round wheels. The turret has a flat top, a short slope at the back and then a vertical rear wall. The barrel is slim, and the radar is a flattened, hollow bowl that opens forward.
- Body, turret, gun, radar, tracks and scan arc each use the colour the bot has set, and change when the bot changes it. The wheels follow the colour of the tracks. A bot that sets no colour gets the same defaults as in the Swing client.
- The radar beam is a translucent cone that leaves the radar bowl. Nothing is painted on the floor. Seen from above it covers the same sector as the scan arc in the Swing client: as wide as the angle the radar swept in the turn, and 1200 units long. It is flatter than a round cone, brightest where the radar points now, and fades out at the floor and the walls.
- A bullet is a ball of energy with a tail in its own colour and a glow that lights the floor. A dark bullet keeps its dark core and gets a pale glow, so it can still be seen.
- Explosions follow the timing, growth and colours of the Swing client, drawn as translucent spheres. A destroyed bot also breaks into pieces in its own current colours, which land on the floor and disappear after a while.
- Squares on the floor measure 100 by 100 units, which makes distances readable.
- The web client has a dark and a light theme with the colours of the Swing client's themes, and green for the main button and for what is chosen. It follows the system until the viewer chooses a theme. The arena is dark in both themes, as in the Swing client, but neutral grey and not black, so that shadows and dark bots can be seen.
- The battle indicator from the Swing client, designed by Jan Durovec, shows REC while the battle is recorded, LIVE or REPLAY, the round and the turn. LIVE is red while recording and otherwise blue.
- The timeline of a recorded battle marks each turn where a bot was destroyed with a skull, also as in the Swing client. The skull that ends a round is brighter. A click on a skull goes to that turn.
- The same six events have sound as in the Swing client, using the files from the [sounds repository](https://github.com/robocode-dev/sounds). The web client adds direction and distance, lets a more powerful bullet sound deeper, and has a switch and a volume control.

None of this changes the server or the protocol. Physics, hit areas and scores do not depend on the drawing.

## Consequences

Bots need animated 3D models, which costs modelling work that a 2D view did not. Rendering cost depends on the viewer's computer, so the view needs settings that lower the cost, such as turning shadows off. Tools that Three.js does not include have to be built or added when they are needed. The Swing client keeps its 2D view.
