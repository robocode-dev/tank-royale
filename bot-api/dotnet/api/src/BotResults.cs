using JetBrains.Annotations;

namespace Robocode.TankRoyale.BotApi;

/// <summary>
/// Represents individual bot results.
/// </summary>
[PublicAPI]
public sealed class BotResults
{
    /// <summary>
    /// The rank/placement of the bot, where 1 means 1st place, 4 means 4th place etc.
    /// </summary>
    /// <value>The rank of the bot for this battle.</value>
    public int Rank { get; }

    /// <summary>
    /// The accumulated survival score. Every bot still alive scores 50 points every time a bot on
    /// another team is defeated. A bot without a team counts as a team of its own.
    /// </summary>
    /// <value>The survival score.</value>
    public double Survival { get; }

    /// <summary>
    /// The last survivor score. When only one team is left, each of its bots still alive scores 10
    /// points for every bot on the other teams.
    /// </summary>
    /// <value>The last survivor score.</value>
    public double LastSurvivorBonus { get; }

    /// <summary>
    /// The bullet damage score. A bot scores 1 point for each point of damage it does to enemy
    /// bots. Hitting a teammate gives no points.
    /// </summary>
    /// <value>The bullet damage score.</value>
    public double BulletDamage { get; }

    /// <summary>
    /// The bullet kill-bonus. When a bot kills an enemy bot with a bullet, it scores an additional
    /// 20% of all the damage it and its teammates did to that bot.
    /// </summary>
    /// <value>The bullet kill-bonus.</value>
    public double BulletKillBonus { get; }

    /// <summary>
    /// The ram damage score. A bot scores 2 points for each point of damage it does by ramming
    /// enemy bots. Ramming is the act of deliberately driving into another bot. Ramming a teammate
    /// gives no points.
    /// </summary>
    /// <value>The ram damage score.</value>
    public double RamDamage { get; }

    /// <summary>
    /// The ram kill-bonus. When a bot kills an enemy bot by ramming it, it scores an additional 30%
    /// of all the damage it and its teammates did to that bot.
    /// </summary>
    /// <value>The ram kill-bonus.</value>
    public double RamKillBonus { get; }

    /// <summary>
    /// The total score is the sum of all scores and determines the ranking.
    /// </summary>
    /// <value>The total score.</value>
    public double TotalScore { get; }

    /// <summary>
    /// The number of 1st places for the bot.
    /// </summary>
    /// <value>The number of 1st places.</value>
    public double FirstPlaces { get; }

    /// <summary>
    /// The number of 2nd places for the bot.
    /// </summary>
    /// <value>The number of 2nd places.</value>
    public double SecondPlaces { get; }

    /// <summary>
    /// The number of 3rd places for the bot.
    /// </summary>
    /// <value>The number of 3rd places.</value>
    public double ThirdPlaces { get; }

    /// <summary>
    /// Initializes a new instance of the BotInfo class.
    /// </summary>
    /// <param name="rank">The rank/placement of the bot.</param>
    /// <param name="survival">The survival score.</param>
    /// <param name="lastSurvivorBonus">The last survivor score.</param>
    /// <param name="bulletDamage">The bullet damage score.</param>
    /// <param name="bulletKillBonus">The bullet kill bonus.</param>
    /// <param name="ramDamage">The ram damage score.</param>
    /// <param name="ramKillBonus">The ram kill bonus.</param>
    /// <param name="totalScore">The total score.</param>
    /// <param name="firstPlaces">The number of 1st places.</param>
    /// <param name="secondPlaces">The number of 2nd places.</param>
    /// <param name="thirdPlaces">The number of 3rd places.</param>
    public BotResults(int rank, double survival, double lastSurvivorBonus, double bulletDamage,
        double bulletKillBonus, double ramDamage, double ramKillBonus, double totalScore, double firstPlaces,
        double secondPlaces, double thirdPlaces)
    {
        Rank = rank;
        Survival = survival;
        LastSurvivorBonus = lastSurvivorBonus;
        BulletDamage = bulletDamage;
        BulletKillBonus = bulletKillBonus;
        RamDamage = ramDamage;
        RamKillBonus = ramKillBonus;
        TotalScore = totalScore;
        FirstPlaces = firstPlaces;
        SecondPlaces = secondPlaces;
        ThirdPlaces = thirdPlaces;
    }
}