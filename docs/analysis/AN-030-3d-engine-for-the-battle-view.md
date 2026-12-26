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

Three.js met the low-end limit on two old laptops with built-in graphics when the battle is seen from above and from the side without shadows. The older of the two, a MacBook Air, [missed it when following one bot](#measured-on-real-computers), and shadows are too slow for it. The comparison of the two engines is one trial by one maintainer's agent on one machine.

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

## Measured on real computers

On 2026-12-25 the maintainer ran the [benchmark page](../../web-ui/sketch/README.md#benchmark) of the web client sketch on three computers. It draws a recorded battle with 20 bots in Three.js, always at 1920x1080 here. Babylon.js was not run on them.

| Computer | Processor | Graphics | Screen | System and browser |
|---|---|---|---|---|
| Old MacBook Air (`MacBookAir7,2`), 8 GB | Intel Core i5-5250U, two cores, 1.6 GHz | Intel HD Graphics 6000, built in | 1440x900 | macOS Monterey 12.7.6, Safari 17.6 |
| Old gaming laptop (MSI GV72VR 7RF-666NE) | Exact model not recorded, 8 threads | Intel HD Graphics 630, built in. It also has an NVIDIA GTX 1060 with 6 GB, which was not used. | 1920x1080 | Ubuntu 26, Brave 155 |
| New desktop | AMD Ryzen 7 9800X3D | NVIDIA RTX 5070 Ti | 2560x1440 | Windows 11, Brave 159 |

Each cell gives the average frames per second, and the time 95 percent of the frames came within.

| View | Shadows | Old MacBook Air | Old Linux laptop | New desktop |
|---|---|---|---|---|
| Above | Off | 60, 18 ms | 93, 16.7 ms | 60, 16.8 ms |
| Side | Off | 59, 18 ms | 92, 16.7 ms | 60, 16.8 ms |
| Follow | Off | 54, **39 ms** | 74, 16.7 ms | 60, 16.8 ms |
| Above, fastest playback with skipped turns | Off | 60, 18 ms | 90, 16.7 ms | 60, 16.8 ms |
| Above | On | 27, 100 ms | 61, 16.8 ms | 60, 16.8 ms |
| Side | On | 26, 108 ms | 53, 25 ms | 60, 16.8 ms |
| Follow | On | 27, 129 ms | 50, 25.1 ms | 60, 16.8 ms |

The low-end limit is 95 percent of frames within 33.3 ms without shadows. The Linux laptop met it in every view, and also with shadows. The MacBook Air met it from above, from the side and at the fastest playback, but missed it when following one bot. Its average there was 54 frames per second, so the picture is mostly smooth with some long pauses between frames. With shadows it was not smooth in any view.

The desktop limit is for 2560x1440 with shadows. A separate run by the maintainer's agent on the same desktop gave 60 frames per second in every view, with 95 percent within 16.8 ms and drawing taking 1.6 to 2.2 ms. The 0.1 ms above the limit comes from the 60 Hz screen and not from the drawing.

The Linux laptop was sold for gaming, so its processor is stronger than that of a typical low-end laptop. The browser reported the built-in Intel graphics and not the NVIDIA card, so the figures are for the built-in graphics. The MacBook Air is the better example of a low-end laptop.

These are single runs. The frame rate cannot exceed the refresh rate of the screen. The page also times the drawing by itself, but on the Linux laptop that time was longer than the average time between shown frames, so it is not used to compare the computers. Only the battle view was measured, without names, consoles and sound.

## Checked in Firefox

On 2026-12-26 the maintainer's agent ran the click-through check of the [web client sketch](../../web-ui/sketch/README.md) in Firefox 162.0.1, the build that comes with Playwright, without a window on the Windows 11 desktop. Every check passed, among them the views from above, from the side and behind one bot, and the pages at phone size. Firefox warned that smooth shadow edges may look different on some graphics cards. The speed was not measured in Firefox, and nobody looked at the moving picture there.

## What this means

- The desktop limit is met by both with a wide margin on this machine, which is faster than a typical desktop.
- Neither engine met the low-end limit when drawing entirely without a graphics card. That is harsher than a laptop with built-in graphics.
- Three.js is usable on old laptops with built-in graphics, so the measurements support the choice of engine. The view that follows one bot was too expensive for the weakest machine. After these measurements the matt surfaces of the sketch (floor, walls and tracks) got a cheaper material, because the floor alone was about half the drawing time. In software drawing this cut the time for that view by about a quarter, and by about a third in its slowest frames. The MacBook Air has not been measured again.
- Shadows cost the old laptops much more than anything else measured. The sketch now turns them off by itself when a computer cannot keep up, and the web client should do the same.
- Looking at still pictures of one moment, colours, gun direction and radar direction can be told apart from above. Who fired is hard to tell when bots use the default bullet colour. A muzzle flash or a trail would help in either engine.
- Radar arcs reach outside the arena in both versions and need clipping.
- Three.js expects more to be built by hand. The trial needed nothing that was missing. Babylon.js offers more built in, such as an inspector and user interface controls, which the battle view does not need because the page around it is ordinary HTML.

## Not tested

Babylon.js on a low-end laptop and on macOS and Linux, Babylon.js in Firefox, the speed of Three.js in Firefox, Chrome, WebGPU, finished tank models, long sessions, and whether a viewer can follow a moving battle. The engine milestone in the [web client plan](../plans/P-009-web-first-battles.md) therefore stays open.
