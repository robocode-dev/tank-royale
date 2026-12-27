namespace Robocode.TankRoyale.BotApi.Internal;

interface IStopResumeListener
{
    void OnStop();
    void OnResume();
    void OnMaxSpeedChanged();
}