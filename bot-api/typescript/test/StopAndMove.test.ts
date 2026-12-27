import { beforeEach, describe, expect, it } from "vitest";
import { Bot } from "../src/Bot.js";
import { BotInfo } from "../src/BotInfo.js";
import type { IBaseBot } from "../src/IBaseBot.js";
import { BaseBotInternals } from "../src/internal/BaseBotInternals.js";

/**
 * What is left of a move, which maximum counts, and what a bot does while it is stopped and when it resumes
 * (MOVE-002, MOVE-003, MOVE-004, MOVE-006). The
 * Java, .NET and Python twins are StopAndMoveTest.java, StopAndMoveTest.cs and test_stop_and_move.py.
 */
describe("TR-API-CMD-005: Moving, stopping and resuming", () => {
  let bot: Bot;
  let main: any;
  let worker: any;
  let queue: any[];
  let sent: any[];
  let turnNumber: number;
  let direction: number;

  // A bot in a worker, and the main thread that has the connection to the server. The ticks wait in the worker's queue
  // until the worker takes them, which it does not do while the bot is busy.
  beforeEach(() => {
    const info = new BotInfo("TestBot", "1.0", ["Author"], null, null, null, ["classic"], null, null);
    main = new BaseBotInternals({} as IBaseBot, info, null, undefined);
    bot = new (class extends Bot {
      constructor() { super(info); }
      override run(): void {}
    })();
    worker = (bot as any)._internals;
    queue = [];
    sent = [];
    turnNumber = 0;
    direction = 0;
    worker.workerMode = true;
    main.wsHandler = { sendBotIntent: (intent: any) => sent.push(intent) };
    main.mainPort = { postMessage: (message: any) => queue.push(structuredClone(message)) };
    worker.workerParentPort = { postMessage: (message: any) => main.handleWorkerMessage(structuredClone(message)) };
    tick(0);
    takeTicks();
  });

  function tick(speed: number, bodyTurn = 0, gunTurnMade = 0, radarTurnMade = 0, events: any[] = []): void {
    direction += bodyTurn;
    main.handleTick({
      type: "TickEventForBot", turnNumber: ++turnNumber, roundNumber: 1, bulletStates: [], events,
      gunTurnMade, radarTurnMade,
      botState: { energy: 100, x: 100, y: 100, speed, direction, gunDirection: 0, radarDirection: 0 },
    });
  }

  function takeTicks(): void {
    queue.splice(0).forEach((message) => worker.processWorkerMessage(message));
  }

  /** The bot sends its orders, and the server makes a turn with them. */
  function turn(speed: number, bodyTurn = 0, gunTurn = 0, radarTurn = 0): void {
    worker.sendIntentToMain();
    tick(speed, bodyTurn, gunTurn, radarTurn);
    takeTicks();
  }

  function expectRemaining(...expected: number[]): void {
    const remaining = [
      bot.getDistanceRemaining(), bot.getTurnRemaining(), bot.getGunTurnRemaining(), bot.getRadarTurnRemaining(),
    ];
    expect(remaining.map((value) => value + 0)).toEqual(expected);
  }

  function expectSent(targetSpeed: number, turnRate: number, gunTurnRate: number, radarTurnRate: number): void {
    expect(sent.at(-1)).toMatchObject({ targetSpeed, turnRate, gunTurnRate, radarTurnRate });
  }

  function moveAndTurn(): void {
    bot.setForward(100);
    bot.setTurnLeft(45);
    bot.setTurnGunLeft(90);
    bot.setTurnRadarLeft(200);
    turn(1, 10, 20, 45);
    expectRemaining(99, 35, 70, 155);
  }

  it("Positive: the distance is reduced by the speed in each turn", () => {
    bot.setForward(4);
    turn(1);
    expectRemaining(3, 0, 0, 0);
    turn(2);
    expectRemaining(1, 0, 0, 0);
    turn(1);
    expectRemaining(0, 0, 0, 0);
    turn(0);
    expectRemaining(0, 0, 0, 0);
  });

  it("Positive: nothing is left when the bot drove past its goal and stands still", () => {
    bot.setForward(100);
    turn(8);
    bot.setForward(1);
    turn(6);
    turn(4);
    turn(2);
    expectRemaining(-11, 0, 0, 0);
    turn(0);
    expectRemaining(0, 0, 0, 0);
    turn(0);
    expectSent(0, 0, 0, 0);
  });

  it("Negative: a turn made before the server knew of a move does not count", () => {
    bot.setForward(100);
    turn(1);
    bot.setForward(50);
    tick(2);
    takeTicks();
    turn(3);
    expectRemaining(47, 0, 0, 0);
  });

  it("Positive: the last maximum speed counts for a move", () => {
    turn(0);
    bot.setMaxSpeed(0);
    bot.setForward(100);
    bot.setMaxSpeed(8);
    turn(1);
    expectSent(1, 0, 0, 0);
    turn(2);
    turn(3);
    bot.setForward(100);
    bot.setMaxSpeed(2);
    turn(2);
    expectSent(2, 0, 0, 0);
    bot.setForward(Infinity);
    bot.setMaxSpeed(5);
    turn(3);
    expectSent(5, 0, 0, 0);
    bot.setMaxSpeed(2);
    turn(2);
    expectSent(2, 0, 0, 0);
  });

  it("Positive: the last maximums count for a target speed and turns", () => {
    bot.setTargetSpeed(8);
    bot.setTurnLeft(90);
    bot.setTurnGunLeft(90);
    bot.setTurnRadarLeft(90);
    bot.setMaxSpeed(1);
    bot.setMaxTurnRate(2);
    bot.setMaxGunTurnRate(3);
    bot.setMaxRadarTurnRate(4);
    turn(0);
    expectSent(1, 2, 3, 4);
    bot.setTargetSpeed(-8);
    bot.setTurnRate(-10);
    bot.setGunTurnRate(-20);
    bot.setRadarTurnRate(-45);
    bot.setMaxSpeed(5);
    bot.setMaxTurnRate(6);
    bot.setMaxGunTurnRate(7);
    bot.setMaxRadarTurnRate(8);
    turn(0);
    expectSent(-5, -6, -7, -8);
  });

  it("Negative: a new maximum does not start a stopped bot", () => {
    bot.setTargetSpeed(8);
    bot.setTurnRate(10);
    bot.setStop();
    bot.setMaxSpeed(5);
    bot.setMaxTurnRate(6);
    turn(0);
    expectSent(0, 0, 0, 0);
    bot.setResume();
    turn(1);
    expectSent(5, 6, 0, 0);
  });

  it("Positive: a stopped bot stays stopped", () => {
    moveAndTurn();
    bot.setStop();
    expectRemaining(0, 0, 0, 0);
    for (let i = 0; i < 3; i++) {
      turn(0);
      expectSent(0, 0, 0, 0);
      expectRemaining(0, 0, 0, 0);
      expect(bot.isStopped()).toBe(true);
    }
  });

  it("Positive: a stopped bot brakes and stays where it stands", () => {
    bot.setForward(100);
    turn(3);
    bot.setStop();
    for (const speed of [1, 0, 0]) {
      turn(speed);
      expectSent(0, 0, 0, 0);
      expectRemaining(0, 0, 0, 0);
    }
  });

  it("Positive: an order given while a stopped bot brakes is carried out", () => {
    bot.setForward(100);
    turn(8);
    bot.setStop();
    turn(6);
    reverseWhileBraking();
  });

  it("Positive: an order given while the bot brakes past its goal is carried out", () => {
    bot.setForward(100);
    turn(8);
    bot.setForward(1);
    turn(6);
    expectRemaining(-5, 0, 0, 0);
    reverseWhileBraking();
  });

  function reverseWhileBraking(): void {
    bot.setForward(-100);
    turn(4);
    turn(2);
    turn(0);
    expectRemaining(-106, 0, 0, 0);
    turn(-1);
    expectSent(-1, 0, 0, 0);
    expectRemaining(-105, 0, 0, 0);
  }

  it("Negative: a wall that the bot hits before the server knew of the stop ends the move for good", () => {
    moveAndTurn();
    bot.setStop();
    tick(0, 0, 0, 0, [{ type: "BotHitWallEvent", turnNumber: 3, victimId: 1 }]);
    takeTicks();
    bot.setResume();
    expectRemaining(0, 35, 70, 155);
  });

  it("Positive: a wall that the bot hits does not end a target speed", () => {
    bot.setTargetSpeed(5);
    turn(1);
    bot.setStop();
    tick(0, 0, 0, 0, [{ type: "BotHitWallEvent", turnNumber: 3, victimId: 1 }]);
    takeTicks();
    bot.setResume();
    turn(1);
    expectSent(5, 0, 0, 0);
  });

  it.each([
    ["ramming another bot before the server knew of the stop ends the move for good", true, 0],
    ["being hit by another bot does not end the move", false, 99],
  ])("Negative: %s", (_, rammed, distance) => {
    moveAndTurn();
    bot.setStop();
    tick(0, 0, 0, 0, [
      { type: "BotHitBotEvent", turnNumber: 3, victimId: 2, botId: 1, energy: 100, x: 100, y: 100, rammed },
    ]);
    takeTicks();
    bot.setResume();
    expectRemaining(distance, 35, 70, 155);
  });

  it("Positive: a wall that the bot hits before the server knew of an order does not end it", () => {
    bot.setForward(100);
    turn(8);
    bot.setStop();
    turn(6);
    bot.setForward(-100);
    tick(0, 0, 0, 0, [{ type: "BotHitWallEvent", turnNumber: 4, victimId: 1 }]);
    takeTicks();
    turn(-1);
    expectSent(-1, 0, 0, 0);
    expectRemaining(-99, 0, 0, 0);
  });

  it("Positive: a stopped bot keeps its rates from being sent", () => {
    bot.setTargetSpeed(5);
    bot.setTurnRate(4);
    bot.setGunTurnRate(3);
    bot.setRadarTurnRate(2);
    turn(1);
    bot.setStop();
    turn(0);
    turn(0);
    expectSent(0, 0, 0, 0);
    bot.setResume();
    turn(1);
    expectSent(5, 4, 3, 2);
    expectRemaining(Infinity, Infinity, Infinity, Infinity);
  });

  it("Positive: a bot that resumes gets back what it had left", () => {
    moveAndTurn();
    bot.setStop();
    turn(0);
    turn(0);
    bot.setResume();
    expectRemaining(99, 35, 70, 155);
    expect(bot.isStopped()).toBe(false);
    turn(1, 10, 20, 45);
    expectSent(1, 10, 30, 75);
    expectRemaining(98, 25, 50, 110);
  });

  it("Positive: an order given while stopped is carried out until the bot resumes", () => {
    moveAndTurn();
    bot.setStop();
    turn(0);
    bot.setForward(-20);
    turn(-1);
    expectSent(-1, 0, 0, 0);
    expectRemaining(-19, 0, 0, 0);
    bot.setStop(); // already stopped
    expectRemaining(-19, 0, 0, 0);
    bot.setResume();
    expectRemaining(99, 35, 70, 155);
  });

  it("Positive: a stop that overwrites saves the newest orders", () => {
    moveAndTurn();
    bot.setStop();
    turn(0);
    bot.setForward(-20);
    turn(-1);
    bot.setStop(true);
    expectRemaining(0, 0, 0, 0);
    turn(0);
    bot.setResume();
    expectRemaining(-19, 0, 0, 0);
  });

  it("Positive: a turn made before the server knew of the stop counts", () => {
    moveAndTurn();
    bot.setStop();
    tick(2, 0, 20);
    takeTicks();
    turn(0);
    expectRemaining(0, 0, 0, 0);
    bot.setResume();
    expectRemaining(97, 35, 50, 155);
  });

  it("Negative: a turn made before the server knew that the bot resumed does not count", () => {
    moveAndTurn();
    bot.setStop();
    turn(0);
    bot.setResume();
    tick(2, 0, 20);
    takeTicks();
    turn(1);
    expectRemaining(98, 35, 70, 155);
  });

  it("Negative: a tick that the worker takes after it sent the stop still counts for the orders before it", () => {
    moveAndTurn();
    tick(2, 0, 20);
    bot.setStop();
    worker.sendIntentToMain();
    takeTicks();
    expectRemaining(0, 0, 0, 0);
    bot.setResume();
    expectRemaining(97, 35, 50, 155);
  });
});
