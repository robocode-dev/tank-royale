---
id: CAP-030-design
type: design
status: draft
links: [CAP-030]
title: Design notes for CAP-030 (moving, stopping and resuming)
---

# CAP-030 design

`calcNewBotSpeed` on the server changes the speed of a bot that can move. Apart from that, only hitting a wall or ramming another bot changes it, to 0. A bot that passes a speed of 0 uses a part of the turn to brake and the rest to speed up. From a speed of 1 it brakes for half a turn, so it can reach a speed of 0.5 the other way.

The server turns the body, gun and radar before it moves the bot, as Classic Robocode does. The speed that limits the turn is therefore the one the bot read when it gave its orders, so it can work out its own path exactly as long as it hits nothing and is not disabled. Guns are fired before that, and collisions and scans come after the move.

The Bot APIs keep each order for a move or turn as one object with what is left of it. The object also tells if the bot asked for a rate, which goes on until the next order. When a turn has passed, `BotInternals` first counts what was made, and then works out the next intent from what is left.

What was made counts for the orders that were sent, and these need not be the ones the bot has now. A bot that is late has given new orders before the tick for the old ones arrives. Each time an intent is sent, `BotInternals` therefore notes which orders it held. Stopping puts the orders aside and starts with new ones, and resuming takes them back. A tick that is late then counts for the right orders without knowing that the bot stopped. The TypeScript Bot API runs the bot in a worker that can send an intent before it takes the last tick. Its main thread, which has the connection, passes on with each tick the ID of the intent that was sent last before the tick arrived.

An intent that is sent after the server ended the turn, but before its tick arrives, is taken for the one the server used. What was made in that turn then counts for the wrong orders, and hitting a wall or ramming another bot ends the wrong move.

In Java, .NET and Python one thread takes the ticks and another runs the bot. A tick is stored before its turn is counted, because the counting reads it. The bot's thread therefore waits for the number of the last counted turn and not for the tick. Otherwise it could go on in between, and the orders that `run()` gives first would be cleared with those of the round before. In TypeScript both share one thread, so this cannot happen.

In Java, .NET and Python a tick can arrive while the bot stops. The rates are then set again from the new orders, but an intent sent in that instant can still hold an old rate for one turn.

A stopped bot asks for a target speed of 0, so it brakes and stays where it comes to a stand. This differs from `setForward(0)`, which asks for a place. A bot that drives past that place turns around and drives back to it, unless it reaches a speed of exactly 0 first. Classic Robocode treats a stop as `setAhead(0)`, so a robot that stops at an odd speed drives back to where it stopped.

The maximum speed and turn rates belong to the bot and not to an order. `BaseBotInternals` keeps what the bot asked for beside the intent, which has the limited values, and works the intent out again when a maximum changes. The speed for a move over a distance depends on the maximum speed in more ways, so `BotInternals` works that out itself. The server goes on with the last rates it got when an intent has none, so what a `BaseBot` asked for is kept until the next round starts.

When a round or game starts, the Bot API drops the rates and the shot the bot asked for in the round before. What was asked for before the first intent of a round was sent is kept, so a bot that extends `BaseBot` directly can ask for a speed in its constructor, `onGameStarted` or `onRoundStarted`. A `Bot` starts each round without orders, because `BotInternals` clears them at the first tick.

In Java, .NET and Python a tick can also arrive while a late bot sets a maximum. One intent can then have a rate from before the tick or the maximum. The next tick puts the rate right, but not how far the bot moved or turned with it.

Two bots that drive into each other are one collision with two rammings. Each ramming costs both bots energy, and gives points for the damage to the other bot only, and none when that bot is a teammate. A collision without ramming only moves the bots back to where they were.

Whether a bot is driving past its goal is remembered for each order to move. Classic Robocode remembers it for the robot, and drops a new order the other way if the robot still brakes for the old one.

A blocking call such as `forward(100)` only skips a turn while the bot is stopped (TBA-104). In Classic Robocode it carries out the move.

A classic robot that stopped and resumed in many ways was compared on Classic Robocode and, through the bridge, on this server and Java Bot API. The robot moved, braked and counted its distance in the same way. Another robot that turned while it sped up, drove, braked and reversed followed the same path on both, turn by turn. Apart from the differences above, these remain:

- In Classic Robocode a robot that rams another robot does not turn its body in the next turn. In Tank Royale it does.
- In Classic Robocode the first stop in a round saves nothing, so the robot resumes with what was saved in the round before. This is an error in Classic Robocode.
- In Classic Robocode a robot that is stopped and stops again drops the orders it got while it was stopped. In Tank Royale the second stop has no effect, as the Bot API documentation says.

`BotSpeedTest` proves MOVE-001, `TurnProcessorTest` proves MOVE-005 and `CollisionDetectorTest` proves MOVE-007. The shared Bot API case [TR-API-CMD-005](../../../bot-api/tests/TEST-REGISTRY.md) proves MOVE-002, MOVE-003, MOVE-004 and MOVE-006 with a test in each language, such as `StopAndMoveTest`. `BaseBotMaximumsTest` proves MOVE-006 for a `BaseBot`, and MOVE-008. `TurnCountedTest` (TR-API-CMD-006) proves MOVE-009.
