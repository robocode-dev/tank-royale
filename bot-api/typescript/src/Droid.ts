/**
 * Droid interface to turn your bot into a droid bot, which is used as a specialized team bot.
 * A droid has 20 additional energy points (120 in total from the start), but has no scanner!
 *
 * Because the droid has no scanner, it is 100% dependent on other team members to perform the scanning on its behalf
 * and communicate crucial information to the bot, e.g., the coordinates of target enemies.
 *
 * A team of droids plus at least one non-droid team robot can have an edge over another team without droids (and the
 * same number of robots) due to the additional 20 energy points.
 *
 * The first member of a team is the team leader, which starts with 100 additional energy points, i.e. 220 in total if
 * the leader is a droid. When the leader is destroyed, each teammate still in the battle, droid or not, loses 30 energy
 * points. A droid with 30 energy points or less is not destroyed by this, but is left with 0 and is disabled. See
 * {@link IBaseBot.getTeammateIds}.
 *
 * A droid must have the property `isDroid`, because `implements Droid` is only seen by the compiler. Without it the bot
 * joins as an ordinary bot. The compiler reports it, but tools that run the code without checking types do not:
 *
 * ```typescript
 * class MyDroid extends Bot implements Droid {
 *   readonly isDroid = true;
 * }
 * ```
 */
export abstract class Droid {
  /** Tells the server that the bot is a droid. It is read when the bot connects. */
  abstract readonly isDroid: true;
}
