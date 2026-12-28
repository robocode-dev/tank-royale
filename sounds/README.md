# The sounds of a battle

The Swing client and the web client play these six files, and the build packs them once in the GUI jar. The build fails if one of them is missing there.

`make_sounds.py` makes them all, so they contain no recordings and nothing made by others. To change a sound, edit the script and run it from this folder with Python 3 and NumPy:

```bash
python make_sounds.py .
```

The script makes the same files every time. Commit the files together with the script, since the build does not run it. Keep the names and use 16-bit WAV, which Java can play without a library.

The files are the same as in version 1.1.0 of the [sounds repository](https://github.com/robocode-dev/sounds), which Tank Royale 1.7.0 and older still need.

| File | When it is heard |
|---|---|
| `gunshot.wav` | A bot fires |
| `bullet_hit.wav` | A bullet hits a bot |
| `bullets_collision.wav` | Two bullets hit each other |
| `wall_collision.wav` | A bot hits a wall |
| `bots_collision.wav` | Two bots hit each other |
| `death.wav` | A bot is destroyed |

Players can use their own files instead. See [Sounds](https://robocode.dev/articles/installing-sounds.html).
