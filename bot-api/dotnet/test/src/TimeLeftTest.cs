using NUnit.Framework;
using Robocode.TankRoyale.BotApi.Internal;

namespace Robocode.TankRoyale.BotApi.Tests;

[TestFixture]
[Category("Unit")]
public class TimeLeftTest
{
    private static readonly GameSetup Setup = new("classic", 800, 600, 10, 0.1, 450, 30_007, 1_000_003, 300_011);

    [Test]
    [Category("PRO-019")]
    public void TestPRO019_UnitPositive_TimeLeftInTurn1IsCountedFromTheFirstTurnTimeout()
    {
        Assert.That(BaseBotInternals.TimeLeftMicros(Setup, 1, 100_000), Is.EqualTo(200_011));
    }

    [Test]
    [Category("PRO-019")]
    public void TestPRO019_UnitNegative_TimeLeftInLaterTurnsIsCountedFromTheTurnTimeout()
    {
        Assert.That(BaseBotInternals.TimeLeftMicros(Setup, 2, 10_000), Is.EqualTo(20_007));
        Assert.That(BaseBotInternals.TimeLeftMicros(Setup, 2, 100_000), Is.EqualTo(0));
    }
}
