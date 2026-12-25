---
id: AN-030
type: analysis
status: active
links: [P-009, ADR-066]
carried-by: [ADR-066]
title: Comparing Three.js and Babylon.js for the web battle view
---

# Comparing Three.js and Babylon.js for the web battle view

Can a common web 3D engine show a full Tank Royale battle smoothly from above and from the side, and which one suits a solo maintainer best? The maintainer choosing the engine for the [web battle view](../decisions/ADR-066-web-battle-view-renders-in-3d.md) uses the answer.

## Finding

Both engines can show the battle. Three.js is the recommended choice, mainly because it needs about a third of the download and less code for the same picture. Speed does not separate them clearly: Babylon.js was slower with default settings and close to Three.js once its own performance setting was turned on.

The low-end laptop requirement is not yet shown to be met by either engine, because no frame rate has been measured on such a laptop. The maintainer has since run the Three.js sketch on an old MacBook Air and found that it [ran very well](#seen-on-an-old-laptop). The measurements are one trial by one maintainer's agent on one machine.

## Evidence boundary

Prepared environment: Windows 11, AMD Ryzen 7 9800X3D, NVIDIA RTX 5070 Ti, Microsoft Edge 159 run headless, Node.js 24. Engines: Three.js 0.188.0 and Babylon.js core 9.40.0, both drawing with WebGL 2. The trial code is throwaway and is not in the repository.

The battle was one recorded melee round with 20 sample bots, 1,801 turns and up to 32 bullets at once. No accepted text says how large a battle the client must show, so 20 bots, twice the melee preset, is an assumption.

Before measuring, these limits were set: on a typical desktop at 2560x1440 with shadows, 95 percent of frames within 16.7 ms (60 frames per second); on a low-end laptop at 1920x1080 without shadows, 95 percent within 33.3 ms (30 frames per second).

## What was built

The same scene in each engine, with shared playback and interpolation code: tanks from simple shapes with separate body, turret, gun, radar and moving tracks, bot colours, bullets, hits, explosions, radar arcs, shadows, and debug graphics painted on the floor. Cameras look from above, from the side and from behind one bot. After the measurements, playback was also checked in Microsoft Edge and Brave: both versions ran without errors in six of six starts in each browser. An earlier version stopped at random on start because of a timing mistake in the shared playback code, which was no fault of either engine and did not touch the measurements. The recording had no debug graphics, so a sample drawing was supplied.

## Results

Every frame was drawn and waited for, so the screen's refresh rate did not hide the cost. Times are milliseconds per frame, 95th percentile, as the median of the runs.

| Condition | Three.js | Babylon.js |
|---|---|---|
| Desktop, shadows, from above and from the side | 1.8 | 2.5 |
| Desktop, no shadows | 1.6 | 1.8 to 1.9 |
| No graphics card (software drawing), 1080p, no shadows | 34 to 35 | 38 to 41 |
| No graphics card (software drawing), 1080p, shadows | 46 to 47 | 50 to 51 |

With the processor slowed six times, four further runs varied widely, so the range is given:

| Processor slowed six times, 1080p, from the side | Three.js | Babylon.js, default | Babylon.js, performance setting |
|---|---|---|---|
| Shadows | 10.7 to 12.7 | 17.1 to 27.6 | 11.8 to 19.7 |
| No shadows | 7.6 to 10.5 | 13.7 to 23.9 | 8.4 to 11.3 |

An earlier pair of runs under the same slowdown gave higher times for both, up to 18.8 ms for Three.js and 86.8 ms for default Babylon.js. The performance setting was not tried with software drawing or at full speed.

| Other | Three.js | Babylon.js |
|---|---|---|
| Code downloaded, compressed | 139 kB | 433 to 437 kB |
| Time to build the first picture | about 0.1 s | about 0.4 to 0.5 s |
| Trial code for the scene | 4.8 kB | 6.9 kB |

## Seen on an old laptop

On 2026-12-25 the maintainer ran the [sketch of the web client](../../web-ui/sketch/README.md), which draws a recorded battle with 20 bots in Three.js, on an old laptop and reported that it ran very well.

| Part | Value |
|---|---|
| Model | MacBook Air, `MacBookAir7,2` |
| Processor | Intel Core i5-5250U, two cores, 1.6 GHz |
| Graphics | Intel HD Graphics 6000, built in |
| Memory | 8 GB |
| Screen | 13 inches, 1440x900 |
| System | macOS Monterey 12.7.6 |
| Browser | Safari, version not recorded |

This is an impression and not a measurement. The frame rate and whether shadows were on were not recorded. The screen has about 63 percent of the pixels in the 1920x1080 the limit is set for, so a good result here does not by itself meet the limit. Babylon.js was not run on this laptop. The sketch now has a [benchmark page](../../web-ui/sketch/README.md#benchmark) that always draws at 1920x1080 or 2560x1440, so the laptop and other old computers can be measured against the limits.

## What this means

- The desktop limit is met by both with a wide margin on this machine, which is faster than a typical desktop.
- Neither engine met the low-end limit when drawing entirely without a graphics card. That is harsher than a laptop with built-in graphics, so it neither passes nor fails the requirement.
- The old MacBook Air suggests that Three.js is usable on an old laptop with built-in graphics. Nothing seen there speaks against the choice of engine.
- Looking at still pictures of one moment, colours, gun direction and radar direction can be told apart from above. Who fired is hard to tell when bots use the default bullet colour. A muzzle flash or a trail would help in either engine.
- Radar arcs reach outside the arena in both versions and need clipping.
- Three.js expects more to be built by hand. The trial needed nothing that was missing. Babylon.js offers more built in, such as an inspector and user interface controls, which the battle view does not need because the page around it is ordinary HTML.

## Not tested

Frame rate on a real low-end laptop, Linux, Firefox, Chrome, WebGPU, finished tank models, fast playback with skipped frames, long sessions, and whether a viewer can follow a moving battle. The engine milestone in the [web client plan](../plans/P-009-web-first-battles.md) therefore stays open.
