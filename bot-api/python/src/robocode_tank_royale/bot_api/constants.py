"""
Constants for the Tank Royale Bot API.
"""

BOUNDING_CIRCLE_RADIUS = 18
"""
Radius of the bounding circle of the bot.
A bot gets hit by a bullet when the bullet gets inside this bounding circle.
"""

SCAN_RADIUS = 1200
"""
Radius of the radar's scan beam.
Bots within this radius are detectable by the radar.
"""

MAX_TURN_RATE = 10
"""
Maximum possible driving turn rate in degrees per turn.
The speed of the bot affects the turn rate.
Formula: MaxTurnRate - 0.75 x abs(speed)
"""

MAX_GUN_TURN_RATE = 20
"""
Maximum gun turn rate in degrees per turn.
"""

MAX_RADAR_TURN_RATE = 45
"""
Maximum radar turn rate in degrees per turn.
"""

MAX_SPEED = 8
"""
Maximum absolute speed in units per turn.
"""

MIN_FIREPOWER = 0.1
"""
Minimum firepower for the bot's gun.
A firepower between 0 and the minimum counts as the minimum.
"""

MAX_FIREPOWER = 3
"""
Maximum firepower for the bot's gun.
The gun cannot fire with power greater than this.
"""

MIN_BULLET_SPEED = 20 - 3 * MAX_FIREPOWER
"""
Minimum bullet speed in units per turn.
Derived using the formula: 20 - 3 x MAX_FIREPOWER.
"""

MAX_BULLET_SPEED = 20 - 3 * MIN_FIREPOWER
"""
Maximum bullet speed in units per turn.
Derived using the formula: 20 - 3 x MIN_FIREPOWER.
"""

ACCELERATION = 1
"""
Acceleration in units per turn.
Incremental increase in speed when moving forward.
"""

DECELERATION = -2
"""
Deceleration in units per turn.
Incremental decrease in speed when moving backward.
The bot brakes faster than it accelerates forward.
"""

INACTIVITY_ZAP = 0.1
"""
The amount of damage a bot receives per turn when the game's inactivity time limit is exceeded.
A bot that has not fired or been hit by a bullet for `max_inactivity_turns` consecutive turns
will lose this much energy every turn until it acts again.
"""

RAM_DAMAGE = 0.6
"""
The amount of damage both bots take each time one of them rams the other, which is 0.6 energy points.
When two bots ram each other, each of them takes this damage twice.
"""

STARTING_GUN_HEAT = 3.0
"""
The gun heat at the start of a round, which is 3.0. The gun cannot fire until its heat drops
to zero, cooling at the rate defined by the game setup's gun cooling rate.
"""

MAX_NUMBER_OF_TEAM_MESSAGES_PER_TURN = 64
"""Maximum physical team-message packets per turn."""
MAX_LOGICAL_TEAM_MESSAGES_PER_TURN = 128
"""Maximum logical messages counting entries in all batches per turn."""

TEAM_MESSAGE_MAX_SIZE = 48 * 1024
"""Maximum UTF-8 bytes of one compact JSON-encoded team-message packet (48 KiB)."""

TEAM_MESSAGES_MAX_BYTES_PER_TURN = 256 * 1024
"""Maximum UTF-8 bytes of the compact encoded teamMessages array per turn (256 KiB)."""
