---
id: CAP-032-design
type: design
status: draft
links: [CAP-032, ADR-066]
title: Design notes for CAP-032 (battle sounds)
---

# CAP-032 design

## One set of files

The six files are in [`/sounds`](../../../sounds/README.md) with the script that makes them. The build of the web client copies them to its output, which the jar has in `web-client`. The Swing client reads them from there too, so the jar has them once. They are WAV files, because Java needs a library for MP3 and browsers play both. `:gui:smokeTest` opens the finished jar and fails when a sound is missing, is there twice or is not one of the six.

## Loading in the Swing client

`Sound.load` looks for the player's file in `sounds/` in the folder the program is started from, and uses the built-in one when that file is missing, is empty or has something else than sound in it. The same goes for a file with more than two channels, which Java can read but most computers cannot play that way. All sounds are read and converted to 16 bits when the program starts. A file with 8, 24 or 32 bits therefore works on computers whose sound card cannot play it directly, and a file Java cannot read is found before the battle and not during it.

## Equally loud in both clients

A volume of 50 leaves a quarter of the sound, in both clients. `SoundActions` has the same level and the same shortest time between two equal sounds for each kind as `sound.ts`, and `SoundTest` compares the numbers. It plays a battle as loud as the page does when the whole battle is seen from above. Weak bullets are quieter. The page also places the sounds from left to right and changes their pitch a little.

Turning the view around on the page does not make the sound quieter. Beside a followed bot, distance does, but only down to half the loudness of the whole battle.

## The setting on the page

The Swing client puts `sound=on` or `sound=off` and `volume` in the address it opens. A page that is already open does not follow later changes in the Swing client. The page sends no change back, because many only want to quiet the battle they are watching.
