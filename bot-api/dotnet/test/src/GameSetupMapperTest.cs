using NUnit.Framework;
using Robocode.TankRoyale.BotApi.Mapper;

namespace Robocode.TankRoyale.BotApi.Tests;

[TestFixture]
[Category("Unit")]
public class GameSetupMapperTest
{
    private static Schema.GameSetup SchemaSetup(int? firstTurnTimeout) => new()
    {
        GameType = "classic",
        ArenaWidth = 801,
        ArenaHeight = 602,
        NumberOfRounds = 13,
        GunCoolingRate = 0.25,
        MaxInactivityTurns = 451,
        TurnTimeout = 30_007,
        ReadyTimeout = 1_000_003,
        FirstTurnTimeout = firstTurnTimeout
    };

    [Test]
    [Category("PRO-019")]
    public void TestPRO019_UnitPositive_FirstTurnTimeoutIsReportedFromTheGameSetup()
    {
        var setup = GameSetupMapper.Map(SchemaSetup(300_011));

        Assert.That(setup.FirstTurnTimeout, Is.EqualTo(300_011));
        Assert.That(setup.TurnTimeout, Is.EqualTo(30_007));
        Assert.That(setup.ReadyTimeout, Is.EqualTo(1_000_003));
        Assert.That(setup.MaxInactivityTurns, Is.EqualTo(451));
    }

    [Test]
    [Category("PRO-019")]
    public void TestPRO019_UnitNegative_AbsentFirstTurnTimeoutIsReportedAsTheTurnTimeout()
    {
        var setup = GameSetupMapper.Map(SchemaSetup(null));

        Assert.That(setup.FirstTurnTimeout, Is.EqualTo(30_007));
    }
}
