using JetBrains.Annotations;

namespace Robocode.TankRoyale.BotApi;

/// <summary>
/// Droid interface to turn your bot into a droid bot, which is used as a specialized team bot.
/// A droid has 20 additional energy points (120 in total from the start), but has no scanner!
///
/// Because the droid has no scanner, it is 100% dependent on other team members to perform the scanning on its behalf
/// and communicate crucial information to the bot, e.g., the coordinates of target enemies.
///
/// A team of droids plus at least one non-droid team robot can have an edge over another team without droids (and the
/// same number of robots) due to the additional 20 energy points.
///
/// The first member of a team is the team leader, which starts with 100 additional energy points, i.e. 220 in total if
/// the leader is a droid. When the leader is destroyed, each teammate still in the battle, droid or not, loses 30 energy
/// points. A droid with 30 energy points or less is not destroyed by this, but is left with 0 and is disabled. See
/// <see cref="IBaseBot.TeammateIds"/>.
/// </summary>
[PublicAPI]
public interface Droid
{
}