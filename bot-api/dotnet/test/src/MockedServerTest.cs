using System;
using System.Threading;
using NUnit.Framework;

namespace Robocode.TankRoyale.BotApi.Tests;

[TestFixture]
[Category("Unit")]
[Category("UTL")]
[Property("ID", "TR-API-UTL-003")]
public class MockedServerTest : AbstractBotTest
{
    private const int BotReadyTimeoutMs = 10_000;

    [Test]
    public void AwaitBotHandshakeStopsWhenCanceled()
    {
        using var cancellation = new CancellationTokenSource(100);

        var exception = Assert.Throws<OperationCanceledException>(
            () => Server.AwaitBotHandshake(BotReadyTimeoutMs, cancellation.Token));

        Assert.That(exception!.CancellationToken, Is.EqualTo(cancellation.Token));
    }

    [Test]
    public void TestAwaitBotReady()
    {
        var bot = Start();
        Assert.That(Server.AwaitBotReady(BotReadyTimeoutMs), Is.True);
    }

    [Test]
    public void TestSetBotStateAndAwaitTick()
    {
        var bot = StartAndAwaitGameStarted();

        double newEnergy = 42.5;
        double newGunHeat = 0.33;

        bool ok = Server.SetBotStateAndAwaitTick(energy: newEnergy, gunHeat: newGunHeat);
        Assert.That(ok, Is.True);

        // wait until bot reflects the updated state
        bool reflected = AwaitCondition(() => Math.Abs(bot.Energy - newEnergy) < 1e-6, BotReadyTimeoutMs);
        Assert.That(reflected, Is.True);

        bool reflectedGunHeat = AwaitCondition(() => Math.Abs(bot.GunHeat - newGunHeat) < 1e-6, BotReadyTimeoutMs);
        Assert.That(reflectedGunHeat, Is.True);
    }

    // Note: ExecuteCommandAndGetIntent tests are implemented in Python only.
    // .NET and Java have different timing semantics that make intent capture
    // after property setting more complex. The core state sync tests above
    // verify cross-language parity. See CROSS-LANGUAGE-VERIFICATION.md for details.
}
