import { BotException } from "../BotException.js";
import { BotInfo } from "../BotInfo.js";
import { BulletState } from "../BulletState.js";
import { Color } from "../graphics/Color.js";
import { IGraphics } from "../graphics/IGraphics.js";
import { SvgGraphics } from "../graphics/SvgGraphics.js";
import { BotEvent } from "../events/BotEvent.js";
import { Condition } from "../events/Condition.js";
import { EventHandler } from "../events/EventHandler.js";
import { EventQueue } from "../events/EventQueue.js";
import { EventPriorities } from "../events/EventPriorities.js";
import { EventInterruption } from "../events/EventInterruption.js";
import { BotEventHandlers } from "../events/BotEventHandlers.js";
import { TickEvent } from "../events/TickEvent.js";
import { RoundStartedEvent as RoundStartedEventClass } from "../events/RoundStartedEvent.js";
import { BulletFiredEvent } from "../events/BulletFiredEvent.js";
import { SkippedTurnEvent } from "../events/SkippedTurnEvent.js";
import { ConnectedEvent } from "../events/ConnectedEvent.js";
import { DisconnectedEvent } from "../events/DisconnectedEvent.js";
import { ConnectionErrorEvent } from "../events/ConnectionErrorEvent.js";
import { GameStartedEvent } from "../events/GameStartedEvent.js";
import { GameEndedEvent } from "../events/GameEndedEvent.js";
import { RoundEndedEvent } from "../events/RoundEndedEvent.js";
import { ResultsMapper } from "../mapper/ResultsMapper.js";
import { InternalEventHandlers } from "./InternalEventHandlers.js";
import { BotStoppedException } from "./BotStoppedException.js";
import { ConsoleCapture } from "./ConsoleCapture.js";
import { SAB_SLOT_STOP, SAB_SLOT_TURN, SAB_LENGTH } from "./SharedBufferLayout.js";
import { WebSocketHandler } from "../WebSocketHandler.js";
import { EnvVars } from "../EnvVars.js";
import { ColorUtil } from "../util/ColorUtil.js";
import { MathUtil } from "../util/MathUtil.js";
import { detectRuntime } from "../runtime/index.js";
import { initNodeRuntime } from "../runtime/NodeRuntimeAdapter.js";
import { GameSetup } from "../GameSetup.js";
import { GameSetupMapper } from "../mapper/GameSetupMapper.js";
import { InitialPosition } from "../InitialPosition.js";
import { EventMapper } from "../mapper/EventMapper.js";
import { toJson } from "../json/JsonUtil.js";
import { IntentValidator } from "./intentValidator.js";
import { TeamMessageBatch } from "../TeamMessageBatch.js";
import { Constants } from "../Constants.js";
import type { BotIntent as SchemaBotIntent } from "../protocol/schema.js";
import { MessageType } from "../protocol/MessageType.js";
import { HitBotEvent } from "../events/HitBotEvent.js";
import { HitWallEvent } from "../events/HitWallEvent.js";
import type { IBaseBot } from "../IBaseBot.js";
import type { IBot } from "../IBot.js";

/** Gives the reason of a connection error as text. */
function describeConnectionError(error: unknown): string {
  // Node.js gives one error for each address it tried, and no message for all of them together.
  const errors = (error as { errors?: unknown } | null)?.errors;
  if (Array.isArray(errors) && errors.length > 0) return errors.map(describeConnectionError).join(", ");
  if (error instanceof Error) return error.message || error.name;
  // A web browser gives an event without the reason.
  if (typeof Event !== "undefined" && error instanceof Event) return "The connection failed. A web browser does not tell why";
  return String(error);
}

/** Callback interface for stop/resume lifecycle events */
export interface IStopResumeListener {
  onStop(): void;
  onResume(): void;
  onMaxSpeedChanged(): void;
}

/** What the bot has asked for before its maximums limit it. A null means that it has not asked for anything. */
class Rates {
  constructor(
    public targetSpeed: number | null = null,
    public turnRate: number | null = null,
    public gunTurnRate: number | null = null,
    public radarTurnRate: number | null = null,
  ) {}
}

const DEFAULT_SERVER_URL = "ws://localhost:7654";

const GAME_NOT_RUNNING_MSG = "Game is not running. Make sure onGameStarted() event handler has been called first";
const TICK_NOT_AVAILABLE_MSG = "Game is not running or tick has not occurred yet. Make sure onTick() event handler has been called first";
const NOT_CONNECTED_TO_SERVER_MSG = "Not connected to a game server. Make sure onConnected() event handler has been called first";

type SentAdjustments = Pick<SchemaBotIntent, "adjustGunForBodyTurn" | "adjustRadarForBodyTurn" | "adjustRadarForGunTurn">;
type SentSettings = { gunForBody: boolean; radarForBody: boolean; radarForGun: boolean; intentId: number };

/**
 * Full internal implementation for BaseBot.
 * Manages WebSocket connection, event dispatching, bot intent, and worker thread synchronization.
 *
 * Architecture (ADR-028):
 * - Main thread: WebSocket only. Forwards all server messages to Worker via postMessage/Atomics.notify.
 * - Worker thread: Runs bot.run() synchronously. Uses Atomics.wait() in go() to block between turns.
 */
export class BaseBotInternals {
  private botInfo: BotInfo | (() => BotInfo);
  readonly serverUrl: string;
  readonly serverSecret: string | undefined;
  readonly eventQueue: EventQueue;
  readonly botEventHandlers: BotEventHandlers;
  readonly eventPriorities: EventPriorities;
  readonly eventInterruption: EventInterruption;
  readonly internalEventHandlers: InternalEventHandlers;

  private readonly baseBot: IBaseBot;
  private readonly envVars: EnvVars;
  private wsHandler: WebSocketHandler | null = null;

  // Game state
  private myId = 0;
  private variant = "";
  private version = "";
  private gameSetup: GameSetup | null = null;
  private initialPosition: InitialPosition | null = null;
  private tickEvent: TickEvent | null = null;
  private tickStartTime = 0;
  private teammateIds: Set<number> = new Set();
  private botNames: Map<number, string> | null = null;

  // Bot intent (mutable, sent each turn)
  private intent: SchemaBotIntent = { type: MessageType.BotIntent };

  // Rate/speed limits
  private maxSpeed: number = Constants.MAX_SPEED;
  private maxTurnRate: number = Constants.MAX_TURN_RATE;
  private maxGunTurnRate: number = Constants.MAX_GUN_TURN_RATE;
  private maxRadarTurnRate: number = Constants.MAX_RADAR_TURN_RATE;

  // Stop/resume saved state
  private isStopped = false;
  private stopResumeListener: IStopResumeListener | null = null;
  private requested = new Rates();
  private saved = new Rates();

  // The settings in the last intent sent before the tick arrived, which the turn in that tick was made with. The main
  // thread keeps them and passes them on with each tick, because the worker can send an intent before it takes a tick.
  private sentSettings: SentSettings = { gunForBody: false, radarForBody: false, radarForGun: false, intentId: 0 };

  // Each intent has its own ID, which tells what else was sent with it
  private lastIntentId = 0;
  private sendIntentHandler: (intentId: number) => void = () => {};

  // How much of the turns asked of the gun and radar the server tells was made, in all turns so far. A server up to 1.7.0
  // does not tell.
  private isTurnMadeTold = false;
  private gunTurnMade = 0;
  private radarTurnMade = 0;

  // Thread/worker state
  private running = false;
  private dispatchingFinalTurnEvents = false;
  // TypeScript has no bot thread, so round ownership is modelled with generation tokens that
  // mirror the `thread` field the Java/.NET/Python APIs use:
  //   runGeneration       - monotonic counter; each round's bot loop is issued the next value.
  //   ownerGeneration     - the token that currently owns the round, or 0 for none
  //                         (equivalent to thread == null).
  //   activeRunGeneration - the token of the bot loop frame executing right now
  //                         (equivalent to Thread.currentThread()).
  // Bot loops nest: a round-N loop parked in waitForNextTurnWorker() drains worker messages, and
  // a roundStarted message starts the round-N+1 loop on top of it. activeRunGeneration is saved
  // and restored around each frame so a resumed round-N frame is still recognised as stale.
  private runGeneration = 0;
  private ownerGeneration = 0;
  private rejectStaleDispatch = false;
  private activeRunGeneration = 0;
  private eventHandlingDisabledTurn = 0;
  private lastExecuteTurnNumber = -1;
  private movementResetPending = true; // until the first intent of a round is sent

  // Worker architecture fields
  private workerMode = false;          // true when running inside the Worker thread
  private roundStarter: () => void = () => {}; // starts the bot's run in a new round
  private handlingOutsideTurn = false; // Worker: a handler runs that has no turn to wait for
  private isDisconnected = false;
  private keepRunningGame = true;      // Worker bootstrap loop exit flag
  private sharedBuffer: SharedArrayBuffer | null = null;
  private sharedView: Int32Array | null = null;

  // Main thread side: port to talk to Worker
  private mainPort: any | null = null;

  // Worker thread side: port to talk to main thread
  private workerPort: any | null = null;
  private workerParentPort: { postMessage(msg: any): void } | null = null;
  private workerReceiveMessageOnPort: ((port: any) => { message: any } | undefined) | null = null;

  // Graphics
  private svgGraphics: SvgGraphics | null = null;

  // Console output capture (IDR-005) — installed only in the context that runs bot.run()
  private readonly consoleCapture = new ConsoleCapture();

  constructor(baseBot: IBaseBot, botInfo: BotInfo | (() => BotInfo), serverUrl: string | null, serverSecret: string | undefined) {
    this.baseBot = baseBot;
    this.botInfo = botInfo;
    this.envVars = new EnvVars(detectRuntime());
    this.serverUrl = serverUrl ?? this.envVars.getServerUrl() ?? DEFAULT_SERVER_URL;
    this.serverSecret = serverSecret ?? this.envVars.getServerSecret();
    this.eventPriorities = new EventPriorities();
    this.eventInterruption = new EventInterruption();
    this.eventQueue = new EventQueue(this.eventPriorities, this.eventInterruption);
    this.botEventHandlers = new BotEventHandlers();
    this.internalEventHandlers = new InternalEventHandlers();
    this.subscribeToEvents();
  }

  private subscribeToEvents(): void {
    // Internal lifecycle subscriptions
    this.internalEventHandlers.onRoundStarted.subscribe((e) => this.onRoundStarted(e), 100);
    this.internalEventHandlers.onNextTurn.subscribe((e) => this.onNextTurn(e.tickEvent), 100);
    this.internalEventHandlers.onBulletFired.subscribe(() => {
      this.intent.firepower = 0; // stop firing continuously
    }, 100);

    // Wire botEventHandlers to baseBot user-overridable methods.
    // Internal handlers (distanceRemaining reset, stopThread) fire at priority 90 (before user code).
    const beh = this.botEventHandlers;
    const ih = this.internalEventHandlers;
    const bot = this.baseBot;

    beh.onConnected.subscribe((e) => bot.onConnected?.(e));
    beh.onDisconnected.subscribe((e) => bot.onDisconnected?.(e));
    beh.onConnectionError.subscribe((e) => bot.onConnectionError?.(e));
    beh.onGameStarted.subscribe((e) => bot.onGameStarted?.(e));
    beh.onGameEnded.subscribe((e) => bot.onGameEnded?.(e));
    beh.onRoundStarted.subscribe((e) => bot.onRoundStarted?.(e));
    beh.onRoundEnded.subscribe((e) => bot.onRoundEnded?.(e));
    beh.onTick.subscribe((e) => bot.onTick?.(e));
    beh.onBotDeath.subscribe((e) => bot.onBotDeath?.(e));
    beh.onSkippedTurn.subscribe((e) => bot.onSkippedTurn?.(e));
    beh.onWonRound.subscribe((e) => bot.onWonRound?.(e));
    beh.onCustomEvent.subscribe((e) => bot.onCustomEvent?.(e));
    beh.onTeamMessage.subscribe((e) => bot.onTeamMessage?.(e));
    beh.onHitByBullet.subscribe((e) => bot.onHitByBullet?.(e));
    beh.onBulletHitBot.subscribe((e) => bot.onBulletHitBot?.(e));
    beh.onBulletHitBullet.subscribe((e) => bot.onBulletHitBullet?.(e));
    beh.onBulletHitWall.subscribe((e) => bot.onBulletHitWall?.(e));
    beh.onScannedBot.subscribe((e) => bot.onScannedBot?.(e));

    // Events that also fire internal handlers (internal at priority 90, user at default 0)
    beh.onDeath.subscribe((e) => ih.onDeath.publish(e), 90);
    beh.onDeath.subscribe((e) => bot.onDeath?.(e));

    beh.onHitWall.subscribe((e) => bot.onHitWall?.(e));

    beh.onHitBot.subscribe((e) => bot.onHitBot?.(e));

    beh.onBulletFired.subscribe((e) => ih.onBulletFired.publish(e), 90);
    beh.onBulletFired.subscribe((e) => bot.onBulletFired?.(e));
  }

  private onRoundStarted(_e: InstanceType<typeof RoundStartedEventClass>): void {
    this.tickEvent = null;
    this.eventQueue.clear();
    this.isStopped = false;
    this.dropFormerOrders();
    this.eventHandlingDisabledTurn = 0;
    this.lastExecuteTurnNumber = -1;
  }

  /** Drops what the bot asked for in the round before, but not what it asked for since then, before its first turn. */
  private dropFormerOrders(): void {
    if (this.movementResetPending) return;
    this.requested = new Rates();
    this.resetMovement();
    this.movementResetPending = true;
  }

  private onNextTurn(_e: TickEvent): void {
    // In worker mode: main thread already called Atomics.notify via forwardToWorker.
    // In main thread (no Worker, legacy path): notify the shared view if present.
    if (!this.workerMode && this.sharedView != null) {
      Atomics.add(this.sharedView, SAB_SLOT_TURN, 1);
      Atomics.notify(this.sharedView, SAB_SLOT_TURN);
    }
  }

  // ---------------------------------------------------------------------------
  // start() — detects main vs worker mode and dispatches
  // ---------------------------------------------------------------------------

  start(): void {
    this._startAsync().catch((err) => {
      console.error("[BOT-API] Failed to start bot:", err);
      detectRuntime().setExitCode?.(1);
    });
  }

  private async _startAsync(): Promise<void> {
    const wt = await this._importWorkerThreads();
    if (wt != null && wt.workerData?.isWorker === true) {
      // We are inside the spawned Worker
      this.startAsWorker(wt);
    } else {
      // Both before the Worker is started, which would wait forever if one of them fails
      await initNodeRuntime();
      this.readBotInfo();
      // We are on the main thread — spawn a Worker
      this.startAsMain(wt);
    }
  }

  /** Gives the details of the bot, which are only read the first time. */
  private readBotInfo(): BotInfo {
    if (typeof this.botInfo === "function") this.botInfo = this.botInfo();
    return this.botInfo;
  }

  private startAsMain(wt: any | null): void {
    if (wt == null) {
      // No worker_threads available (browser or very old Node) — fall back to legacy connect.
      // bot.run() executes on this same thread, so this is the only place capture installs here.
      this.consoleCapture.install();
      this.connect();
      return;
    }

    // Create shared buffer for synchronization
    this.sharedBuffer = new SharedArrayBuffer(SAB_LENGTH * 4);
    this.sharedView = new Int32Array(this.sharedBuffer);

    // Create a MessageChannel — port1 stays on main, port2 goes to Worker
    const { port1, port2 } = new wt.MessageChannel();
    this.mainPort = port1;

    // Listen on port1 for intent messages from Worker
    port1.on("message", (msg: any) => this.handleWorkerMessage(msg));

    // Spawn the Worker (re-running the same script with workerData.isWorker=true)
    const worker = new wt.Worker(process.argv[1], {
      workerData: {
        isWorker: true,
        sharedBuffer: this.sharedBuffer,
        port: port2,
      },
      transferList: [port2],
    });

    worker.on("error", (err: Error) => {
      console.error("[BOT-API] Worker error:", err);
    });

    // Connect WebSocket on main thread
    this.connect();
  }

  private handleWorkerMessage(msg: any): void {
    if (msg.type === "intent" && this.wsHandler != null) {
      this.rememberSentSettings(msg.intent, msg.intentId);
      this.wsHandler.sendBotIntent(msg.intent);
    }
  }

  private startAsWorker(wt: any): void {
    this.workerMode = true;
    this.sharedBuffer = wt.workerData.sharedBuffer;
    this.sharedView = new Int32Array(this.sharedBuffer!);
    this.workerPort = wt.workerData.port;
    this.workerParentPort = wt.workerData.port;
    this.workerReceiveMessageOnPort = wt.receiveMessageOnPort;

    // bot.run() executes inside this Worker, so capture installs here (never on main).
    this.consoleCapture.install();

    // The Worker doesn't run WebSocket — it receives forwarded messages from main.
    // Bootstrap loop: wait for game messages and process them.
    this.bootstrapWorker();
    if (!this.isDisconnected) this.awaitDisconnection();
  }

  /**
   * After its game a bot takes no more part, but is still told how its connection ends. The Worker is not blocked while it
   * waits for that, so what the bot has written gets out.
   */
  private awaitDisconnection(): void {
    this.workerPort.on("message", (msg: any) => {
      if (msg.type !== "disconnected" && msg.type !== "connectionError") return;
      this.processWorkerMessage(msg);
      if (this.isDisconnected) this.workerPort.close(); // nothing else keeps the Worker, and with it the process, alive
    });
  }

  // ---------------------------------------------------------------------------
  // connect() — sets up WebSocket (main thread only)
  // ---------------------------------------------------------------------------

  private connect(): void {
    const adapter = detectRuntime();
    this.wsHandler = new WebSocketHandler(
      adapter,
      this.serverUrl,
      this.serverSecret,
      this.readBotInfo(),
      this.envVars,
      {
        onConnected: () => this.handleConnected(),
        onDisconnected: (remote, code, reason) => this.handleDisconnected(remote, code, reason),
        onConnectionError: (err) => this.handleConnectionError(err),
        onServerHandshake: () => { /* handshake reply handled inside WebSocketHandler */ },
        onGameStarted: (msg) => this.handleGameStarted(msg),
        onGameEnded: (msg) => this.handleGameEnded(msg),
        onGameAborted: () => this.handleGameAborted(),
        onRoundStarted: (msg) => this.handleRoundStarted(msg),
        onRoundEnded: (msg) => this.handleRoundEnded(msg),
        onTick: (msg) => this.handleTick(msg),
        onSkippedTurn: (turnNumber) => this.handleSkippedTurn(turnNumber),
      },
      // An interface leaves nothing behind when the bot runs, so a droid says it with a property.
      (this.baseBot as { isDroid?: unknown }).isDroid === true,
    );
    try {
      this.wsHandler.connect();
    } catch (err) {
      this.handleConnectionError(err);
      this.handleDisconnected(false);
    }
  }

  // ---------------------------------------------------------------------------
  // Main thread message forwarding to Worker
  // ---------------------------------------------------------------------------

  private forwardToWorker(type: string, data?: any): void {
    if (this.mainPort != null) {
      this.mainPort.postMessage({ type, data });
    }
    // Increment turn counter and notify Worker. Post first, then increment: waitForWorkerMessages()
    // relies on this order so that a message it misses while taking messages still wakes it.
    if (this.sharedView != null) {
      Atomics.add(this.sharedView, SAB_SLOT_TURN, 1);
      Atomics.notify(this.sharedView, SAB_SLOT_TURN);
    }
  }

  // ---------------------------------------------------------------------------
  // WebSocket event handlers
  // ---------------------------------------------------------------------------

  private handleConnected(): void {
    if (this.workerMode) {
      // Worker mode: process directly (shouldn't happen — connected fires on main)
      const e = new ConnectedEvent(this.serverUrl);
      this.publishOutsideTurn(this.botEventHandlers.onConnected, e);
    } else if (this.mainPort != null) {
      // Forward to Worker
      this.forwardToWorker("connected", { serverUrl: this.serverUrl });
    } else {
      // No Worker, handle directly
      const e = new ConnectedEvent(this.serverUrl);
      this.publishOutsideTurn(this.botEventHandlers.onConnected, e);
    }
  }

  private handleDisconnected(remote: boolean, code?: number, reason?: string): void {
    if (!this.wsHandler?.isHandshakeSent()) detectRuntime().setExitCode?.(1); // the bot never got as far as joining
    if (this.mainPort != null) {
      this.forwardToWorker("disconnected", { serverUrl: this.serverUrl, remote, code, reason });
    } else {
      const e = new DisconnectedEvent(this.serverUrl, remote, code, reason);
      this.publishOutsideTurn(this.botEventHandlers.onDisconnected, e);
      this.internalEventHandlers.onDisconnected.publish(e); // triggers stopThread()
      this.stopThread();
      // The bot loop no longer owns the round, so drain its final-tick events here.
      this.flushFinalTurnEvents();
      this.consoleCapture.restore();
      return;
    }
    this.stopThread();
  }

  private handleConnectionError(err: unknown): void {
    const message = describeConnectionError(err);
    if (this.mainPort != null) {
      this.forwardToWorker("connectionError", { serverUrl: this.serverUrl, message });
    } else {
      const error = err instanceof Error && err.message === message ? err : new Error(message);
      const e = new ConnectionErrorEvent(this.serverUrl, error);
      this.publishOutsideTurn(this.botEventHandlers.onConnectionError, e);
    }
  }

  private handleGameStarted(msg: import("../protocol/schema.js").GameStartedEventForBot): void {
    if (this.mainPort != null) {
      this.forwardToWorker("gameStarted", msg);
    } else {
      this.processGameStarted(msg);
    }
  }

  private handleGameEnded(msg: import("../protocol/schema.js").GameEndedEventForBot): void {
    this.stopThread();
    if (this.mainPort != null) {
      this.forwardToWorker("gameEnded", msg);
    } else {
      this.processGameEnded(msg);
    }
  }

  private handleGameAborted(): void {
    this.stopThread();
    if (this.mainPort != null) {
      this.forwardToWorker("gameAborted");
    } else {
      this.internalEventHandlers.fireGameAborted();
      this.flushFinalTurnEvents();
      this.consoleCapture.restore();
    }
  }

  private handleRoundStarted(msg: import("../protocol/schema.js").RoundStartedEvent): void {
    if (this.mainPort != null) {
      this.forwardToWorker("roundStarted", msg);
    } else {
      this.processRoundStarted(msg);
    }
  }

  private handleRoundEnded(msg: import("../protocol/schema.js").RoundEndedEventForBot): void {
    this.stopThread();
    if (this.mainPort != null) {
      this.forwardToWorker("roundEnded", msg);
    } else {
      this.processRoundEnded(msg);
    }
  }

  private handleTick(msg: import("../protocol/schema.js").TickEventForBot): void {
    if (this.mainPort != null) {
      this.forwardToWorker("tick", { tick: msg, sentSettings: this.sentSettings });
    } else {
      this.processTick(msg);
    }
  }

  private handleSkippedTurn(turnNumber: number): void {
    if (this.mainPort != null) {
      this.forwardToWorker("skippedTurn", { turnNumber });
    } else {
      const e = new SkippedTurnEvent(turnNumber);
      this.addEvent(e);
    }
  }

  // ---------------------------------------------------------------------------
  // Worker message processing
  // ---------------------------------------------------------------------------

  /** Processes every queued message, and returns whether there was any. */
  private drainWorkerMessages(): boolean {
    let took = false;
    while (this.takeOneWorkerMessage()) {
      took = true;
    }
    return took;
  }

  /** Processes the next queued message, if any, and returns whether there was one. */
  private takeOneWorkerMessage(): boolean {
    if (this.workerReceiveMessageOnPort == null || this.workerPort == null) return false;
    const msgWrapper = this.workerReceiveMessageOnPort(this.workerPort);
    if (msgWrapper == null) return false;
    this.processWorkerMessage(msgWrapper.message);
    return true;
  }

  /**
   * Blocks the worker until [done] holds, taking the main thread's messages as they arrive.
   *
   * Each pass reads the turn counter, then takes messages, and waits on the value it read only
   * when it took none and is still not done. The main thread posts a message before it increments
   * the counter (forwardToWorker), so a message posted after the take has also changed the counter,
   * and the wait ends at once. Waiting before taking would sleep on a message already queued.
   *
   * @param done          the condition to wait for
   * @param takeMessages  takes queued messages and returns whether it took any
   * @param afterTake     runs after every take, before [done] is checked again
   * @param timeoutMillis the longest single wait
   */
  private waitForWorkerMessages(
    done: () => boolean,
    takeMessages: () => boolean,
    afterTake: () => void,
    timeoutMillis: number,
  ): void {
    while (!done()) {
      if (this.sharedView == null) return;
      const curVal = Atomics.load(this.sharedView, SAB_SLOT_TURN);
      const took = takeMessages();
      afterTake();
      if (took || done()) continue;
      Atomics.wait(this.sharedView, SAB_SLOT_TURN, curVal, timeoutMillis);
    }
  }

  private processWorkerMessage(msg: any): void {
    switch (msg.type) {
      case "connected":
        {
          const e = new ConnectedEvent(msg.data.serverUrl);
          this.publishOutsideTurn(this.botEventHandlers.onConnected, e);
        }
        break;
      case "disconnected":
        this.isDisconnected = true;
        this.keepRunningGame = false;
        {
          const e = new DisconnectedEvent(msg.data.serverUrl, msg.data.remote, msg.data.code, msg.data.reason);
          this.publishOutsideTurn(this.botEventHandlers.onDisconnected, e);
          this.internalEventHandlers.onDisconnected.publish(e); // triggers stopThread()
          this.flushFinalTurnEvents();
          this.consoleCapture.restore();
        }
        break;
      case "connectionError":
        {
          const e = new ConnectionErrorEvent(msg.data.serverUrl, new Error(msg.data.message));
          this.publishOutsideTurn(this.botEventHandlers.onConnectionError, e);
        }
        break;
      case "gameStarted":
        this.processGameStarted(msg.data);
        break;
      case "gameEnded":
        this.keepRunningGame = false;
        this.processGameEnded(msg.data);
        break;
      case "gameAborted":
        this.keepRunningGame = false;
        this.internalEventHandlers.fireGameAborted(); // triggers stopThread()
        this.flushFinalTurnEvents();
        this.consoleCapture.restore();
        break;
      case "roundStarted":
        this.processRoundStarted(msg.data);
        break;
      case "roundEnded":
        this.processRoundEnded(msg.data);
        break;
      case "tick":
        this.sentSettings = msg.data.sentSettings;
        this.processTick(msg.data.tick);
        break;
      case "skippedTurn":
        {
          const e = new SkippedTurnEvent(msg.data.turnNumber);
          this.addEvent(e);
        }
        break;
    }
  }

  // ---------------------------------------------------------------------------
  // Shared processing logic (used by both main and worker paths)
  // ---------------------------------------------------------------------------

  /**
   * Calls the bot's handler for an event that does not belong to a turn. When there is no turn
   * left to wait for, a blocking call ends the handler with an exception. It must not stop the
   * message from being processed, nor reach the loop that takes the messages.
   */
  private publishOutsideTurn<T>(handler: EventHandler<T>, event: T): void {
    this.handlingOutsideTurn = this.workerMode;
    try {
      handler.publish(event);
    } catch (e) {
      if (!(e instanceof BotStoppedException)) throw e;
    } finally {
      this.handlingOutsideTurn = false;
    }
  }

  private processGameStarted(msg: import("../protocol/schema.js").GameStartedEventForBot): void {
    this.dropFormerOrders();
    this.myId = msg.myId;
    this.gameSetup = GameSetupMapper.map(msg.gameSetup);
    this.teammateIds = new Set(msg.teammateIds ?? []);
    this.botNames = new Map((msg.botNames ?? []).map(({ botId, name }) => [botId, name]));
    this.initialPosition = new InitialPosition(msg.startX ?? null, msg.startY ?? null, msg.startDirection ?? null);
    const e = new GameStartedEvent(msg.myId, this.initialPosition, this.gameSetup);
    this.publishOutsideTurn(this.botEventHandlers.onGameStarted, e);
  }

  private processGameEnded(msg: import("../protocol/schema.js").GameEndedEventForBot): void {
    const results = ResultsMapper.map(msg.results);
    const e = new GameEndedEvent(msg.numberOfRounds, results);
    this.publishOutsideTurn(this.botEventHandlers.onGameEnded, e);
    this.internalEventHandlers.onGameEnded.publish(e); // triggers stopThread()

    this.flushFinalTurnEvents();
    this.consoleCapture.restore();
  }

  private processRoundStarted(msg: import("../protocol/schema.js").RoundStartedEvent): void {
    const e = new RoundStartedEventClass(msg.roundNumber);
    this.internalEventHandlers.onRoundStarted.publish(e);
    try {
      this.publishOutsideTurn(this.botEventHandlers.onRoundStarted, e);
    } finally {
      this.roundStarter();
    }
  }

  private processRoundEnded(msg: import("../protocol/schema.js").RoundEndedEventForBot): void {
    const results = ResultsMapper.map(msg.results);
    const e = new RoundEndedEvent(msg.roundNumber, msg.turnNumber, results);

    // Publish onRoundEnded and stop the bot thread first, so dispatchEvents runs uncontested
    this.publishOutsideTurn(this.botEventHandlers.onRoundEnded, e);
    this.internalEventHandlers.onRoundEnded.publish(e); // triggers stopThread()

    // Flush any queued events from the last tick (e.g. WonRoundEvent) before the next
    // RoundStartedEvent clears the event queue.
    this.flushFinalTurnEvents();

    // Output from final-tick handlers (e.g. onWonRound) fires after the round's last intent
    // already went out — merge it now so it rides on the next round's first intent (IDR-005).
    this.mergeConsoleCapture();
  }

  private processTick(msg: import("../protocol/schema.js").TickEventForBot): void {
    this.tickStartTime = Date.now();
    const tick = EventMapper.map(msg, this.myId);
    this.tickEvent = tick;
    this.addTurnMade(msg.gunTurnMade, msg.radarTurnMade);
    this.addEventsFromTick(tick);
    this.enableEventHandling(true);
    // A collision ends the bot's move before the turn is counted, also when the bot handles the event later.
    for (const event of tick.events) {
      if (event instanceof HitWallEvent || event instanceof HitBotEvent) this.internalEventHandlers.fireEvent(event);
    }
    // Internal handlers (processTurn, Atomics.notify) fire synchronously.
    this.internalEventHandlers.fireEvent(tick);
    // In the legacy (browser/no-worker) path the worker loop never runs, so we must dispatch
    // bot events — including onTick — directly from the WebSocket callback.
    if (!this.workerMode) {
      this.dispatchEvents(tick.turnNumber);
    }
  }

  // ---------------------------------------------------------------------------
  // Worker bootstrap loop
  // ---------------------------------------------------------------------------

  private bootstrapWorker(): void {
    // One message at a time, so that nothing after gameEnded or gameAborted is processed.
    this.waitForWorkerMessages(() => !this.keepRunningGame, () => this.takeOneWorkerMessage(), () => {}, 10);
  }

  // ---------------------------------------------------------------------------
  // execute() / sendIntentToMain() / waitForNextTurnWorker()
  // ---------------------------------------------------------------------------

  /**
   * @param capturedTurnNumber the turn number captured by go() at the time events were dispatched,
   *                           or -1 if no tick was available
   */
  execute(capturedTurnNumber: number): void {
    if (!this.workerMode) {
      // Main thread (no Worker, legacy path): send intent directly
      if (capturedTurnNumber < 0) {
        this.sendIntentDirect();
        return;
      }
      if (capturedTurnNumber !== this.lastExecuteTurnNumber) {
        this.lastExecuteTurnNumber = capturedTurnNumber;
        this.sendIntentDirect();
        if (this.movementResetPending) {
          this.resetMovement();
          this.movementResetPending = false;
        }
      }
      return;
    }

    // Worker mode: send intent to main thread, then wait for next turn
    if (capturedTurnNumber < 0) {
      this.sendIntentToMain();
      return;
    }
    if (capturedTurnNumber !== this.lastExecuteTurnNumber) {
      this.lastExecuteTurnNumber = capturedTurnNumber;
      this.sendIntentToMain();
      if (this.movementResetPending) {
        this.resetMovement();
        this.movementResetPending = false;
      }
    }
    // Use the generation of the frame we are actually running in, not the newest one. A stale
    // round's run() that swallowed BotStoppedException and called another blocking method must
    // not be able to re-arm itself against the new round's token and send an intent into it.
    const generation = this.activeRunGeneration !== 0 ? this.activeRunGeneration : this.ownerGeneration;
    if (generation !== this.ownerGeneration) {
      throw new BotStoppedException();
    }
    this.waitForNextTurnWorker(capturedTurnNumber, generation);
    if (generation !== this.ownerGeneration) {
      throw new BotStoppedException();
    }
    // Dispatch events for the new turn *after* waiting, so that run() always reads state
    // that matches the events that just fired — matching Classic Robocode semantics.
    if (this.tickEvent != null) {
      this.dispatchEvents(this.tickEvent.turnNumber);
    }
  }

  private renderGraphicsToIntent(): void {
    if (this.isDebuggingEnabled() && this.svgGraphics != null) {
      this.intent.debugGraphics = this.svgGraphics.toSvg();
    } else {
      this.intent.debugGraphics = null; // clear stale SVG so it is not re-sent when debugging is off
    }
    if (this.svgGraphics != null) {
      this.svgGraphics.clear();
    }
    this.mergeConsoleCapture();
  }

  // Drains ConsoleCapture and merges into the intent rather than overwriting it, since a
  // round-end residual drain (processRoundEnded) may already have set stdOut/stdErr for the
  // next round's first intent before this runs.
  private mergeConsoleCapture(): void {
    const { stdOut, stdErr } = this.consoleCapture.drain();
    if (stdOut != null) {
      this.intent.stdOut = (this.intent.stdOut ?? "") + stdOut;
    }
    if (stdErr != null) {
      this.intent.stdErr = (this.intent.stdErr ?? "") + stdErr;
    }
  }

  private rememberSentSettings(intent: SentAdjustments, intentId: number): void {
    this.sentSettings = {
      gunForBody: intent.adjustGunForBodyTurn === true,
      radarForBody: intent.adjustRadarForBodyTurn === true,
      radarForGun: intent.adjustRadarForGunTurn === true,
      intentId,
    };
  }

  /** Tells which intent the turn in the last tick was made with, or 0 if none was sent before it. */
  getSentIntentId(): number {
    return this.sentSettings.intentId;
  }

  /** Sets what to do each time an intent is about to be sent. */
  setSendIntentHandler(handler: (intentId: number) => void): void {
    this.sendIntentHandler = handler;
  }

  private nextIntentId(): number {
    this.sendIntentHandler(++this.lastIntentId);
    return this.lastIntentId;
  }

  /** Adds what the server tells was made in a turn. Both are missing if it does not tell. */
  private addTurnMade(gunTurnMade?: number | null, radarTurnMade?: number | null): void {
    this.isTurnMadeTold = gunTurnMade != null && radarTurnMade != null;
    this.gunTurnMade += gunTurnMade ?? 0;
    this.radarTurnMade += radarTurnMade ?? 0;
  }

  getGunTurnMade(): number {
    return this.gunTurnMade;
  }

  getRadarTurnMade(): number {
    return this.radarTurnMade;
  }

  /**
   * How much of the turn asked of the gun was made since getGunTurnMade() had the given value. Worked out from how far the
   * parts turned if the server does not tell.
   */
  getRequestedGunTurn(bodyTurn: number, gunTurn: number, previousGunTurnMade: number): number {
    if (this.isTurnMadeTold) return this.gunTurnMade - previousGunTurnMade;
    return IntentValidator.getRequestedGunTurn(bodyTurn, gunTurn, this.sentSettings.gunForBody);
  }

  /**
   * How much of the turn asked of the radar was made since getRadarTurnMade() had the given value. Worked out from how far
   * the parts turned if the server does not tell.
   */
  getRequestedRadarTurn(bodyTurn: number, gunTurn: number, radarTurn: number, previousRadarTurnMade: number): number {
    if (this.isTurnMadeTold) return this.radarTurnMade - previousRadarTurnMade;
    return IntentValidator.getRequestedRadarTurn(
      bodyTurn, gunTurn, radarTurn,
      this.sentSettings.gunForBody, this.sentSettings.radarForBody, this.sentSettings.radarForGun,
    );
  }

  private sendIntentDirect(): void {
    if (this.wsHandler == null) return;
    this.renderGraphicsToIntent();
    this.rememberSentSettings(this.intent, this.nextIntentId());
    const intent: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(this.intent)) {
      if (v != null) intent[k] = v;
    }
    this.wsHandler.sendBotIntent(intent as unknown as import("../protocol/schema.js").BotIntent);
    this.intent.teamMessages = null;
    this.intent.debugGraphics = null;
    this.intent.stdOut = null;
    this.intent.stdErr = null;
  }

  private sendIntentToMain(): void {
    if (this.workerParentPort == null) return;
    this.renderGraphicsToIntent();
    const intent: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(this.intent)) {
      if (v != null) intent[k] = v;
    }
    this.workerParentPort.postMessage({ type: "intent", intent, intentId: this.nextIntentId() });
    this.intent.teamMessages = null;
    this.intent.debugGraphics = null;
    this.intent.stdOut = null;
    this.intent.stdErr = null;
  }

  private waitForNextTurnWorker(currentTurnNumber: number, generation: number): void {
    this.stopRogueThread();
    this.waitForWorkerMessages(
      () => !this.running || generation !== this.ownerGeneration || (this.tickEvent?.turnNumber ?? 0) !== currentTurnNumber,
      () => this.drainWorkerMessages(),
      () => this.stopRogueThread(),
      500,
    );
    this.stopRogueThread();
  }

  private stopRogueThread(): void {
    if (this.sharedView != null && Atomics.load(this.sharedView, SAB_SLOT_STOP) === 1) {
      throw new BotStoppedException();
    }
  }

  private resetMovement(): void {
    // The server goes on with the rates it got, so what the bot asked for is still what a new maximum limits
    this.intent.turnRate = null;
    this.intent.gunTurnRate = null;
    this.intent.radarTurnRate = null;
    this.intent.targetSpeed = null;
    this.intent.firepower = null;
  }

  // ---------------------------------------------------------------------------
  // Worker thread management
  // ---------------------------------------------------------------------------

  startThread(bot: IBot): void {
    this.enableEventHandling(true);
    if (!this.sharedView) {
      this.sharedBuffer = new SharedArrayBuffer(SAB_LENGTH * 4);
      this.sharedView = new Int32Array(this.sharedBuffer);
    }
    const generation = ++this.runGeneration;
    this.ownerGeneration = generation; // publish ownership before the loop starts
    this.rejectStaleDispatch = false;
    Atomics.store(this.sharedView, SAB_SLOT_STOP, 0);
    this.runBotLoop(bot, generation);
  }

  private runBotLoop(bot: IBot, generation: number): void {
    if (generation !== this.ownerGeneration) return;
    const previousActive = this.activeRunGeneration;
    this.activeRunGeneration = generation;
    try {
      this.setRunning(true);
      try {
        this.waitUntilFirstTickArrived(generation);
        if (generation !== this.ownerGeneration) return;
        bot.run();
      } catch (e) {
        // Report unexpected errors from run(), but stay silent once this frame has been
        // superseded - the failure is then just fallout from losing the round.
        if (!(e instanceof BotStoppedException) && generation === this.ownerGeneration) {
          console.error(e);
        }
      }
      if (generation !== this.ownerGeneration) return;
      this.dispatchFinalTurnEvents(generation);
      while (this.running && generation === this.ownerGeneration) {
        try {
          bot.go();
        } catch (e) {
          if (e instanceof BotStoppedException) break;
        }
      }
      if (generation === this.ownerGeneration) {
        this.dispatchFinalTurnEvents(generation);
      }
    } finally {
      this.activeRunGeneration = previousActive;
    }
  }

  isWorkerMode(): boolean { return this.workerMode; }

  // Blocks the pre-warmed bot thread until the first tick of the round arrives.
  // The thread is started at round-started (before any tick), so it must wait here
  // before run() can safely read bot state (radar direction, etc.).
  // Only applicable in worker mode — in legacy (non-worker) mode, returns immediately.
  private waitUntilFirstTickArrived(generation: number): void {
    if (!this.workerMode || this.sharedView == null) return;
    // Tick 1 often arrives while the round-started message is still being handled.
    this.waitForWorkerMessages(
      () => this.tickEvent != null || !this.running || generation !== this.ownerGeneration,
      () => this.drainWorkerMessages(),
      () => this.stopRogueThread(),
      500,
    );
    // NOTE: Do NOT dispatch events here. Events are dispatched in go() → dispatchEvents()
    // which is called from the first blocking bot method (forward, turnLeft, etc.) in run().
    // Pre-dispatching causes event handlers that call go() to send intents before run() has
    // set up state (colors, movement), and corrupts lastExecuteTurnNumber for turn 1.
  }

  stopThread(): void {
    if (!this.running && this.ownerGeneration === 0) return;
    this.ownerGeneration = 0; // invalidate ownership before waking the old loop
    this.setRunning(false);
    this.enableEventHandling(false);
    if (this.sharedView != null) {
      Atomics.store(this.sharedView, SAB_SLOT_STOP, 1);
      Atomics.notify(this.sharedView, SAB_SLOT_TURN);
    }
  }

  invalidateThreadOwnership(): void {
    // Round-start invalidates the old loop before the base handler clears tick state.
    this.rejectStaleDispatch = true;
    this.ownerGeneration = 0;
  }

  enableEventHandling(enable: boolean): void {
    if (enable) {
      this.eventHandlingDisabledTurn = 0;
    } else if (this.tickEvent != null) {
      this.eventHandlingDisabledTurn = this.tickEvent.turnNumber;
    }
  }

  isEventHandlingDisabled(): boolean {
    if (this.eventHandlingDisabledTurn === 0) return false;
    if (this.tickEvent == null) return false;
    return this.eventHandlingDisabledTurn < this.tickEvent.turnNumber - 1;
  }

  setRoundStarter(starter: () => void): void {
    this.roundStarter = starter;
  }

  setStopResumeListener(listener: IStopResumeListener): void {
    this.stopResumeListener = listener;
  }

  // ---------------------------------------------------------------------------
  // Event management
  // ---------------------------------------------------------------------------

  addEventsFromTick(tick: TickEvent): void {
    this.eventQueue.addEventsFromTick(tick);
  }

  addEvent(event: BotEvent): void {
    this.eventQueue.addEvent(event);
  }

  dispatchEvents(turnNumber: number): void {
    // The worker handles messages on the bot's own stack, so ownership does not tell a handler that
    // runs outside a turn from the bot's run. Waiting there would wait for a message that this very
    // handler holds back.
    if (this.handlingOutsideTurn) {
      throw new BotStoppedException();
    }
    // Worker mode is the TypeScript analogue of a dedicated bot thread: only the loop frame that
    // still owns the round may dispatch (mirrors the thread-ownership guard in Java/.NET/Python).
    // Once ownership is released (ownerGeneration === 0) the WebSocket side drains freely, which
    // is what processRoundEnded() and flushFinalTurnEvents() rely on.
    if (
      this.workerMode &&
      this.activeRunGeneration !== 0 &&
      ((this.rejectStaleDispatch && this.ownerGeneration === 0) ||
        (this.running && this.ownerGeneration !== 0 &&
          this.activeRunGeneration !== this.ownerGeneration))
    ) {
      throw new BotStoppedException();
    }
    const evaluateCustomEvents = !this.dispatchingFinalTurnEvents &&
      (this.activeRunGeneration === 0 || this.running);
    this.eventQueue.dispatchEvents(turnNumber, this.botEventHandlers, evaluateCustomEvents);
  }

  private dispatchFinalTurnEvents(generation: number): void {
    if (generation !== this.ownerGeneration) return;
    this.flushFinalTurnEvents();
  }

  /**
   * Drains any events still queued for the current tick. Called after stopThread() has stopped
   * the bot loop, so the WebSocket side can drain events that would otherwise be lost on
   * game-ended, game-aborted and disconnected.
   */
  flushFinalTurnEvents(): void {
    if (this.tickEvent != null) {
      const { turnNumber } = this.tickEvent;
      this.dispatchingFinalTurnEvents = true;
      try {
        this.eventQueue.runOutsideHandler(() => this.dispatchEvents(turnNumber));
      } finally {
        this.dispatchingFinalTurnEvents = false;
      }
    }
  }

  // ---------------------------------------------------------------------------
  // Worker threads helper
  // ---------------------------------------------------------------------------

  private async _importWorkerThreads(): Promise<any | null> {
    try {
      return await import("node:worker_threads");
    } catch {
      return null;
    }
  }

  // ---------------------------------------------------------------------------
  // State accessors
  // ---------------------------------------------------------------------------

  getMyId(): number {
    if (this.myId === 0) {
      throw new BotException(GAME_NOT_RUNNING_MSG);
    }
    return this.myId;
  }

  getVariant(): string {
    const variant = this.wsHandler?.getServerHandshake()?.variant ?? this.variant;
    if (!variant) {
      throw new BotException(NOT_CONNECTED_TO_SERVER_MSG);
    }
    return variant;
  }

  getVersion(): string {
    const version = this.wsHandler?.getServerHandshake()?.version ?? this.version;
    if (!version) {
      throw new BotException(NOT_CONNECTED_TO_SERVER_MSG);
    }
    return version;
  }

  getGameSetup(): GameSetup {
    if (this.gameSetup == null) {
      throw new BotException(GAME_NOT_RUNNING_MSG);
    }
    return this.gameSetup;
  }

  getGameType(): string { return this.getGameSetup().gameType; }
  getArenaWidth(): number { return this.getGameSetup().arenaWidth; }
  getArenaHeight(): number { return this.getGameSetup().arenaHeight; }
  getNumberOfRounds(): number { return this.getGameSetup().numberOfRounds; }
  getGunCoolingRate(): number { return this.getGameSetup().gunCoolingRate; }
  getMaxInactivityTurns(): number { return this.getGameSetup().maxInactivityTurns ?? 0; }
  getTurnTimeout(): number { return this.getGameSetup().turnTimeout; }

  getTimeLeft(): number {
    if (this.tickEvent == null) return this.getTurnTimeout();
    // The tick start time is in milliseconds and the timeouts in microseconds
    const elapsedMicros = (Date.now() - this.tickStartTime) * 1000;
    return timeLeftMicros(this.getGameSetup(), this.tickEvent.turnNumber, elapsedMicros);
  }

  getCurrentTickOrNull(): TickEvent | null { return this.tickEvent; }
  getRoundNumber(): number {
    if (this.tickEvent == null) throw new BotException(TICK_NOT_AVAILABLE_MSG);
    return this.tickEvent.roundNumber;
  }
  getTurnNumber(): number {
    if (this.tickEvent == null) throw new BotException(TICK_NOT_AVAILABLE_MSG);
    return this.tickEvent.turnNumber;
  }
  getEnemyCount(): number {
    if (this.tickEvent == null) throw new BotException(TICK_NOT_AVAILABLE_MSG);
    return this.tickEvent.botState.enemyCount;
  }
  getEnergy(): number {
    if (this.tickEvent == null) throw new BotException(TICK_NOT_AVAILABLE_MSG);
    return this.tickEvent.botState.energy;
  }
  isDisabled(): boolean { return this.tickEvent != null && this.getEnergy() === 0; }
  getX(): number {
    if (this.tickEvent != null) return this.tickEvent.botState.x;
    if (this.initialPosition?.x != null) return this.initialPosition.x;
    throw new BotException(TICK_NOT_AVAILABLE_MSG);
  }
  getY(): number {
    if (this.tickEvent != null) return this.tickEvent.botState.y;
    if (this.initialPosition?.y != null) return this.initialPosition.y;
    throw new BotException(TICK_NOT_AVAILABLE_MSG);
  }
  getDirection(): number {
    if (this.tickEvent != null) return this.tickEvent.botState.direction;
    if (this.initialPosition?.direction != null) return this.initialPosition.direction;
    throw new BotException(TICK_NOT_AVAILABLE_MSG);
  }
  getGunDirection(): number {
    if (this.tickEvent != null) return this.tickEvent.botState.gunDirection;
    if (this.initialPosition?.direction != null) return this.initialPosition.direction;
    throw new BotException(TICK_NOT_AVAILABLE_MSG);
  }
  getRadarDirection(): number {
    if (this.tickEvent != null) return this.tickEvent.botState.radarDirection;
    if (this.initialPosition?.direction != null) return this.initialPosition.direction;
    throw new BotException(TICK_NOT_AVAILABLE_MSG);
  }
  getSpeed(): number {
    return this.tickEvent?.botState.speed ?? 0;
  }
  getGunHeat(): number {
    return this.tickEvent?.botState.gunHeat ?? 0;
  }
  getBulletStates(): ReadonlySet<BulletState> {
    return new Set(this.tickEvent?.bulletStates ?? []);
  }
  getEvents(): readonly BotEvent[] {
    if (this.tickEvent == null) throw new BotException(TICK_NOT_AVAILABLE_MSG);
    return this.eventQueue.getEvents(this.tickEvent.turnNumber);
  }
  clearEvents(): void { this.eventQueue.clearEvents(); }

  // ---------------------------------------------------------------------------
  // Rate / speed management
  // ---------------------------------------------------------------------------

  getTurnRate(): number { return this.intent.turnRate ?? 0; }
  setTurnRate(turnRate: number): void {
    this.intent.turnRate = IntentValidator.validateTurnRate(turnRate, this.maxTurnRate);
    this.requested.turnRate = turnRate;
  }
  getMaxTurnRate(): number { return this.maxTurnRate; }
  setMaxTurnRate(maxTurnRate: number): void {
    this.maxTurnRate = IntentValidator.validateMaxTurnRate(maxTurnRate);
    if (this.requested.turnRate != null) this.setTurnRate(this.requested.turnRate);
  }

  getGunTurnRate(): number {
    return MathUtil.clamp(this.intent.gunTurnRate ?? 0, -Constants.MAX_GUN_TURN_RATE, Constants.MAX_GUN_TURN_RATE);
  }
  setGunTurnRate(gunTurnRate: number): void {
    this.intent.gunTurnRate = IntentValidator.validateGunTurnRate(gunTurnRate, this.maxGunTurnRate);
    this.requested.gunTurnRate = gunTurnRate;
  }
  getMaxGunTurnRate(): number { return this.maxGunTurnRate; }
  setMaxGunTurnRate(maxGunTurnRate: number): void {
    this.maxGunTurnRate = IntentValidator.validateMaxGunTurnRate(maxGunTurnRate);
    if (this.requested.gunTurnRate != null) this.setGunTurnRate(this.requested.gunTurnRate);
  }

  getRadarTurnRate(): number {
    return MathUtil.clamp(this.intent.radarTurnRate ?? 0, -Constants.MAX_RADAR_TURN_RATE, Constants.MAX_RADAR_TURN_RATE);
  }
  setRadarTurnRate(radarTurnRate: number): void {
    this.intent.radarTurnRate = IntentValidator.validateRadarTurnRate(radarTurnRate, this.maxRadarTurnRate);
    this.requested.radarTurnRate = radarTurnRate;
  }
  getMaxRadarTurnRate(): number { return this.maxRadarTurnRate; }
  setMaxRadarTurnRate(maxRadarTurnRate: number): void {
    this.maxRadarTurnRate = IntentValidator.validateMaxRadarTurnRate(maxRadarTurnRate);
    if (this.requested.radarTurnRate != null) this.setRadarTurnRate(this.requested.radarTurnRate);
  }

  getTargetSpeed(): number { return this.intent.targetSpeed ?? 0; }
  setTargetSpeed(targetSpeed: number): void {
    this.intent.targetSpeed = IntentValidator.validateTargetSpeed(targetSpeed, this.maxSpeed);
    this.requested.targetSpeed = targetSpeed;
  }

  /** Sets the intent to what the bot has asked for within the maximums it has now. */
  private applyRequested(): void {
    const { targetSpeed, turnRate, gunTurnRate, radarTurnRate } = this.requested;
    this.intent.targetSpeed =
      targetSpeed == null ? null : IntentValidator.validateTargetSpeed(targetSpeed, this.maxSpeed);
    this.intent.turnRate = turnRate == null ? null : IntentValidator.validateTurnRate(turnRate, this.maxTurnRate);
    this.intent.gunTurnRate =
      gunTurnRate == null ? null : IntentValidator.validateGunTurnRate(gunTurnRate, this.maxGunTurnRate);
    this.intent.radarTurnRate =
      radarTurnRate == null ? null : IntentValidator.validateRadarTurnRate(radarTurnRate, this.maxRadarTurnRate);
  }

  getMaxSpeed(): number { return this.maxSpeed; }
  setMaxSpeed(maxSpeed: number): void {
    this.maxSpeed = IntentValidator.validateMaxSpeed(maxSpeed);
    if (this.requested.targetSpeed != null) this.setTargetSpeed(this.requested.targetSpeed);
    this.stopResumeListener?.onMaxSpeedChanged();
  }

  getNewTargetSpeed(speed: number, distance: number): number {
    return IntentValidator.getNewTargetSpeed(speed, distance, this.maxSpeed);
  }

  getDistanceTraveledUntilStop(speed: number): number {
    return IntentValidator.getDistanceTraveledUntilStop(speed, this.maxSpeed);
  }

  // ---------------------------------------------------------------------------
  // Fire
  // ---------------------------------------------------------------------------

  setFire(firepower: number): boolean {
    firepower = IntentValidator.validateFirepower(firepower);
    if ((this.tickEvent?.botState.energy ?? 0) < firepower ||
        (this.tickEvent?.botState.gunHeat ?? 0) > 0) return false; // cannot fire yet
    this.intent.firepower = firepower;
    return firepower > 0; // 0 replaces an earlier firepower, but asks for no shot
  }
  getFirepower(): number { return this.intent.firepower ?? 0; }

  // ---------------------------------------------------------------------------
  // Adjustment flags
  // ---------------------------------------------------------------------------

  setAdjustGunForBodyTurn(adjust: boolean): void { this.intent.adjustGunForBodyTurn = adjust; }
  isAdjustGunForBodyTurn(): boolean { return this.intent.adjustGunForBodyTurn ?? false; }
  setAdjustRadarForBodyTurn(adjust: boolean): void { this.intent.adjustRadarForBodyTurn = adjust; }
  isAdjustRadarForBodyTurn(): boolean { return this.intent.adjustRadarForBodyTurn ?? false; }
  setAdjustRadarForGunTurn(adjust: boolean): void { this.intent.adjustRadarForGunTurn = adjust; }
  isAdjustRadarForGunTurn(): boolean { return this.intent.adjustRadarForGunTurn ?? false; }

  // ---------------------------------------------------------------------------
  // Stop / resume
  // ---------------------------------------------------------------------------

  setStop(overwrite?: boolean): void {
    if (!this.isStopped || overwrite) {
      this.isStopped = true;
      this.saved = this.requested;
      this.requested = new Rates(0, 0, 0, 0);
      this.applyRequested();
      this.stopResumeListener?.onStop();
    }
  }

  setResume(): void {
    if (this.isStopped) {
      this.isStopped = false;
      this.requested = this.saved;
      this.applyRequested();
      this.stopResumeListener?.onResume();
    }
  }

  isStopped_(): boolean { return this.isStopped; }

  // ---------------------------------------------------------------------------
  // Scan / fire assist / interruptible
  // ---------------------------------------------------------------------------

  setRescan(): void { this.intent.rescan = true; }
  setFireAssist(enable: boolean): void { this.intent.fireAssist = enable; }
  setInterruptible(interruptible: boolean): void {
    this.eventQueue.setCurrentEventInterruptible(interruptible);
  }
  runInterruptibleBy(eventType: string, action: () => void): void {
    this.eventQueue.runInterruptibleBy(eventType, action);
  }

  // ---------------------------------------------------------------------------
  // Custom events
  // ---------------------------------------------------------------------------

  addCustomEvent(condition: Condition): boolean {
    this.eventQueue.addCondition(condition);
    return true;
  }
  removeCustomEvent(condition: Condition): boolean {
    this.eventQueue.removeCondition(condition);
    return true;
  }

  // ---------------------------------------------------------------------------
  // Team
  // ---------------------------------------------------------------------------

  getTeammateIds(): ReadonlySet<number> { return this.teammateIds; }
  getBotName(botId: number): string | null {
    if (this.botNames === null) throw new BotException(GAME_NOT_RUNNING_MSG);
    return this.botNames.get(botId) ?? null;
  }
  isTeammate(botId: number): boolean { return this.teammateIds.has(botId); }

  broadcastTeamMessage(message: unknown): void {
    this.sendTeamMessage(undefined, message);
  }

  sendTeamMessage(teammateId: number | undefined, message: unknown): void {
    IntentValidator.validateTeammateId(teammateId, this.teammateIds);
    const batch = message instanceof TeamMessageBatch;
    const json = batch
      ? toJson({ messages: message.messages.map((value) => ({
        messageType: typeof value === "object" && value !== null ? value.constructor.name : "string",
        message: toJson(value),
      })) })
      : toJson(message);
    IntentValidator.validateTeamMessageSize(json);

    if (!this.intent.teamMessages) this.intent.teamMessages = [];
    IntentValidator.validateTeamMessage(message, this.intent.teamMessages.length);


    const teamMessage = {
      message: json,
      messageType: batch ? "team-message-batch-v1" : (typeof message === "object" && message !== null ? message.constructor.name : "string"),
      receiverId: teammateId ?? null,
    };
    const candidateMessages = [...this.intent.teamMessages, teamMessage];
    const logicalCount = candidateMessages.reduce((count, candidate) => count +
      (candidate.messageType === "team-message-batch-v1" ? (JSON.parse(candidate.message) as { messages: unknown[] }).messages.length : 1), 0);
    IntentValidator.validateLogicalTeamMessageCount(logicalCount);
    IntentValidator.validateTeamMessagesSize(toJson(candidateMessages));
    this.intent.teamMessages.push(teamMessage);
  }

  // ---------------------------------------------------------------------------
  // Colors
  // ---------------------------------------------------------------------------

  getBodyColor(): Color | null { return this.intent.bodyColor ? ColorUtil.fromHexColor(this.intent.bodyColor) : null; }
  setBodyColor(color: Color | null): void { this.intent.bodyColor = IntentValidator.colorToHex(color); }
  getTurretColor(): Color | null { return this.intent.turretColor ? ColorUtil.fromHexColor(this.intent.turretColor) : null; }
  setTurretColor(color: Color | null): void { this.intent.turretColor = IntentValidator.colorToHex(color); }
  getRadarColor(): Color | null { return this.intent.radarColor ? ColorUtil.fromHexColor(this.intent.radarColor) : null; }
  setRadarColor(color: Color | null): void { this.intent.radarColor = IntentValidator.colorToHex(color); }
  getBulletColor(): Color | null { return this.intent.bulletColor ? ColorUtil.fromHexColor(this.intent.bulletColor) : null; }
  setBulletColor(color: Color | null): void { this.intent.bulletColor = IntentValidator.colorToHex(color); }
  getScanColor(): Color | null { return this.intent.scanColor ? ColorUtil.fromHexColor(this.intent.scanColor) : null; }
  setScanColor(color: Color | null): void { this.intent.scanColor = IntentValidator.colorToHex(color); }
  getTracksColor(): Color | null { return this.intent.tracksColor ? ColorUtil.fromHexColor(this.intent.tracksColor) : null; }
  setTracksColor(color: Color | null): void { this.intent.tracksColor = IntentValidator.colorToHex(color); }
  getGunColor(): Color | null { return this.intent.gunColor ? ColorUtil.fromHexColor(this.intent.gunColor) : null; }
  setGunColor(color: Color | null): void { this.intent.gunColor = IntentValidator.colorToHex(color); }

  // ---------------------------------------------------------------------------
  // Running state
  // ---------------------------------------------------------------------------

  isRunning(): boolean { return this.running; }
  setRunning(running: boolean): void { this.running = running; }

  // ---------------------------------------------------------------------------
  // Graphics
  // ---------------------------------------------------------------------------

  isDebuggingEnabled(): boolean { return this.tickEvent?.botState.isDebuggingEnabled ?? false; }

  getGraphics(): IGraphics {
    if (this.svgGraphics == null) {
      this.svgGraphics = new SvgGraphics();
    }
    return this.svgGraphics;
  }

  // ---------------------------------------------------------------------------
  // Event priority
  // ---------------------------------------------------------------------------

  getEventPriority(eventType: string): number {
    return this.eventPriorities.getPriority(eventType);
  }
  setEventPriority(eventType: string, priority: number): void {
    this.eventPriorities.setPriority(eventType, priority);
  }
}

/** The time left of a turn: turn 1 of a round has the first-turn timeout and every later turn the turn timeout. */
export function timeLeftMicros(gameSetup: GameSetup, turnNumber: number, elapsedMicros: number): number {
  const timeout = turnNumber === 1 ? gameSetup.firstTurnTimeout : gameSetup.turnTimeout;
  return Math.max(0, timeout - elapsedMicros);
}
