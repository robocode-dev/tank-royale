import { BaseBotInternals, IStopResumeListener } from "./BaseBotInternals.js";
import { BotStoppedException } from "./BotStoppedException.js";
import { NextTurnEvent } from "./InternalEventHandlers.js";
import { HitBotEvent } from "../events/HitBotEvent.js";
import { MathUtil } from "../util/MathUtil.js";
import type { IBot } from "../IBot.js";

const MAX_SPEED = 8;

/**
 * Internal implementation for Bot — tracks remaining movement/turn values and
 * implements Nat Pavasant's optimal velocity algorithm.
 * Mirrors Java's BotInternals class.
 */
export class BotInternals implements IStopResumeListener {
  private readonly bot: IBot;
  private readonly base: BaseBotInternals;

  // Previous directions (for delta calculation)
  private previousDirection = 0;
  private previousGunDirection = 0;
  private previousRadarDirection = 0;
  private previousGunTurnMade = 0;
  private previousRadarTurnMade = 0;

  private orders = new Orders();
  // The orders in each sent intent, from the one that the server made the last turn with
  private sentOrders = new Map<number, Orders>();
  // What a stopped bot resumes with
  private savedOrders = this.orders;

  constructor(bot: IBot, base: BaseBotInternals) {
    this.bot = bot;
    this.base = base;
    base.setStopResumeListener(this);
    base.setSendIntentHandler((intentId) => this.sentOrders.set(intentId, this.orders.copy()));

    const ih = base.internalEventHandlers;
    // Priority 110 — runs BEFORE BaseBotInternals.onNextTurn (priority 100) which notifies worker
    ih.onNextTurn.subscribe((e: NextTurnEvent) => this.onNextTurn(e), 110);
    // Stop the previous bot thread before BaseBotInternals.onRoundStarted (priority 100)
    // clears the previous tick and event queue. Otherwise a custom-event condition still
    // running on the old worker can read state after the tick is cleared.
    ih.onRoundStarted.subscribe(() => {
      this.base.stopThread();
      this.base.invalidateThreadOwnership();
    }, 110);
    // Start the replacement only after BaseBotInternals.onRoundStarted has reset state. A
    // replacement started too early can observe the previous round's tick as its first tick.
    // It must also wait for the bot's own handler, because the worker returns from the start
    // only when the bot's run has ended.
    base.setRoundStarter(() => this.onRoundStartedPrewarm());
    ih.onGameAborted.subscribe(() => base.stopThread(), 100);
    ih.onRoundEnded.subscribe(() => base.stopThread(), 90);
    ih.onGameEnded.subscribe(() => base.stopThread(), 90);
    ih.onDisconnected.subscribe(() => base.stopThread(), 90);
    ih.onDeath.subscribe(() => base.stopThread(), 90);
    ih.onHitWall.subscribe(() => this.endMove(), 90);
    ih.onHitBot.subscribe((e) => {
      if ((e as unknown as HitBotEvent).isRammed) this.endMove();
    }, 90);
  }

  private onNextTurn(e: NextTurnEvent): void {
    if (e.tickEvent.turnNumber === 1) {
      this.onFirstTurn();
    }
    this.processTurn();
  }

  private onRoundStartedPrewarm(): void {
    if (this.base.isWorkerMode()) {
      this.clearRemaining();
      this.base.startThread(this.bot);
    }
  }

  private onFirstTurn(): void {
    if (!this.base.isWorkerMode()) {
      // Non-worker (legacy) mode: start thread at tick 1 as before.
      this.base.stopThread();
    }
    this.clearRemaining();
    if (!this.base.isWorkerMode()) {
      this.base.startThread(this.bot);
    }
  }

  private clearRemaining(): void {
    this.orders = new Orders();
    this.sentOrders.clear();
    // tickEvent may be null when called from onRoundStartedPrewarm (before turn 1 tick arrives)
    if (this.base.getCurrentTickOrNull() != null) {
      this.previousDirection = this.bot.getDirection();
      this.previousGunDirection = this.bot.getGunDirection();
      this.previousRadarDirection = this.bot.getRadarDirection();
    } else {
      this.previousDirection = 0;
      this.previousGunDirection = 0;
      this.previousRadarDirection = 0;
    }
    this.previousGunTurnMade = this.base.getGunTurnMade();
    this.previousRadarTurnMade = this.base.getRadarTurnMade();
  }

  private processTurn(): void {
    if (this.bot.isDisabled()) {
      this.clearRemaining();
    } else {
      this.countTurn();
      this.applyOrders();
    }
  }

  /** Counts what the server made in the turn that has ended. It made the orders in the last intent it got. */
  private countTurn(): void {
    const bodyTurn = this.bot.calcDeltaAngle(this.bot.getDirection(), this.previousDirection);
    const gunTurn = this.bot.calcDeltaAngle(this.bot.getGunDirection(), this.previousGunDirection);
    const radarTurn = this.bot.calcDeltaAngle(this.bot.getRadarDirection(), this.previousRadarDirection);
    this.previousDirection = this.bot.getDirection();
    this.previousGunDirection = this.bot.getGunDirection();
    this.previousRadarDirection = this.bot.getRadarDirection();

    // What the body and gun carry the parts above them is not a part of the turn that the bot has asked for
    const requestedGunTurn = this.base.getRequestedGunTurn(bodyTurn, gunTurn, this.previousGunTurnMade);
    const requestedRadarTurn =
      this.base.getRequestedRadarTurn(bodyTurn, gunTurn, radarTurn, this.previousRadarTurnMade);
    this.previousGunTurnMade = this.base.getGunTurnMade();
    this.previousRadarTurnMade = this.base.getRadarTurnMade();

    const made = this.takeSentOrders();
    made.turn.countTurn(bodyTurn);
    made.gunTurn.countTurn(requestedGunTurn);
    made.radarTurn.countTurn(requestedRadarTurn);
    this.countMove(made.move);
  }

  /** Returns the orders that the server made the turn with, and forgets the orders that were sent before them. */
  private takeSentOrders(): Orders {
    const sentIntentId = this.base.getSentIntentId();
    for (const intentId of this.sentOrders.keys()) {
      if (intentId < sentIntentId) this.sentOrders.delete(intentId);
    }
    return this.sentOrders.get(sentIntentId) ?? new Orders();
  }

  /** Sets what the next intent asks for from what is left of the orders. */
  private applyOrders(): void {
    const { move, turn, gunTurn, radarTurn } = this.orders;
    this.base.setTurnRate(turn.rate);
    this.base.setGunTurnRate(gunTurn.rate);
    this.base.setRadarTurnRate(radarTurn.rate);
    this.applyMove(move);
  }

  private applyMove(move: Order): void {
    if (move.isContinuous) {
      this.base.setTargetSpeed(move.rate);
    } else if (!isFinite(move.remaining)) {
      this.base.setTargetSpeed(move.remaining > 0 ? MAX_SPEED : -MAX_SPEED);
    } else {
      this.setNewTargetSpeed(move.remaining);
    }
  }

  /** A bot that is late may already have a new order. The collision did not come from that one, so it goes on. */
  private endMove(): void {
    this.takeSentOrders().move.remaining = 0;
  }

  private countMove(move: Order): void {
    if (move.isContinuous || !isFinite(move.remaining)) return;

    let distance = move.remaining;
    const speed = this.bot.getSpeed();

    // This is Nat Pavasant's method described here:
    // https://robowiki.net/wiki/User:Positive/Optimal_Velocity#Nat.27s_updateMovement

    // If we are over-driving our distance, and we are now at speed=0, then we stopped
    if (isNearZero(speed) && move.isOverDriving) {
      distance = 0;
      move.isOverDriving = false;
    }

    // the overdrive flag
    if (Math.sign(distance * speed) !== -1) {
      move.isOverDriving = this.base.getDistanceTraveledUntilStop(speed) > Math.abs(distance);
    }

    move.remaining = distance - speed;
  }

  private setNewTargetSpeed(distance: number): void {
    this.base.setTargetSpeed(this.base.getNewTargetSpeed(this.bot.getSpeed(), distance));
  }

  get distanceRemaining(): number { return this.orders.move.remaining; }
  get turnRemaining(): number { return this.orders.turn.remaining; }
  get gunTurnRemaining(): number { return this.orders.gunTurn.remaining; }
  get radarTurnRemaining(): number { return this.orders.radarTurn.remaining; }

  // ---------------------------------------------------------------------------
  // Setters called by Bot (override the BaseBotInternals simple setters)
  // ---------------------------------------------------------------------------

  setTurnRate(turnRate: number): void {
    this.orders.turn = Order.continuous(turnRate);
    this.base.setTurnRate(turnRate);
  }

  setGunTurnRate(gunTurnRate: number): void {
    this.orders.gunTurn = Order.continuous(gunTurnRate);
    this.base.setGunTurnRate(gunTurnRate);
  }

  setRadarTurnRate(radarTurnRate: number): void {
    this.orders.radarTurn = Order.continuous(radarTurnRate);
    this.base.setRadarTurnRate(radarTurnRate);
  }

  setTargetSpeed(targetSpeed: number): void {
    this.orders.move = Order.continuous(targetSpeed);
    this.base.setTargetSpeed(targetSpeed);
  }

  setForward(distance: number): void {
    if (isNaN(distance)) throw new Error("'distance' cannot be NaN");
    this.setNewTargetSpeed(distance);
    this.orders.move = Order.of(distance);
  }

  setTurnLeft(degrees: number): void {
    this.orders.turn = Order.of(degrees);
    this.base.setTurnRate(degrees);
  }

  setTurnGunLeft(degrees: number): void {
    this.orders.gunTurn = Order.of(degrees);
    this.base.setGunTurnRate(degrees);
  }

  setTurnRadarLeft(degrees: number): void {
    this.orders.radarTurn = Order.of(degrees);
    this.base.setRadarTurnRate(degrees);
  }

  // ---------------------------------------------------------------------------
  // IStopResumeListener
  // ---------------------------------------------------------------------------

  onStop(): void {
    this.savedOrders = this.orders;
    this.orders = new Orders();
  }

  onResume(): void {
    this.orders = this.savedOrders;
    this.applyOrders();
  }

  /** The speed for a move over a distance depends on the maximum speed. */
  onMaxSpeedChanged(): void {
    this.applyMove(this.orders.move);
  }

  // ---------------------------------------------------------------------------
  // Blocking movement helpers (called by Bot) — all synchronous via Atomics.wait()
  // ---------------------------------------------------------------------------

  forward(distance: number): void {
    if (this.bot.isStopped()) {
      this.bot.go();
    } else {
      this.setForward(distance);
      this.waitFor(() => this.distanceRemaining === 0 && this.bot.getSpeed() === 0);
    }
  }

  turnLeft(degrees: number): void {
    if (this.bot.isStopped()) {
      this.bot.go();
    } else {
      this.setTurnLeft(degrees);
      this.waitFor(() => this.turnRemaining === 0);
    }
  }

  turnGunLeft(degrees: number): void {
    if (this.bot.isStopped()) {
      this.bot.go();
    } else {
      this.setTurnGunLeft(degrees);
      this.waitFor(() => this.gunTurnRemaining === 0);
    }
  }

  turnRadarLeft(degrees: number): void {
    if (this.bot.isStopped()) {
      this.bot.go();
    } else {
      this.setTurnRadarLeft(degrees);
      this.waitFor(() => this.radarTurnRemaining === 0);
    }
  }

  fire(firepower: number): void {
    this.bot.setFire(firepower);
    this.bot.go();
  }

  rescan(): void {
    this.base.setRescan();
    this.base.runInterruptibleBy("ScannedBotEvent", () => this.bot.go());
  }

  stop(overwrite?: boolean): void {
    this.base.setStop(overwrite);
    this.bot.go();
  }

  resume(): void {
    this.base.setResume();
    this.bot.go();
  }

  waitFor(condition: () => boolean): void {
    do {
      this.bot.go();
    } while (this.base.isRunning() && this.hasTurn() && !condition());
  }

  // Before a round's first turn, only a handler outside the queue can wait. That handler holds back
  // the turn it would wait for, so it must not.
  private hasTurn(): boolean {
    return this.base.getCurrentTickOrNull() != null;
  }
}
/** A move or turn that the bot has asked for, either until an amount is made or at a rate until it asks for another. */
class Order {
  isOverDriving = false; // only used for a move

  private constructor(private readonly continuousRate: number | null, public remaining: number) {}

  static of(amount: number): Order {
    return new Order(null, amount);
  }

  static continuous(rate: number): Order {
    return new Order(rate, rate > 0 ? Infinity : rate < 0 ? -Infinity : 0);
  }

  get isContinuous(): boolean {
    return this.continuousRate !== null;
  }

  /** The rate to ask for. The base internals limit it. */
  get rate(): number {
    return this.continuousRate ?? this.remaining;
  }

  countTurn(made: number): void {
    if (Math.abs(this.remaining) <= Math.abs(made)) {
      this.remaining = 0;
    } else {
      this.remaining -= made;
      if (isNearZero(this.remaining)) this.remaining = 0;
    }
  }
}

/** What the bot has asked its body, gun and radar to do. It stands still until it asks for something. */
class Orders {
  move = Order.continuous(0);
  turn = Order.of(0);
  gunTurn = Order.of(0);
  radarTurn = Order.of(0);

  /** Holds the same orders, so what is counted in the copy is counted here as well. */
  copy(): Orders {
    return Object.assign(new Orders(), this);
  }
}

function isNearZero(value: number): boolean {
  return Math.abs(value) < 0.00001;
}
