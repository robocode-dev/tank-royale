using System;
using System.Collections.Generic;
using System.Net;
using System.Net.Security;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Security.Cryptography.X509Certificates;
using System.Threading.Tasks;
using NUnit.Framework;

namespace Robocode.TankRoyale.BotApi.Tests;

/// <summary>
/// The message about a failed connection tells the address and the reason, and never the secret.
/// </summary>
[TestFixture]
[Category("RCV-003")]
[Property("Test-type", "Integration")]
[Property("Direction", "Negative")]
public class FailedConnectionTest
{
    private const string Secret = "the-secret-of-the-server";

    private sealed class TestBot : BaseBot
    {
        internal TestBot(string url) : base(new BotInfo("Test", "1.0", new List<string> { "Author" }, null, null, null,
            null, null, null, null), new Uri(url), Secret)
        {
        }
    }

    [Test]
    public void TellsThatTheServerDoesNotAnswer()
    {
        var listener = new TcpListener(IPAddress.Loopback, 0);
        listener.Start();
        var url = $"ws://localhost:{((IPEndPoint)listener.LocalEndpoint).Port}";
        listener.Stop();

        var error = Assert.Throws<BotException>(() => new TestBot(url).Start());

        Assert.That(error.InnerException, Is.Not.Null);
        Assert.That(error.GetBaseException(), Is.InstanceOf<SocketException>());
        Assert.That(error.Message, Does.Contain(url).And.Contain(error.GetBaseException().Message));
        Assert.That(error.Message, Does.Not.Contain(Secret));
    }

    [Test]
    public void TellsThatTheCertificateIsNotTrusted()
    {
        using var certificate = MakeCertificate();
        var listener = new TcpListener(IPAddress.Loopback, 0);
        listener.Start();
        var server = Task.Run(() =>
        {
            try
            {
                using var client = listener.AcceptTcpClient();
                using var stream = new SslStream(client.GetStream());
                stream.AuthenticateAsServer(certificate);
                stream.ReadByte(); // until the bot, which does not trust the certificate, hangs up
            }
            catch (Exception)
            {
                // the bot does not trust the certificate
            }
        });
        var url = $"wss://localhost:{((IPEndPoint)listener.LocalEndpoint).Port}";

        var error = Assert.Throws<BotException>(() => new TestBot(url).Start());
        listener.Stop();
        server.Wait(5000);

        Assert.That(error.Message, Does.Contain(url).And.Contain("certificate"));
        Assert.That(error.Message, Does.Not.Contain(Secret));
    }

    /// <summary>Makes a certificate for localhost that nobody trusts.</summary>
    private static X509Certificate2 MakeCertificate()
    {
        using var key = RSA.Create(2048);
        var request = new CertificateRequest("CN=localhost", key, HashAlgorithmName.SHA256, RSASignaturePadding.Pkcs1);
        var names = new SubjectAlternativeNameBuilder();
        names.AddDnsName("localhost");
        request.CertificateExtensions.Add(names.Build());
        using var made = request.CreateSelfSigned(DateTimeOffset.Now.AddDays(-1), DateTimeOffset.Now.AddDays(1));
        return new X509Certificate2(made.Export(X509ContentType.Pfx)); // Windows cannot use the key before it is exported
    }
}
