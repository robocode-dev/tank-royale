# Robocode Tank Royale

<img src="gfx/Logo/Robocode-logo.svg" width="220" alt="Robocode logo">

**Build the best, destroy the rest!**

Program a tank and let it fight the tanks of others. You write the code that moves the tank, scans for enemies and fires the gun. When the battle starts, your code is on its own.

<img src="web/docs/public/images/robocode-battle-3d.webp" alt="A battle between nine tanks, seen in 3D while the camera slowly turns around the arena">

**[Install it](https://robocode.dev/articles/installation)** · **[Build your first bot](https://robocode.dev/tutorial/my-first-bot)** · **[Documentation](https://robocode.dev/)** · **[Download](https://github.com/robocode-dev/tank-royale/releases/latest)**

## 🤖 About

Robocode is a [programming game](https://en.wikipedia.org/wiki/Programming_game). You can use it to learn programming, to try out AI in a fast real-time game, or just to have fun competing.

The name **Robocode** is short for "Robot code" and comes from the [original game](https://robocode.sourceforge.io/) from 2001. **Robocode Tank Royale** is the next generation. Bots connect to the game over WebSocket, so they can be written in many languages and play against each other over a network or the internet.

## ✨ What you can do

- Write bots in Python, Java, .NET languages or TypeScript with the official Bot APIs.
- Watch battles with sound in the GUI, or in 3D in your browser. The 3D view is new and experimental, so [tell us what you think of it](https://robocode.dev/articles/gui-battle-view#give-feedback). You can also record battles and play them again.
- Build a [team](https://robocode.dev/articles/team-strategies) with a leader and droids that fight together against other teams.
- Bring your robots from Classic Robocode. The GUI has the [Robocode API bridge](https://github.com/robocode-dev/robocode-api-bridge) built in. Choose **Classic > Import Robots...** to [import them](https://robocode.dev/articles/gui-classic-robots) without changing their code.
- Compete in the Rumble, the ranked competition of the community. [Submit a bot](https://robocode.dev/rumble/bot-author-guide), [run ranked battles](https://robocode.dev/rumble/client-guide) and follow the [rankings](https://robocode-dev.github.io/rumble-data/).
- Run a server for a competition, or share one in a company, club, school or university. It can use [encrypted connections](https://robocode.dev/articles/encrypted-connections).
- Run battles from your own code with the [Battle Runner API](https://robocode.dev/api/battle-runner). It needs no GUI and is useful for tests, benchmarks and tournaments.

## 💻 Supported platforms

Tank Royale runs on Windows, macOS and Linux with Java 11 or newer.

| Bot API | Languages |
|---------|-----------|
| [Python](https://robocode.dev/api/python/) | Python |
| [Java (JVM)](https://robocode.dev/api/apis.html#java-jvm) | Java, Kotlin, Groovy, Scala, Clojure, Jython |
| [.NET](https://robocode.dev/api/apis.html#c-net) | C#, F#, Visual Basic, IronPython |
| [TypeScript / JavaScript](https://robocode.dev/api/apis.html#typescript-javascript) | TypeScript, JavaScript |

These four are the official Bot APIs. They behave the same way, so you can move from one to another without learning the game again. We do not add official Bot APIs for more languages.

You can write a bot in any other language that can use a WebSocket and follow the [protocol](schema/schemas/README.md). You can also make a Bot API for another language as a project of your own beside Tank Royale, and we will gladly link to it from the [API documentation](https://robocode.dev/api/apis.html). See the [Contributing Guide](CONTRIBUTING.md#contributing-a-bot-api) for how that works.

## 🌟 Explore more

- [The Book of Robocode](https://book.robocode.dev/) goes deeper into strategy, from [radar](https://book.robocode.dev/radar/radar-basics) and [targeting](https://book.robocode.dev/targeting/simple-targeting/head-on-targeting) to [movement](https://book.robocode.dev/movement/basic/movement-fundamentals-goto) and [energy](https://book.robocode.dev/energy-and-scoring/energy-as-a-resource).
- [Tank Royale Viewer](https://github.com/jandurovec/tank-royale-viewer) by [Jan Durovec](https://github.com/jandurovec) is a web-based viewer made for showing battles on big screens at competitions. It also plays recorded battles.

## ⚙️ Battle Runner API

The Battle Runner API runs battles from any JVM application:

```kotlin
BattleRunner.create { embeddedServer() }.use { runner ->
    val results = runner.runBattle(
        setup = BattleSetup.classic { numberOfRounds = 10 },
        bots  = listOf(BotEntry.of("/path/to/MyBot"), BotEntry.of("/path/to/EnemyBot"))
    )
    println("Winner: ${results.results.first().name}")
}
```

It is on Maven Central as `dev.robocode.tankroyale:robocode-tankroyale-runner`. See the [Battle Runner API docs](https://robocode.dev/api/battle-runner) or the [module README](runner/README.md).

## 🙌 Contributing

Bug reports, ideas and small fixes are welcome. If you would like a new feature, please [describe it](CONTRIBUTING.md#suggesting-a-feature) before you write any code, so that we can agree on whether it fits and how it should work. See the [Contributing Guide](CONTRIBUTING.md) for more.

Huge thanks to every [contributor](https://github.com/robocode-dev/tank-royale/graphs/contributors)!

## 👨‍💻 Maintainer

[@flemming-n-larsen](https://github.com/flemming-n-larsen)

[![Buy Me A Coffee](https://www.buymeacoffee.com/assets/img/custom_images/orange_img.png)](https://buymeacoffee.com/flemming.n.larsen)

## 📄 License

[Apache License 2.0](LICENSE)

Copyright © 2022 [Flemming N. Larsen](https://github.com/flemming-n-larsen)
