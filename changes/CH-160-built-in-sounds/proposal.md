---
id: CH-160
type: change
status: open
links: [G-001, CAP-027, ADR-066]
title: The sounds are part of Tank Royale
---

Battles have sound as soon as Tank Royale is installed. Today a player has to find a second repository, download a zip file and put a folder in the right place before the Swing client makes a sound. The web client already has the sounds with it.

The maintainer has asked for this, and for the sounds to live in this repository so that every release has them.

## What was found

- The Swing client reads `sounds/` in the folder it is started from. Without it, it is silent, also when the player has turned the sound on. The maintainer met this in a trial and took it for a fault.
- The six sounds exist twice: as WAV files in the [sounds repository](https://github.com/robocode-dev/sounds), and as MP3 copies in `web-ui/sounds` for the web client.
- Since version 1.1.0 the sounds are made by a script, `make_sounds.py`. They contain no recordings and nothing by others, so there is no licence to follow.
- The WAV files take 0.9 MB in a jar and the MP3 copies 0.12 MB. Java plays WAV by itself but needs a library for MP3. Browsers play both.

## What the player gets

- **Sound from the start,** in the Swing client and on the page, with the jar and with every installer, because the installers contain the jar.
- **Their own sounds still win.** A WAV file in a `sounds/` folder next to the jar is used instead of the built-in one with the same name. Now one file is enough: the built-in sounds are used for the rest.
- **One place to turn it off.** The page starts with the sound on or off, and at the volume, as the Swing client is set. When it is off there, the page does not ask for a click to hear the battle either. What the player changes on the page applies to that page only, and does not change the Swing client. A page opened without the Swing client starts with the sound on, as now.
- **No more error message** about a missing folder in the sound options.
- **A volume that means the same in both places.** This was found while building. The Swing client turned the sounds down by about 37 dB at its default volume of 50, so they could hardly be heard, while the page turns them down by 12 dB at 50. The Swing client now follows the page. After listening, the maintainer preferred how loud the page is and asked for it as the default everywhere, so the Swing client also gives each kind of sound the same level as the page does with the battle seen from above, plays weak bullets more quietly, and does not play the same sound twice at once. The default volume stays at 50. On the page, a click or a drag in the battle made the sounds about 16 dB quieter, because the distance to the camera then counted. The page is now as loud when the view is turned around, and what is far from a followed bot is at least half as loud as with the battle seen from above.
- The jar grows from about 26.6 to 27.4 MB.

**Players who had no sound will hear it after the upgrade,** since the setting for sound is on by default. The changelog says so, and how to turn it off. The alternative is to leave it off until the player turns it on, but then most would never find out that there is sound.

A player who installed the older 1.0.0 sounds keeps them, because their folder wins. The changelog tells them to delete the folder to hear the new ones.

## Where the sounds live

- `/sounds` in this repository has the six WAV files, `make_sounds.py`, the credits and a short README. `/sounds` is taken out of `.gitignore`.
- The MP3 copies in `web-ui/sounds` are removed. The page and the Swing client use the same files, and the jar has them once.
- The history of the sounds repository is not brought along. It has the first set of sounds, which were made from recordings by others, and they are not used any more. The README says where the files come from.
- The sounds repository stays, because Tank Royale 1.7.0 and older need its release. When 1.8.0 is out, its README says that newer versions have the sounds built in, and the repository is archived. Both happen on GitHub and are done only when the maintainer says so.

**The maintainer's own checkout** has a `sounds/` folder in the same place, which Git ignores today. Git would replace it without a word when this change arrives. It has been compared with version 1.1.0 of the sounds, and the six WAV files are the same.

## How it is secured for the future

- The build fails if the finished jar lacks one of the six files, as it already does for the server and the page.
- A test plays each file through the same Java code as the Swing client uses, up to the point where a loudspeaker is needed, so a file in a format Java cannot read is found.
- A test checks that a file of the player's own wins and that the others are still built in.

## Documentation

- **Website:** the page *Installing sounds* becomes *Sounds*. It says that the sounds are built in, how to turn them on and off, how to use your own, and how to install them for 1.7.0 and older. It keeps its address, so old links work. The pages about installing, starting and configuring the GUI and about watching battles are brought in line, and so is the menu.
- **Release notes:** the template has a part that sends people to the sounds repository. It is removed.
- **Changelog, README and development guide:** the new feature, and how the sounds are made.
- **Decision about the 3D view:** it says that the web client uses the files from the sounds repository, and now points to `/sounds`.

All texts for users go through the same check for plain wording as the rest of 1.8.0.

## What could go wrong

- **Assumption most likely to fail:** that players want sound without asking for it. A class with thirty computers may not. It is one click to turn off, the choice is remembered, and the volume can be set. If it annoys people, the default can be changed in a later release without anything else changing.
- **Alternative:** MP3 for both. It saves 0.7 MB and costs a library that has to be kept and checked. The common small one is old and has another licence than Tank Royale.
- **Alternative:** keep the sounds in their own repository and fetch them during the build. Then a build needs the network and can fail for reasons outside this repository.
- **It could meet every criterion and still fail** if the sound is far too loud the first time. The maintainer therefore listens to it with the default volume before the digest.

## What changes in the accepted requirements

A new capability, **Battle sounds** (CAP-032), since no accepted one covers the sounds of the Swing client. The criteria get the prefix `SND`:

- **SND-001, integration:** the Swing client has a sound for each of the six events without any files beside the jar, as loud as on the page.
- **SND-002, integration:** a WAV file of the player's own replaces the built-in one with the same name, and a missing or unreadable one is replaced by the built-in.
- **SND-003, integration:** the finished jar has the six sounds once, and the page gets them from there.
- **SND-004, integration:** the page starts with the sound on or off and at the volume the Swing client is set to, and a change on the page leaves the Swing client's settings alone.
- **SND-005, human:** with a new installation, the battle is heard in the Swing client and on the page, at a volume that is comfortable.

No accepted criterion changes. The change is plan-less.

## Order

It is built when the experimental web client is on `main`, because both change the page, its build and the same parts of the website.

## Not part of this change

- The player's own sounds on the page. The page uses the built-in ones.
- Letting a change of the sound on the page change the Swing client. Many only want to quiet the battle they are watching. The feedback on the experimental page can show whether anybody misses it.
- The Swing client's switches for each kind of sound, on the page.
- New sounds, or other sounds than the six.
- Another place for the player's own sounds.

## Human evidence

On 2026-12-28 the maintainer listened to battles in the Swing client and on the page, started as a new installation with the default settings and no `sounds` folder (SND-005).

- **First version** (`b0b4e0a99`): "Lydstyrken på web ui er bedre. Måske kan vi bruge den som udgangspunkt som default i Tank Royale?" The Swing client then got the levels of the page.
- **Second version** (`6c5f79140`): "Lyden er svagere på web, selvom begge står til 50%?" The page turned the sound down after a click in the battle, which was corrected.
- **Third version** (`140d37b2a`): asked whether both are equally loud now and whether the volume is comfortable, the maintainer answered "ja, de er lige kraftige nu", and asked for the change to be made ready for acceptance.
