// @vitest-environment jsdom
import {readFileSync} from 'node:fs';
import {afterEach, beforeEach, expect, it, vi} from 'vitest';
import {WebSocket} from 'ws';
import type {Happening} from '../src/battle.js';
import {bot, killed, SETUP, TestServer, tick} from './server.js';

const shown = vi.hoisted(() => ({pictures: 0, positions: [] as number[], heard: [] as string[], silenced: 0, has3d: true}));

// The browser's 3D and sound are not there in a test, so these two only note what they are asked to do.
vi.mock('../src/scene/view.js', () => ({
  View: class {
    constructor() {
      if (!shown.has3d) throw new Error('No WebGL');
    }
    resize() {}
    labels() { return []; }
    hear() { return {pan: 0, volume: 1}; }
    draw(_battle: unknown, position: number) {
      shown.pictures++;
      shown.positions.push(position);
    }
  },
}));
vi.mock('../src/sound.js', () => ({
  Sound: class {
    isReady = true;
    start() {}
    silence() { shown.silenced++; }
    play(happening: Happening) { shown.heard.push(happening.kind); }
  },
}));

const html = readFileSync(`${import.meta.dirname}/../src/index.html`, 'utf8');
const text = (id: string) => document.getElementById(id)!.textContent!;
const isVisible = (id: string) => !document.getElementById(id)!.hidden;
const until = (check: () => void) => vi.waitFor(check, {timeout: 6000, interval: 10});
const pause = (millis: number) => new Promise(resolve => setTimeout(resolve, millis));

/** The simulated page and Node's own WebSocket do not agree on events. Unlike a browser, this one demands an error handler. */
class PageSocket extends WebSocket {
  constructor(url: string) {
    super(url);
    this.on('error', () => {});
  }
}

/** Stands in for the Swing client. */
class TestDesktop {
  readonly shows: string[] = [];
  private pages = 0;
  private stream?: ReadableStreamDefaultController<Uint8Array>;

  constructor(private readonly server: object) {
    vi.stubGlobal('fetch', async (path: string) => {
      if (path === 'session') {
        const body = new ReadableStream<Uint8Array>({start: stream => { this.stream = stream; }});
        this.tell({type: 'hello', page: ++this.pages, server: this.server});
        return {ok: true, body};
      }
      this.shows.push(path);
      return {ok: true};
    });
  }

  tell(message: object) {
    this.stream!.enqueue(new TextEncoder().encode(`${JSON.stringify(message)}\n`));
  }
}

let server: TestServer;
let desktop: TestDesktop;

async function open(address: object = {url: server.url}, search = '') {
  desktop = new TestDesktop(address);
  history.replaceState(null, '', `/${search}#key`);
  document.body.innerHTML = /<body>([\s\S]*)<\/body>/.exec(html)![1]!.replace(/<script.*<\/script>/, '');
  vi.resetModules();
  await import('../src/app.js');
}

beforeEach(async () => {
  Object.assign(shown, {pictures: 0, positions: [], heard: [], silenced: 0, has3d: true});
  vi.stubGlobal('WebSocket', PageSocket);
  vi.stubGlobal('matchMedia', () => ({matches: false, addEventListener() {}}));
  server = await TestServer.start({gameSetup: SETUP});
});

afterEach(async () => {
  desktop.tell({type: 'rest'}); // so that the page of this test does nothing during the next
  await pause(20);
  await server.stop();
});

it('WEB-002: Positive: the page shows the standing, the round and turn, and the results', async () => {
  await open();
  await until(() => expect(server.openConnections).toBe(1));
  await until(() => expect(text('cover-title')).toBe('No battle is running'));
  server.send(tick(1), tick(2, {botStates: [bot(1, {energy: 40}), bot(2, {energy: 62.5})]}));
  await until(() => expect(text('turn')).toBe('TURN 2'));
  await until(() => expect(text('bots').replace(/\s+/g, ' ').trim()).toMatch(/^Bot 2 62\.5 .*Bot 1 40\.0/));
  expect(text('round')).toBe('ROUND 1');
  expect(isVisible('cover')).toBe(false);
  server.send({type: 'GameEndedEventForObserver', numberOfRounds: 1, results: [
    {id: 2, name: 'Walls', version: '1.0', rank: 1, totalScore: 120}]});
  await until(() => expect(text('cover-title')).toBe('Walls wins'));
  expect(text('cover-results')).toContain('Walls 1.0');
});

it('WEB-002: Positive: the end of a round is seen and heard, though the next round follows at once', async () => {
  await open();
  await until(() => expect(server.openConnections).toBe(1));
  for (let turn = 1; turn <= 10; turn++) {
    server.send(tick(turn, turn === 10 ? {botStates: [bot(1)], events: [killed(2)]} : {}));
    if (turn < 10) await pause(33);
  }
  server.send(tick(1, {roundNumber: 2}), tick(2, {roundNumber: 2}));
  await until(() => expect(text('round')).toBe('ROUND 2'));
  expect(shown.positions).toContain(10);
  expect(shown.heard).toEqual(['death']);
  await until(() => expect(text('turn')).toBe('TURN 2'));
});

it('WEB-004: Positive: the page says that the server cannot be reached, and shows the battle when it is back', async () => {
  const {port} = server;
  await server.stop();
  await open({url: `ws://localhost:${port}`});
  await until(() => expect(text('cover-title')).toBe('No connection to the server'));
  server = await TestServer.start({port});
  await until(() => expect(text('cover-title')).toBe('No battle is running'));
  server.send(tick(1));
  await until(() => expect(isVisible('cover')).toBe(false));
});

it('WEB-004: Negative: the page says that the server refused the secret, and leaves the battle to the Swing client', async () => {
  await server.stop();
  server = await TestServer.start({secret: 'right'});
  await open({url: server.url, secret: 'wrong'});
  await until(() => expect(text('cover-title')).toBe('The server did not let the page in'));
  expect(desktop.shows).toEqual([]);
});

it('WEB-007: Positive: a page that rests leaves the server, is silent, and shows the battle again when asked', async () => {
  await open();
  await until(() => expect(server.openConnections).toBe(1));
  server.send(tick(1));
  await until(() => expect(desktop.shows).toEqual(['show?page=1']));
  await until(() => expect(shown.pictures).toBeGreaterThan(0));

  desktop.tell({type: 'rest'});
  await until(() => expect(text('cover-title')).toBe('The battle is shown somewhere else'));
  await until(() => expect(server.openConnections).toBe(0));
  expect(shown.silenced).toBe(1);
  const {pictures} = shown;
  await pause(100);
  expect(shown.pictures).toBe(pictures);

  expect(text('cover-button')).toBe('Show the battle here');
  document.getElementById('cover-button')!.click();
  await until(() => expect(server.openConnections).toBe(1));
  await until(() => expect(text('cover-title')).toBe('No battle is running'));
  server.send(tick(2));
  await until(() => expect(desktop.shows).toEqual(['show?page=1', 'show?page=2']));
  await until(() => expect(shown.pictures).toBeGreaterThan(pictures));
});

it('WEB-007: Negative: a page without a turn to show, or without 3D, does not take the battle', async () => {
  shown.has3d = false;
  vi.spyOn(console, 'error').mockImplementation(() => {});
  await open();
  await until(() => expect(server.openConnections).toBe(1));
  expect(text('cover-title')).toBe('This browser cannot show 3D');
  server.send(tick(1), tick(2));
  await pause(100);
  expect(desktop.shows).toEqual([]);
});

it('WEB-001: Positive: the page speaks the language of the Swing client', async () => {
  await open(undefined, '?lang=da');
  await until(() => expect(text('cover-title')).toBe('Der er ingen kamp i gang'));
  expect(document.documentElement.lang).toBe('da');
});
