import { describe, expect, it } from "vitest";
import { Bot } from "../src/Bot.js";
import { BotInfo } from "../src/BotInfo.js";
import { TickEvent } from "../src/events/TickEvent.js";
import type { BotState } from "../src/BotState.js";

/**
 * What is left of a turn of the gun and radar when the parts below carry them (TURN-004). The Java, .NET and Python twins
 * are RemainingTurnTest.java, RemainingTurnTest.cs and test_remaining_turn.py.
 */
describe("TR-API-CMD-004: Remaining turn of the gun and radar", () => {

  // Turns the gun 45 degrees and the radar 100, and tells what is left after one turn
  function remainingAfterOneTurn(independent: boolean): number[] {
    const info = new BotInfo("TestBot", "1.0", ["Author"], null, null, null, ["classic"], null, null);
    const bot = new (class extends Bot {
      constructor() { super(info); }
      override run(): void {}
    })();
    const base = (bot as any)._internals;
    const sent: any[] = [];
    base.workerParentPort = { postMessage: (message: any) => sent.push(message) };

    const tick = (turn: number, direction: number, gunDirection: number, radarDirection: number): void => {
      const state = { energy: 100, speed: 0, direction, gunDirection, radarDirection } as unknown as BotState;
      base.tickEvent = new TickEvent(turn, 1, state, [], []);
      (bot as any)._botInternals.processTurn();
    };

    tick(1, 0, 0, 0);
    bot.setAdjustGunForBodyTurn(independent);
    bot.setAdjustRadarForBodyTurn(independent);
    bot.setAdjustRadarForGunTurn(independent);
    bot.setTurnGunLeft(45);
    bot.setTurnRadarLeft(100);
    base.sendIntentToMain();
    expect(JSON.stringify(sent)).toContain('"gunTurnRate":30');
    expect(JSON.stringify(sent)).toContain('"radarTurnRate":75');

    // The body turned 10 degrees, and all motors turned at full speed
    tick(2, 10, 30, 75);
    return [bot.getGunTurnRemaining(), bot.getRadarTurnRemaining()];
  }

  it("Positive: what the body and gun carry does not count as turning", () => {
    expect(remainingAfterOneTurn(false)).toEqual([25, 55]);
  });

  it("Positive: the whole turn of independent parts counts", () => {
    expect(remainingAfterOneTurn(true)).toEqual([15, 25]);
  });
});
