import { afterEach, describe, expect, it, vi } from "vitest";
import { BaseBot } from "../src/BaseBot.js";
import { BotInfo } from "../src/BotInfo.js";
import { GameSetup } from "../src/GameSetup.js";
import { TickEvent } from "../src/events/TickEvent.js";

const TURN_TIMEOUT = 30007;
const FIRST_TURN_TIMEOUT = 300011;
const TICK_START_MS = 1_000_000;

class TimeLeftBot extends BaseBot {
  constructor() {
    super(new BotInfo("TimeLeftTest", "1.0", ["Test"], null, null, null, ["classic"], null, null));
  }
  run() {}
}

/**
 * A bot in the given turn whose tick started at TICK_START_MS, set up the way the game-started and tick messages leave
 * the internals. The clock is then held at TICK_START_MS + elapsedMs.
 */
function botInTurn(turnNumber: number, roundNumber: number, elapsedMs: number): TimeLeftBot {
  const bot = new TimeLeftBot();
  const internals = (bot as any)._internals;
  internals.gameSetup = new GameSetup("classic", 800, 600, 10, 0.1, 450, TURN_TIMEOUT, 1000003, FIRST_TURN_TIMEOUT);
  internals.tickEvent = new TickEvent(turnNumber, roundNumber, null as any, [], []);
  internals.tickStartTime = TICK_START_MS;
  vi.spyOn(Date, "now").mockReturnValue(TICK_START_MS + elapsedMs);
  return bot;
}

describe("PRO-019", () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("testPRO019_UnitPositive_botTimeLeftInTurn1OfEveryRoundIsCountedFromTheFirstTurnTimeout", () => {
    // 100 ms into turn 1 there is still most of the first-turn timeout left, far more than a whole turn timeout
    expect(botInTurn(1, 1, 100).getTimeLeft()).toBe(FIRST_TURN_TIMEOUT - 100000);
    expect(botInTurn(1, 3, 100).getTimeLeft()).toBe(FIRST_TURN_TIMEOUT - 100000);
  });

  it("testPRO019_UnitPositive_botTimeLeftShrinksByOneThousandMicrosecondsPerElapsedMillisecond", () => {
    const bot = botInTurn(1, 1, 0);
    expect(bot.getTimeLeft()).toBe(FIRST_TURN_TIMEOUT);
    vi.spyOn(Date, "now").mockReturnValue(TICK_START_MS + 7);
    expect(bot.getTimeLeft()).toBe(FIRST_TURN_TIMEOUT - 7000);
  });

  it("testPRO019_UnitNegative_botTimeLeftInLaterTurnsIsCountedFromTheTurnTimeout", () => {
    expect(botInTurn(2, 1, 10).getTimeLeft()).toBe(TURN_TIMEOUT - 10000);
    expect(botInTurn(5, 1, 100).getTimeLeft()).toBe(0);
  });
});
