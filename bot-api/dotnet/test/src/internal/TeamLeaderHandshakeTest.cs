using System;
using NUnit.Framework;
using Robocode.TankRoyale.BotApi.Internal;

namespace Robocode.TankRoyale.BotApi.Tests.Internal;

[TestFixture]
[Category("Unit")]
public class TeamLeaderHandshakeTest
{
    [SetUp]
    [TearDown]
    public void ClearLeader() => Environment.SetEnvironmentVariable("TEAM_LEADER", null);

    private static bool? IsTeamLeaderInHandshake()
    {
        var info = BotInfo.Builder().SetName("Bot").SetVersion("1.0").AddAuthor("Author").Build();
        return BotHandshakeFactory.Create("session", info, false, null).IsTeamLeader;
    }

    [Test]
    [Category("TEAM-003")]
    [Property("ID", "TR-API-TCK-027")]
    [Property("Test-type", "Unit")]
    [Property("Direction", "Positive")]
    public void Tck027_HandshakeOfTeamLeaderSaysSo()
    {
        Environment.SetEnvironmentVariable("TEAM_LEADER", "true");
        Assert.That(IsTeamLeaderInHandshake(), Is.True);
    }

    [Test]
    [Category("TEAM-003")]
    [Property("ID", "TR-API-TCK-027")]
    [Property("Test-type", "Unit")]
    [Property("Direction", "Negative")]
    public void Tck027_HandshakeOfAnyOtherBotLeavesItOut()
    {
        Assert.That(IsTeamLeaderInHandshake(), Is.Null);
        Environment.SetEnvironmentVariable("TEAM_LEADER", "false");
        Assert.That(IsTeamLeaderInHandshake(), Is.Null);
    }
}
