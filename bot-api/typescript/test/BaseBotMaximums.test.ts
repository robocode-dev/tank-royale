import { beforeEach, describe, expect, it } from "vitest";
import { BaseBot } from "../src/BaseBot.js";
import { BotInfo } from "../src/BotInfo.js";

/**
 * The maximums count for what a BaseBot asked for in an earlier turn (MOVE-006). A base bot sends its rates once, and the
 * server goes on with them. The Java, .NET and Python twins are BaseBotMaximumsTest.java, BaseBotMaximumsTest.cs and
 * test_base_bot_maximums.py.
 */
describe("TR-API-CMD-005: The maximums of a base bot", () => {
  let bot: BaseBot;
  let worker: any;
  let sent: any[];
  let turnNumber: number;

  beforeEach(() => {
    const info = new BotInfo("TestBot", "1.0", ["Author"], null, null, null, ["classic"], null, null);
    bot = new (class extends BaseBot {
      constructor() { super(info); }
    })();
    worker = (bot as any)._internals;
    sent = [];
    turnNumber = 0;
    worker.workerMode = true;
    worker.workerParentPort = { postMessage: (message: any) => sent.push(structuredClone(message.intent)) };
    worker.waitForNextTurnWorker = tick;
    worker.roundStarter = () => {};
    startRound(1);
  });

  function tick(): void {
    worker.processWorkerMessage({
      type: "tick",
      data: {
        tick: {
          type: "TickEventForBot", turnNumber: ++turnNumber, roundNumber: 1, bulletStates: [], events: [],
          botState: { energy: 100, x: 100, y: 100, speed: 0, direction: 0, gunDirection: 0, radarDirection: 0 },
        },
      },
    });
  }

  function startRound(roundNumber: number): void {
    worker.processWorkerMessage({ type: "roundStarted", data: { roundNumber } });
    tick();
  }

  function setMaximums(speed: number, turnRate: number, gunTurnRate: number, radarTurnRate: number): void {
    bot.setMaxSpeed(speed);
    bot.setMaxTurnRate(turnRate);
    bot.setMaxGunTurnRate(gunTurnRate);
    bot.setMaxRadarTurnRate(radarTurnRate);
  }

  function expectNextIntent(...expected: (number | undefined)[]): void {
    bot.go();
    const { targetSpeed, turnRate, gunTurnRate, radarTurnRate } = sent.at(-1);
    expect([targetSpeed, turnRate, gunTurnRate, radarTurnRate]).toEqual(expected);
  }

  function askForRates(): void {
    bot.setTargetSpeed(8);
    bot.setTurnRate(10);
    bot.setGunTurnRate(20);
    bot.setRadarTurnRate(45);
    expectNextIntent(8, 10, 20, 45);
  }

  it("Positive: a new maximum counts for what the bot asked for in an earlier turn", () => {
    askForRates();
    setMaximums(1, 2, 3, 4);
    expectNextIntent(1, 2, 3, 4);
    bot.setStop();
    expectNextIntent(0, 0, 0, 0);
    setMaximums(5, 6, 7, 8);
    expectNextIntent(0, 0, 0, 0);
    bot.setResume();
    expectNextIntent(5, 6, 7, 8);
  });

  it("Negative: a new maximum does not bring back what the bot asked for in an earlier round", () => {
    askForRates();
    startRound(2);
    setMaximums(1, 2, 3, 4);
    expectNextIntent(undefined, undefined, undefined, undefined);
  });
});
