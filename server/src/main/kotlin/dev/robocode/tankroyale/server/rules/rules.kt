package dev.robocode.tankroyale.server.rules

/** Arena minimum size (width / height) */
const val ARENA_MIN_SIZE = 400

/** Arena maximum size (width / height) */
const val ARENA_MAX_SIZE = 5000

/** Minimum gun cooling rate */
const val MIN_GUN_COOLING_RATE = 0.1

/** Maximum gun cooling rate */
const val MAX_GUN_COOLING_RATE = 3.0

/** Initial bot energy level */
const val INITIAL_BOT_ENERGY = 100.0

/** Initial droid bot energy level */
const val INITIAL_DROID_ENERGY = 120.0

/** Extra initial energy of a team leader, also when it is a droid */
const val TEAM_LEADER_EXTRA_ENERGY = 100.0

/** Energy that each teammate loses when the team leader is destroyed */
const val TEAM_LEADER_DEATH_ENERGY_LOSS = 30.0

/** Initial gun heat */
const val INITIAL_GUN_HEAT = 3.0

/** Bot bounding circle diameter */
const val BOT_BOUNDING_CIRCLE_DIAMETER = 36

/** Bot bounding circle radius */
const val BOT_BOUNDING_CIRCLE_RADIUS = BOT_BOUNDING_CIRCLE_DIAMETER / 2.0

/** Radar radius */
const val RADAR_RADIUS = 1200.0

/** Maximum driving turn rate */
const val MAX_TURN_RATE = 10.0

/** Maximum gun turn rate */
const val MAX_GUN_TURN_RATE = 20.0

/** Maximum radar turn rate */
const val MAX_RADAR_TURN_RATE = 45.0

/** Maximum forward speed */
const val MAX_FORWARD_SPEED = 8.0

/** Maximum backward speed */
const val MAX_BACKWARD_SPEED = -8.0

/** Minimum firepower */
const val MIN_FIREPOWER = 0.1

/** Maximum firepower */
const val MAX_FIREPOWER = 3.0

/** Minimum bullet speed */
val MIN_BULLET_SPEED = calcBulletSpeed(MAX_FIREPOWER)

/** Maximum bullet speed */
val MAX_BULLET_SPEED = calcBulletSpeed(MIN_FIREPOWER)

/** Acceleration */
const val ACCELERATION = 1.0

/** Deceleration */
const val DECELERATION = -2.0

/** Ram damage */
const val RAM_DAMAGE = 0.6

/** Energy gain factor, when bullet hits */
const val BULLET_HIT_ENERGY_GAIN_FACTOR = 3

/** Score per enemy bot defeated while the recipient remains alive */
const val SCORE_PER_SURVIVAL = 50.0

/** Last-survivor score per opposing bot */
const val BONUS_PER_LAST_SURVIVOR = 10.0

/** Score per bullet damage */
const val SCORE_PER_BULLET_DAMAGE = 1.0

/** Bonus per bullet kill */
const val BONUS_PER_BULLET_KILL = 0.20

/** Score per ram damage */
const val SCORE_PER_RAM_DAMAGE = 2.0

/** Bonus per ram kill */
const val BONUS_PER_RAM_KILL = 0.30

/**
 * The energy every bot loses per turn when no bullet has hit a bot for more than the maximum number of inactivity turns.
 * The Bot APIs have the same number in their `INACTIVITY_ZAP` constant.
 */
const val INACTIVITY_DAMAGE = 1.0

/** Max. UTF-8 bytes of an encoded team-message payload. */
const val MAX_TEAM_MESSAGE_SIZE = 48 * 1024

/** Max. number of team messages per turn */
const val MAX_NUMBER_OF_TEAM_MESSAGES_PER_TURN = 64

/** Max. logical team-message payloads across ordinary packets and batch entries per turn. */
const val MAX_LOGICAL_TEAM_MESSAGES_PER_TURN = 128

/** Max. UTF-8 bytes of the compact encoded teamMessages array per bot intent. */
const val MAX_TEAM_MESSAGES_BYTES_PER_TURN = 256 * 1024

/** Max. UTF-8 bytes of an incoming WebSocket text message. */
const val MAX_INBOUND_TEXT_BYTES = 1024 * 1024
