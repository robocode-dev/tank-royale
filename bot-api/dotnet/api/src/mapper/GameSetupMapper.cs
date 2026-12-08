namespace Robocode.TankRoyale.BotApi.Mapper;

static class GameSetupMapper
{
    internal static GameSetup Map(Schema.GameSetup source)
    {
        return new GameSetup(
            source.GameType,
            source.ArenaWidth,
            source.ArenaHeight,
            source.NumberOfRounds,
            source.GunCoolingRate,
            source.MaxInactivityTurns,
            source.TurnTimeout,
            source.ReadyTimeout,
            // A server without a first-turn timeout applies the turn timeout to the first turn too
            source.FirstTurnTimeout ?? source.TurnTimeout
        );
    }
}