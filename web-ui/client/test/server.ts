import {once} from 'node:events';
import {createServer, type Server} from 'node:https';
import {type AddressInfo} from 'node:net';
import {type WebSocket as Socket, WebSocketServer} from 'ws';
import type {BattleEvent, BotState, BulletState, GameSetup, TickEvent} from '../src/protocol.js';

export const SETUP: GameSetup = {arenaWidth: 1000, arenaHeight: 800, numberOfRounds: 3};

export const bot = (id: number, more: Partial<BotState> = {}): BotState => ({
  id, name: `Bot ${id}`, version: '1.0', energy: 100, x: 100 * id, y: 200, direction: 0, gunDirection: 0,
  radarDirection: 0, radarSweep: 0, speed: 0, turnRate: 0, ...more,
});

export const bullet = (bulletId: number, more: Partial<BulletState> = {}): BulletState =>
  ({bulletId, ownerId: 1, power: 1, x: 300, y: 300, direction: 0, ...more});

export const tick = (turnNumber: number, more: Partial<TickEvent> = {}): TickEvent => ({
  type: 'TickEventForObserver', roundNumber: 1, turnNumber, botStates: [bot(1), bot(2)], bulletStates: [], events: [], ...more,
});

/** The events of the server also have the turn they happened in. */
const event = (turnNumber: number, content: BattleEvent): BattleEvent => Object.assign(content, {turnNumber});
export const killed = (victimId: number, turn = 0) => event(turn, {type: 'BotDeathEvent', victimId});
export const wall = (turn: number, victimId: number) => event(turn, {type: 'BotHitWallEvent', victimId});
export const scan = (turn: number, scannedByBotId: number, scannedBotId: number) =>
  event(turn, Object.assign({type: 'ScannedBotEvent' as const, scannedByBotId, scannedBotId}, {energy: 87.65, x: 10, y: 20.25, direction: 30, speed: 4}));

export const started = (setup = SETUP) => ({
  type: 'GameStartedEventForObserver', gameSetup: setup,
  participants: [{id: 1, name: 'Corners', version: '1.0'}, {id: 2, name: 'Walls', version: '2.0'}],
});

export const ended = {type: 'GameEndedEventForObserver', numberOfRounds: 1, results: [
  {id: 2, name: 'Walls', version: '2.0', rank: 1, totalScore: 120}, {id: 1, name: 'Corners', version: '1.0', rank: 2, totalScore: 30}]};

/** The content of a recording, with one message on each line as the recorder writes it. */
export const recorded = (...messages: object[]) => Buffer.from(messages.map(message => `${JSON.stringify(message)}\n`).join(''));

/** Greets like the real server, also in the order of the messages. */
export class TestServer {
  handshakes: Record<string, unknown>[] = [];
  private sockets: Socket[] = [];

  /** The paths the clients have asked for. */
  readonly paths: (string | undefined)[] = [];

  private constructor(private readonly server: WebSocketServer, readonly port: number, private readonly https?: Server) {}

  static async start({port = 0, secret, gameSetup, certificate}:
  {port?: number; secret?: string; gameSetup?: GameSetup; certificate?: {pfx: Buffer; passphrase: string}} = {}) {
    const https = certificate && createServer(certificate).listen(port);
    const server = new WebSocketServer(https ? {server: https} : {port});
    await once(server, 'listening');
    const self = new TestServer(server, (server.address() as AddressInfo).port, https);
    server.on('connection', (socket, {url}) => {
      self.sockets.push(socket);
      self.paths.push(url);
      socket.on('message', data => {
        const handshake = JSON.parse(String(data)) as Record<string, unknown>;
        self.handshakes.push(handshake);
        if (secret && handshake.secret !== secret) socket.close(1008, 'Invalid secret');
        else socket.send(JSON.stringify({type: 'BotListUpdate', bots: []}));
      });
      socket.send(JSON.stringify({type: 'ServerHandshake', sessionId: 'session', gameSetup}));
    });
    return self;
  }

  get openConnections() {
    return this.sockets.filter(socket => socket.readyState === socket.OPEN).length;
  }

  get url() {
    return `${this.https ? 'wss' : 'ws'}://localhost:${this.port}`;
  }

  send(...messages: object[]) {
    for (const message of messages) this.sockets.at(-1)!.send(JSON.stringify(message));
  }

  async stop() {
    this.sockets.forEach(socket => socket.terminate());
    this.server.close();
    await once(this.server, 'close');
    if (this.https) await new Promise(resolve => this.https!.close(resolve));
  }
}
