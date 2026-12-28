# Sounds

Battles have sound from the start, both in the GUI and when you [watch in the browser](gui-battle-view.md#watching-in-the-browser). You hear gunshots, bullets that hit, collisions and explosions. The sounds are built in, so you do not have to install anything.

## Turning the sound on or off

Choose **Sound Options** under **Config** in the GUI. There you can turn all sounds on or off, turn each kind of sound on or off, and set the volume. The GUI remembers what you choose.

The page in the browser starts with the sound on or off, and with the volume, as you have set it in the GUI. If you change the sound on the page, it applies to that page only.

## Using your own sounds

You can replace one or more of the sounds in the GUI with your own [WAV] files:

1. Create a folder named `sounds` in the folder you start the GUI from. With the JAR file, that is normally the folder with the JAR file.
2. Put your WAV files in it, with the names below.
3. Start the GUI again.

```
[your tank royale directory]
├── robocode-tankroyale-gui-x.y.z.jar
└── sounds/
    ├── bots_collision.wav
    ├── bullet_hit.wav
    ├── bullets_collision.wav
    ├── death.wav
    ├── gunshot.wav
    └── wall_collision.wav
```

You only need the files you want to replace. The GUI plays the built-in sound for each file that is missing or that it cannot read. Your files must be in mono or stereo.

The page in the browser always plays the built-in sounds.

::: tip Did you install the sounds for an earlier version?
The GUI still uses the files in your `sounds` folder. If they are the older sounds, delete the folder to hear the new ones.
:::

## Version 1.7.0 and older

These versions have no sounds of their own. Download `sounds.zip` from the [sounds releases](https://github.com/robocode-dev/sounds/releases), and extract the `sounds` folder next to the JAR file as shown above.

[WAV]: https://en.wikipedia.org/wiki/WAV "WAV file"
