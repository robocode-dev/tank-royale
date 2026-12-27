import { describe, expect, it } from "vitest";
import { Bot } from "../src/Bot.js";
import { BotInfo } from "../src/BotInfo.js";
import type { IBaseBot } from "../src/IBaseBot.js";
import { BaseBotInternals } from "../src/internal/BaseBotInternals.js";

/**
 * What is left of a turn of the gun and radar when the parts below carry them (TURN-004). The Java, .NET and Python twins
 * are RemainingTurnTest.java, RemainingTurnTest.cs and test_remaining_turn.py.
 */
describe("TR-API-CMD-004: Remaining turn of the gun and radar", () => {

  // A bot in a worker, and the main thread that has the connection to the server. The ticks wait in the worker's queue
  // until the worker takes them, which it does not do while the bot is busy.
  function turningBot() {
    const info = new BotInfo("TestBot", "1.0", ["Author"], null, null, null, ["classic"], null, null);
    const main = new BaseBotInternals({} as IBaseBot, info, null, undefined) as any;
    const bot = new (class extends Bot {
      constructor() { super(info); }
      override run(): void {}
    })();
    const worker = (bot as any)._internals;
    const queue: any[] = [];
    const sent: any[] = [];
    worker.workerMode = true;
    main.wsHandler = { sendBotIntent: (intent: any) => sent.push(intent) };
    main.mainPort = { postMessage: (message: any) => queue.push(structuredClone(message)) };
    worker.workerParentPort = { postMessage: (message: any) => main.handleWorkerMessage(structuredClone(message)) };

    return {
      bot,
      sent,
      send: (): void => worker.sendIntentToMain(),
      tick: (turnNumber: number, direction: number, gunDirection: number, radarDirection: number, made = {}): void =>
        main.handleTick({
          ...made, type: "TickEventForBot", turnNumber, roundNumber: 1, bulletStates: [], events: [],
          botState: { energy: 100, x: 100, y: 100, speed: 0, direction, gunDirection, radarDirection },
        }),
      takeTicks: (): void => queue.splice(0).forEach((message) => worker.processWorkerMessage(message)),
      setIndependent: (independent: boolean): void => {
        bot.setAdjustGunForBodyTurn(independent);
        bot.setAdjustRadarForBodyTurn(independent);
        bot.setAdjustRadarForGunTurn(independent);
      },
      remaining: (): number[] => [bot.getGunTurnRemaining(), bot.getRadarTurnRemaining()],
    };
  }

  // Turns the gun 45 degrees and the radar 100, and tells what is left after one turn
  function remainingAfterOneTurn(independent: boolean): number[] {
    const { bot, sent, send, tick, takeTicks, setIndependent, remaining } = turningBot();
    tick(1, 0, 0, 0);
    takeTicks();
    setIndependent(independent);
    bot.setTurnGunLeft(45);
    bot.setTurnRadarLeft(100);
    send();
    expect(sent).toMatchObject([{ gunTurnRate: 30, radarTurnRate: 75 }]);

    // The body turned 10 degrees, and all motors turned at full speed
    tick(2, 10, 30, 75);
    takeTicks();
    return remaining();
  }

  it("Positive: what the body and gun carry does not count as turning", () => {
    expect(remainingAfterOneTurn(false)).toEqual([25, 55]);
  });

  it("Positive: the whole turn of independent parts counts", () => {
    expect(remainingAfterOneTurn(true)).toEqual([15, 25]);
  });

  it("Positive: a late bot counts with the settings it sent for the turn", () => {
    const { bot, send, tick, takeTicks, setIndependent, remaining } = turningBot();
    tick(1, 0, 0, 0);
    takeTicks();
    bot.setTurnGunLeft(45);
    bot.setTurnRadarLeft(100);
    send();

    // The next turn is over before the bot sends the changed settings, and the worker takes its tick afterwards
    tick(2, 10, 30, 75);
    setIndependent(true);
    send();
    takeTicks();
    expect(remaining()).toEqual([25, 55]);

    // The server used the changed settings for the turn after that
    tick(3, 20, 50, 105);
    takeTicks();
    expect(remaining()).toEqual([5, 25]);
  });

  it("Positive: what the server tells was made counts", () => {
    const { bot, send, tick, takeTicks, setIndependent, remaining } = turningBot();
    tick(1, 0, 0, 0, { gunTurnMade: 0, radarTurnMade: 0 });
    takeTicks();
    bot.setTurnGunLeft(45);
    bot.setTurnRadarLeft(100);
    send();
    setIndependent(true);
    // Neither the settings that were sent nor the current ones fit what the server tells
    tick(2, 10, 30, 75, { gunTurnMade: 5, radarTurnMade: 7 });
    takeTicks();
    expect(remaining()).toEqual([40, 93]);
  });

  it("Positive: what was made while the bot was stopped counts when it resumes", () => {
    const { bot, send, tick, takeTicks, remaining } = turningBot();
    tick(1, 0, 0, 0, { gunTurnMade: 0, radarTurnMade: 0 });
    takeTicks();
    bot.setTurnGunLeft(45);
    bot.setTurnRadarLeft(100);
    send();
    bot.setStop();
    // The turn that ends after the bot has stopped, and then the first turn after it has resumed
    tick(2, 10, 30, 75, { gunTurnMade: 5, radarTurnMade: 7 });
    takeTicks();
    bot.setResume();
    send();
    tick(3, 10, 30, 75, { gunTurnMade: 5, radarTurnMade: 7 });
    takeTicks();
    expect(remaining()).toEqual([35, 86]);
  });
});
