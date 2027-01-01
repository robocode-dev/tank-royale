# Physics

## Measurements

### Time measurement

Robocode is turn-based, and hence time is measured in turns. With each turn, each bot receives new information and
events about what is going on in the arena. And with each turn, the bot needs to send new commands to the server.

A battle has one or more rounds, for example, 10 rounds. Turns and rounds are measured are provided as a number. Rounds
start at round number 1, and each round starts with turn number 1.

### Distance measurement

Distance in Robocode is measured as _units_ which are floating-point numbers using double precision.

## Movement

### Acceleration (a)

Bots accelerate at the rate of 1 unit per turn but decelerate at the rate of 2 units per turn. Hence, the bot is twice
as fast at braking than gaining speed. Robocode determines acceleration for your bot, based on the speed or distance
that is set as target for the bot.

### Speed / velocity (v)

The speed (velocity) equation is:

$v = a × t$

Hence speed = acceleration × time, or deceleration × time.

#### Maximum speed

The speed can never exceed 8 units per turn. Note that technically, velocity is a vector, but in Robocode we simply
assume the direction of the vector to be the bot's heading.

### Distance (d)

The distance formula is:

$d = vt$

Hence, distance = speed × time.

## Rotation

Rotation is measured in degrees in Robocode.

### Bot base rotation

If standing still (0 units/turn), the maximum rate is 10° per turn. But the turn rate of a bot is limited by its speed.

The maximum rate of rotation is:

$10 - \frac{3}{4}|v|$

This means that the faster you're moving, the slower you turn.

If moving with a max. speed of 8 units/turn, the maximum rate of rotation is only 4° per turn.

In each turn, a bot turns first and then moves in its new direction. The speed that limits the turn is the one the bot
had before it moved. It is the speed your bot reads when it decides what to do, so you can calculate exactly where the
bot will be, unless it hits a wall or another bot, or is disabled. A bot that stands still can turn 10° in the same turn
as it starts to drive.

### Gun rotation

The maximum rate of rotation is 20° per turn. This is added to the current rate of rotation of the body, which carries
the gun.

### Radar rotation

The maximum rate of rotation is 45° per turn. This is added to the current rate of rotation of the gun, which carries
the radar.

### How the parts carry each other

Think of the body, gun and radar as three parts with a motor each. The gun sits on the body, and the radar sits on the
gun. In each turn, a part turns by what it is carried plus what its own motor turns:

- **Body** = body motor (at most 10°)
- **Gun** = body + gun motor (at most 20°)
- **Radar** = gun + radar motor (at most 45°)

If the bot stands still and all three motors turn the same way at full speed, the radar turns 10° + 20° + 45° = 75° in
one turn. It scans everything it passes, so the bot has looked all the way around after 5 turns. With the radar motor
alone, it takes 8 turns.

### Independent gun and radar

A bot can ask for a gun or radar that is not turned by the parts below it:

| Setting (Java) | The motor also turns against |
|---|---|
| `setAdjustGunForBodyTurn(true)` | the body |
| `setAdjustRadarForGunTurn(true)` | the gun motor |
| `setAdjustRadarForBodyTurn(true)` | the body, unless the radar follows a gun that already does |

The part is still carried. Its motor turns the other way to make up for it, and this uses some of what the motor can
turn. Here the body turns 10° to the left, and the gun is independent of the body:

| The bot asks the gun to turn | The gun motor turns | The gun ends up |
|---|---|---|
| nothing | 10° right | where it was |
| 20° left | 10° left | 20° to the left |
| as far left as possible | 20° left | 30° to the left |
| as far right as possible | 20° right | 10° to the right |

An independent gun can therefore turn faster in the direction the body turns, and slower in the other direction. The
same applies to the radar. When a part needs to turn as fast as possible, turn the parts below it the same way.

The remaining turn, such as `getGunTurnRemaining()`, only counts down by the turn the bot asked for. Being carried by the
body does not bring a `setTurnGunLeft(45)` closer to its end.

> The original Robocode differs on two points. There, `setAdjustRadarForGunTurn` also sets the radar's setting for the
> body, unless the robot sets that one itself. And if the gun and radar are both independent of the body while the
> radar follows the gun, the radar makes up for the body twice and turns against it, even when the gun stands still.

## Bullets

### Firepower

The maximum firepower is 3 and the minimum firepower is 0.1. The amount of energy used on the firepower is subtracted
from the bot's energy.

A firepower above 3 counts as 3, and a firepower between 0 and 0.1 counts as 0.1. This holds for the bullet, the energy
it costs, and the gun heat. A bot does not fire with a firepower of 0 or less.

A bot cannot fire when it has less energy than the shot costs. A bot that spends all its energy on a shot is disabled at
once, until one of its bullets hits and gives it energy again.

### Bullet damage

Bullet damage depends on firepower. When a bullet hits a bot the damage is:

$4 × firepower$

If firepower > 1, it does additional damage:

$2 × (firepower - 1)$

### Bullet speed

The bullet speed (v) is constant and depends on the firepower used for firing the gun:

$20 - 3 × firepower$

This means that the maximum bullet speed is 19.7 units/turn with the minimum bullet power of 0.1, and the minimum bullet
speed is 11 units/turn with the maximum bullet power of 3.

### When a bullet hits

In each turn, the server does this in order:

1. It fires the guns.
2. It moves each bullet one step, which is as long as the speed of the bullet, and finds what it hit on the way.
3. It turns and moves the bots.

A bullet makes its first step in the turn it is fired. If it was fired in turn 10, it has flown one step at the end of turn
10 and three steps at the end of turn 12. In turn 12, it is tested against a bot where that bot was at the end of turn 11.

If a bullet could hit more than one thing in the same step, a bot comes first, then another bullet, and then the wall.

> Before version 1.8.1, the server told of a hit one turn earlier. A bullet could then hit another bullet in the turn it
> was fired.

### Gun heat

The gun gets heated when fired. The amount of gun heat produced is:

$1 + \frac{firepower}{5}$

Bots cannot fire if the gun heats > 0. The gun cools down a bit in every turn, also in the turn it is fired. All guns start hot at the start of each round and start at 3.

### Energy gain

Bots get awarded by receiving energy when one of their bullets hits another bot. The amount of energy received is:

$3 × firepower$

## Inactivity

A round must come to an end, also when nobody hits anybody. When no bullet has hit a bot for more than 450 turns in a
row, every bot loses 1 energy per turn. This stops when a bullet hits a bot again, and the turns are then counted from
the start. Moving, ramming, and shots that miss do not count. A bot that has less than 1 energy left is destroyed by
this, and the bots that survive it score for that. The number of turns can be changed in the rules of the game, and your
bot can read it with `getMaxInactivityTurns()`.

If every bot left is disabled and no bullet is in the air, the round ends at once, and nobody gets last-survivor points.

## Collisions

When a bot collides with another bot or a wall, it is stopped. The exception is a bot being hit by another bot, which it
is moving away from. In this case, the bot is not stopped.

### Bot collisions

Both bots take 0.6 damage for each bot that rams the other. If two bots drive into each other, both are ramming, and each
of them takes 1.2 damage in that turn.

### Ramming

If a bot drives into another bot, this counts as _ramming_, meaning that the bot is deliberately trying to hit the other
bot. Both bots take damage, but the ramming bot gets points for the damage to an enemy, and a bonus if it destroys the
enemy (see more under [Scoring](scoring.md)).

### Wall damage

When a bot hits a wall it will take damage depending on its speed (v):

$\frac{|v|}{2} - 1$

Hence, the higher speed the more damage.

Note that if the damage is negative, it is reduced to zero.
