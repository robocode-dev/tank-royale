// @vitest-environment jsdom
import {File as NodeFile} from 'node:buffer';
import {readFileSync} from 'node:fs';
import {gzipSync} from 'node:zlib';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';
import {WebSocket} from 'ws';
import {makeCertificate} from '../scripts/certificate.mjs';
import type {Happening} from '../src/battle.js';
import {bot, ended, killed, recorded, SETUP, scan, started, TestServer, tick, wall} from './server.js';

const shown = vi.hoisted(() => ({pictures: 0, positions: [] as number[], heard: [] as string[], silenced: 0, has3d: true, hasSound: true, sound: {isOn: true, volume: -1}}));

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
    isOn = true;
    volume = -1;
    constructor() { shown.sound = this; }
    get isReady() { return shown.hasSound; }
    get isSupported() { return true; }
    start() { shown.hasSound = true; }
    silence() {
      shown.silenced++;
      shown.hasSound = false;
    }
    play(happening: Happening) { if (shown.hasSound) shown.heard.push(happening.kind); }
  },
}));

const html = readFileSync(`${import.meta.dirname}/../src/index.html`, 'utf8');
const text = (id: string) => document.getElementById(id)!.textContent!;
const isVisible = (id: string) => !document.getElementById(id)!.hidden;
const until = (check: () => void) => vi.waitFor(check, {timeout: 6000, interval: 10});
const pause = (millis: number) => new Promise(resolve => setTimeout(resolve, millis));

/** The certificate the browser trusts, if any. */
let trusted: string | undefined;

/** The simulated page and Node's own WebSocket do not agree on events. Unlike a browser, this one demands an error handler. */
class PageSocket extends WebSocket {
  constructor(url: string) {
    super(url, {ca: trusted});
    this.on('error', () => {});
  }
}

/** Stands in for the Swing client. */
class TestDesktop {
  readonly shows: string[] = [];
  /** Whether each session is still open. */
  readonly sessions: boolean[] = [];
  /** What the page has told about how far it has come. */
  readonly reached: string[] = [];
  /** The recording the Swing client plays, and where it is when a page takes it. */
  file?: Uint8Array;
  position = {turn: 0, paused: false};
  /** The recording is on its way until then. */
  isReady = Promise.resolve();
  private pages = 0;
  private stream?: ReadableStreamDefaultController<Uint8Array>;

  constructor(private readonly server: object, private readonly recording?: object) {
    vi.stubGlobal('fetch', async (path: string, {signal}: {signal?: AbortSignal}) => {
      if (path === 'session') {
        const body = new ReadableStream<Uint8Array>({start: stream => { this.stream = stream; }, cancel: () => { this.stream = undefined; }});
        const session = this.sessions.push(true) - 1;
        signal?.addEventListener('abort', () => { this.sessions[session] = false; });
        this.tell({type: 'hello', page: ++this.pages, server: this.server, recording: this.recording});
        return {ok: true, body};
      }
      if (path.startsWith('recording?')) await this.isReady;
      if (path.startsWith('recording?')) return {ok: this.file !== undefined, blob: async () => new NodeFile([this.file!], 'file')};
      if (path.startsWith('reached?')) {
        this.reached.push(path.slice(path.indexOf('&') + 1));
        return {ok: true};
      }
      this.shows.push(path);
      return path.includes('recording=') ? {ok: true, status: 200, json: async () => this.position} : {ok: true, status: 204};
    });
  }

  /** A page that has left hears nothing. */
  tell(message: object) {
    this.stream?.enqueue(new TextEncoder().encode(`${JSON.stringify(message)}\n`));
  }
}

let server: TestServer;
let desktop: TestDesktop;
/** Ends what the page of a test would go on with during the next: its pictures, and what it hears from the document. */
let endPage = () => {};

function followPage() {
  const ending = new AbortController();
  for (const target of [document, window]) {
    const add = target.addEventListener.bind(target) as typeof window.addEventListener;
    vi.spyOn(target as Window, 'addEventListener').mockImplementation((type: string, listener: EventListenerOrEventListenerObject) =>
      add(type, listener, {signal: ending.signal}));
  }
  const request = requestAnimationFrame;
  vi.stubGlobal('requestAnimationFrame', (draw: FrameRequestCallback) =>
    request(now => { if (!ending.signal.aborted) draw(now); }));
  endPage = () => {
    ending.abort();
    vi.restoreAllMocks();
    vi.stubGlobal('requestAnimationFrame', request);
  };
}

async function open(address: object = {url: server.url}, search = '', prepared?: TestDesktop) {
  desktop = prepared ?? new TestDesktop(address);
  history.replaceState(null, '', `/${search}#key`);
  document.body.innerHTML = /<body>([\s\S]*)<\/body>/.exec(html)![1]!.replace(/<script.*<\/script>/, '');
  vi.resetModules();
  followPage();
  await import('../src/app.js');
}

beforeEach(async () => {
  Object.assign(shown, {pictures: 0, positions: [], heard: [], silenced: 0, has3d: true, hasSound: true});
  vi.stubGlobal('WebSocket', PageSocket);
  vi.stubGlobal('matchMedia', () => ({matches: false, addEventListener() {}}));
  server = await TestServer.start({gameSetup: SETUP});
});

afterEach(async () => {
  desktop.tell({type: 'rest'}); // so that the page of this test does nothing during the next
  await pause(20);
  endPage();
  await server.stop();
});

describe('the page is experimental', () => {
  const feedback = () => document.getElementById('feedback') as HTMLAnchorElement;

  it('WEB-026: Positive: it says so and links to the form with the version, also when no battle is shown', async () => {
    await open({url: server.url, secret: 'the-secret'}, '?lang=en&version=1.8.0');
    await until(() => expect(text('cover-title')).toBe('No battle is running'));
    expect(text('experimental')).toBe('Experimental');
    expect(document.getElementById('experimental')!.title).toContain('can change');
    expect(text('feedback')).toBe('Give feedback');
    expect(feedback().href)
      .toBe('https://github.com/robocode-dev/tank-royale/issues/new?template=web_client_feedback.yml&version=1.8.0');
    expect([feedback().target, feedback().rel]).toEqual(['_blank', 'noopener noreferrer']);
  });

  it('WEB-026: Negative: the link has nothing about the server or the bots of a battle', async () => {
    await open({url: server.url, secret: 'the-secret'}, '?lang=en&version=1.8.0');
    await until(() => expect(text('cover-title')).toBe('No battle is running'));
    server.send(tick(1), tick(2));
    await until(() => expect(text('turn')).toBe('TURN 2'));
    expect([...new URL(feedback().href).searchParams.keys()]).toEqual(['template', 'version']);
    expect(feedback().href).not.toMatch(/localhost|the-secret|key/);
    expect(isVisible('experimental')).toBe(true);
  });

  it('WEB-026: Positive: the link works when the version is not known', async () => {
    await open(undefined, '?lang=en');
    expect(feedback().href).toBe('https://github.com/robocode-dev/tank-royale/issues/new?template=web_client_feedback.yml');
  });
});

describe('the page starts with the sound as in the Swing client', () => {
  const control = (id: string) => document.getElementById(id) as HTMLInputElement;

  it('SND-004: Positive: it starts with the volume it is opened with, and a change stays on the page', async () => {
    await open({url: server.url}, '?lang=en&sound=on&volume=35');
    expect([control('sound').checked, control('volume').value]).toEqual([true, '35']);
    expect([shown.sound.isOn, shown.sound.volume]).toEqual([true, 0.35]);
    await until(() => expect(text('cover-title')).toBe('No battle is running'));
    const told = () => [...desktop.shows, ...desktop.reached, desktop.sessions.length];
    const before = told();
    control('volume').value = '80';
    control('volume').dispatchEvent(new Event('input'));
    control('sound').click();
    expect([shown.sound.isOn, shown.sound.volume]).toEqual([false, 0.8]);
    await pause(300);
    expect(told()).toEqual(before); // the Swing client hears nothing of it
  });

  it('SND-004: Negative: when the sound is off there, the page neither plays it nor asks for a click', async () => {
    shown.hasSound = false;
    await open({url: server.url}, '?lang=en&sound=off&volume=50');
    await until(() => expect(text('cover-title')).toBe('No battle is running'));
    server.send(tick(1), tick(2));
    await until(() => expect(text('turn')).toBe('TURN 2'));
    expect([control('sound').checked, shown.sound.isOn]).toEqual([false, false]);
    expect(isVisible('sound-help')).toBe(false);
  });

  it.each(['', '?sound=loud&volume=loud'])('SND-004: Positive: the sound is on when the address says nothing about it: "%s"', async search => {
    await open({url: server.url}, search);
    expect([shown.sound.isOn, shown.sound.volume]).toEqual([true, 0.7]);
  });
});

describe('the browser keeps the sound off until the player has touched the page', () => {
  const untouched = async () => {
    shown.hasSound = false;
    await open({url: server.url}, '?lang=en');
    await until(() => expect(text('cover-title')).toBe('No battle is running'));
  };

  it('WEB-028: Positive: a button over the battle asks for a click, and goes away when there is sound', async () => {
    await untouched();
    server.send(tick(1), tick(2));
    await until(() => expect(isVisible('sound-help')).toBe(true));
    expect(text('sound-help').trim()).toBe('Click for sound');
    expect(document.getElementById('sound-help')!.closest('.view')).not.toBeNull();
    shown.hasSound = true;
    await until(() => expect(isVisible('sound-help')).toBe(false));
  });

  it('WEB-028: Negative: nothing asks for a click when no battle is shown or the player has turned the sound off', async () => {
    await untouched();
    expect(isVisible('sound-help')).toBe(false);
    server.send(tick(1), tick(2));
    await until(() => expect(isVisible('sound-help')).toBe(true));
    document.getElementById('sound')!.click();
    expect(isVisible('sound-help')).toBe(false);
  });

  it('WEB-028: Negative: it stops asking when the battle is no longer shown', async () => {
    await untouched();
    server.send(tick(1), tick(2));
    await until(() => expect(isVisible('sound-help')).toBe(true));
    desktop.tell({type: 'rest'}); // the battle is shown in the Swing client again
    await until(() => expect(isVisible('cover')).toBe(true));
    expect(isVisible('sound-help')).toBe(false);
  });

  it('WEB-028: Negative: it stops asking when the connection is lost', async () => {
    await untouched();
    server.send(tick(1), tick(2));
    await until(() => expect(isVisible('sound-help')).toBe(true));
    await server.stop();
    await until(() => expect(isVisible('cover')).toBe(true));
    expect(isVisible('sound-help')).toBe(false);
    server = await TestServer.start({gameSetup: SETUP}); // for the end of the test
  });
});

describe('a server with an encrypted connection', () => {
  const certificate = makeCertificate();

  beforeEach(async () => {
    await server.stop();
    server = await TestServer.start({gameSetup: SETUP, certificate, secret: 'its-secret'});
  });
  afterEach(() => { trusted = undefined; });

  it('WEB-023: Positive: the page shows its battle, also when the address has a path', async () => {
    trusted = certificate.ca;
    await open({url: `${server.url}/tankroyale`, secret: 'its-secret'});
    await until(() => expect(text('cover-title')).toBe('No battle is running'));
    server.send(tick(1), tick(2));
    await until(() => expect(text('turn')).toBe('TURN 2'));
    expect(server.url).toMatch(/^wss:/);
    expect(server.paths).toEqual(['/tankroyale']);
  });

  it('WEB-024: Negative: the page does not connect when the certificate is not trusted, and names it as a possible reason', async () => {
    await open({url: server.url, secret: 'its-secret'});
    await until(() => expect(text('cover-title')).toBe('No connection to the server'));
    expect(text('cover-help')).toContain('may not trust its certificate');
    expect(isVisible('cover-button')).toBe(false);
    expect(server.paths).toEqual([]);
  });
});

it('WEB-024: Negative: the certificate is not mentioned when the connection is not encrypted', async () => {
  await open();
  await until(() => expect(text('cover-title')).toBe('No battle is running'));
  await server.stop();
  await until(() => expect(text('cover-title')).toBe('No connection to the server'));
  expect(text('cover-help')).not.toContain('certificate');
  server = await TestServer.start({gameSetup: SETUP}); // for the end of the test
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

const shortBattle = (turns = 40) => [started(), {type: 'RoundStartedEvent', roundNumber: 1},
  ...Array.from({length: turns}, (_, index) => tick(index + 1)),
  tick(turns + 1, {botStates: [bot(2)], events: [killed(1)]}), {type: 'RoundEndedEventForObserver'}, ended];

const fileOf = (content: Uint8Array, name = 'battle.battle') => new NodeFile([content], name);

function choose(file: NodeFile) {
  const input = document.getElementById('file') as HTMLInputElement;
  Object.defineProperty(input, 'files', {value: [file], configurable: true});
  Object.defineProperty(input, 'value', {value: '', writable: true, configurable: true});
  input.dispatchEvent(new Event('change'));
}

function drop(file: NodeFile) {
  const event = new Event('drop', {bubbles: true, cancelable: true});
  Object.assign(event, {dataTransfer: {types: ['Files'], files: [file]}});
  document.dispatchEvent(event);
  return event;
}

const press = (key: string, target: Element = document.body) => {
  const event = new KeyboardEvent('keydown', {key, bubbles: true, cancelable: true});
  target.dispatchEvent(event);
  return event;
};
const click = (id: string) => document.getElementById(id)!.click();

it('WEB-009: Positive: a chosen recording is played to its results without a server', async () => {
  await server.stop();
  await open();
  await until(() => expect(text('cover-title')).toBe('No connection to the server'));
  choose(fileOf(gzipSync(recorded(...shortBattle())), 'battle.battle.gz'));
  await until(() => expect(text('mode')).toBe('REPLAY'));
  expect(isVisible('cover')).toBe(false);
  await until(() => expect(text('bots')).toContain('Corners'));
  await until(() => expect(text('cover-title')).toBe('Walls wins'));
  expect(text('turn')).toBe('TURN 41');
  expect(shown.heard).toEqual(['death']);
  click('forward'); // there is no later turn, but the battle is seen again
  expect(isVisible('cover')).toBe(false);
  click('play'); // to the end
  await until(() => expect(isVisible('cover')).toBe(true));
  click('play'); // again from the beginning
  await until(() => expect(isVisible('cover')).toBe(false));
  await until(() => expect(text('turn')).toMatch(/^TURN [1-9]$/));
});

it('WEB-009: Positive: a dropped recording is played, and the browser does not leave the page', async () => {
  await open();
  expect(drop(fileOf(recorded(...shortBattle()))).defaultPrevented).toBe(true);
  await until(() => expect(text('mode')).toBe('REPLAY'));
});

it('WEB-009: Negative: what is written in a recording does not become a part of the page', async () => {
  await open();
  const evil = '<img src=x>';
  drop(fileOf(recorded(tick(1, {botStates: [bot(1, {name: evil, bodyColor: '"><img>'})], events: [killed(1)]}), tick(2))));
  await until(() => expect(text('bots')).toContain(evil));
  expect(document.querySelector('img')).toBeNull();
});

it('WEB-010: Positive: the player pauses, steps and jumps with the keys, the buttons and the timeline', async () => {
  await open();
  drop(fileOf(recorded(...shortBattle(300))));
  await until(() => expect(isVisible('playback')).toBe(true));
  press(' ');
  expect(document.getElementById('play')!.getAttribute('aria-label')).toBe('Play');
  const timeline = document.getElementById('timeline') as HTMLInputElement;
  expect(timeline.max).toBe('300');
  timeline.value = '100';
  timeline.dispatchEvent(new Event('input'));
  await until(() => expect(text('turn')).toBe('TURN 101'));
  dispatchEvent(new Event('pointerup'));
  await pause(100);
  expect(text('turn')).toBe('TURN 101'); // it was not playing before, so it does not play now
  press('ArrowRight', timeline);
  await until(() => expect(text('turn')).toBe('TURN 102'));
  click('back');
  click('back');
  await until(() => expect(text('turn')).toBe('TURN 100'));

  const skull = document.querySelector<HTMLElement>('#marks .skull.last')!;
  expect(skull.title).toBe('Corners');
  skull.click();
  await until(() => expect(text('turn')).toBe('TURN 301'));
  await until(() => expect(text('left')).toBe('1 left'));
  expect(shown.heard).toEqual([]);
  click('back');
  click('forward');
  await until(() => expect(shown.heard).toEqual(['death']));
});

it('WEB-010: Positive: the list of speeds decides how fast the recording plays, also while it plays', async () => {
  const speed = () => document.getElementById('speed') as HTMLSelectElement;
  const choose = (turns: number) => {
    speed().value = String(turns);
    speed().dispatchEvent(new Event('change'));
  };
  const turnsIn = async (millis: number) => {
    const [from, start] = [shown.positions.at(-1)!, performance.now()];
    await pause(millis);
    return (shown.positions.at(-1)! - from) / (performance.now() - start) * 1000;
  };
  await open();
  drop(fileOf(recorded(...shortBattle(900))));
  await until(() => expect(shown.positions.at(-1)).toBeGreaterThan(1));
  expect(speed().value).toBe('30');
  const usual = await turnsIn(600);
  choose(250);
  const fast = await turnsIn(600);
  choose(5);
  const slow = await turnsIn(600);
  expect(usual).toBeGreaterThan(15);
  expect(usual).toBeLessThan(60);
  expect(fast).toBeGreaterThan(125);
  expect(slow).toBeLessThan(15);
});

it('WEB-010: Positive: the timeline marks where each round after the first begins, and a click goes there', async () => {
  await open();
  drop(fileOf(recorded(started(), ...[1, 2, 3].flatMap(roundNumber =>
    Array.from({length: 40}, (_, index) => tick(index + 1, {roundNumber}))), ended)));
  await until(() => expect(isVisible('playback')).toBe(true));
  const marks = [...document.querySelectorAll<HTMLElement>('#marks .round')];
  expect(marks.map(({dataset}) => dataset.index)).toEqual(['40', '80']);
  expect(marks.map(({style}) => parseFloat(style.getPropertyValue('--place')))).toEqual([40, 80].map(index => expect.closeTo(index / 119 * 100)));
});

it('WEB-010: Positive: the recording plays on after the timeline has been dragged, also when it is let go where it was', async () => {
  await open();
  drop(fileOf(recorded(...shortBattle(3000))));
  await until(() => expect(isVisible('playback')).toBe(true));
  const timeline = document.getElementById('timeline') as HTMLInputElement;
  timeline.value = '1000';
  timeline.dispatchEvent(new Event('input'));
  await until(() => expect(text('turn')).toBe('TURN 1001'));
  await pause(100);
  expect(text('turn')).toBe('TURN 1001');
  dispatchEvent(new Event('pointerup'));
  await until(() => expect(Number(text('turn').slice(5))).toBeGreaterThan(1003));
});

it('WEB-010: Negative: keys that belong to a button or a list are left to it, unless it was clicked', async () => {
  await open();
  drop(fileOf(recorded(...shortBattle(300))));
  await until(() => expect(isVisible('playback')).toBe(true));
  expect(press(' ', document.getElementById('open')!).defaultPrevented).toBe(false);
  expect(press('ArrowRight', document.getElementById('speed')!).defaultPrevented).toBe(false);
  expect(document.getElementById('play')!.getAttribute('aria-label')).toBe('Pause');

  // A button that was clicked with the mouse has the focus too, but the viewer means the recording.
  document.body.dispatchEvent(new Event('pointerdown', {bubbles: true}));
  expect(press(' ', document.getElementById('open')!).defaultPrevented).toBe(true);
  expect(document.getElementById('play')!.getAttribute('aria-label')).toBe('Play');
});

it('WEB-011: Negative: a file that is not a recording gives a message, and the live battle stays', async () => {
  await open();
  await until(() => expect(server.openConnections).toBe(1));
  server.send(tick(1));
  await until(() => expect(isVisible('cover')).toBe(false));
  choose(fileOf(Buffer.from('{"hello": 1}'), 'notes.txt'));
  await until(() => expect(text('notice')).toMatch(/^notes\.txt cannot be played\./));
  expect(isVisible('notice')).toBe(true);
  expect(text('mode')).toBe('LIVE');
  server.send(tick(2));
  await until(() => expect(text('turn')).toBe('TURN 2'));
  expect(desktop.sessions).toEqual([true]);
});

it('WEB-012: Positive: the live battle is left to the Swing client while a recording plays, and is shown again when asked', async () => {
  await open();
  await until(() => expect(server.openConnections).toBe(1));
  server.send(tick(7));
  await until(() => expect(desktop.shows).toEqual(['show?page=1']));
  expect(isVisible('to-desktop')).toBe(false);

  drop(fileOf(recorded(...shortBattle(300))));
  await until(() => expect(text('mode')).toBe('REPLAY'));
  await until(() => expect(server.openConnections).toBe(0));
  expect(desktop.sessions).toEqual([false]);

  click('to-desktop');
  await until(() => expect(server.openConnections).toBe(1));
  expect(isVisible('playback')).toBe(false);
  server.send(tick(9));
  await until(() => expect(text('turn')).toBe('TURN 9'));
  expect(text('mode')).toBe('LIVE');
  expect(desktop.shows).toEqual(['show?page=1', 'show?page=2']);
});

const offer = (number: number, name = 'battle.battle.gz') => ({number, name});

it('WEB-015: Positive: the recording of the Swing client goes on from the same turn, and the page tells how far it comes', async () => {
  const swing = new TestDesktop({url: server.url}, offer(1));
  swing.file = gzipSync(recorded(...shortBattle(300)));
  swing.position = {turn: 120, paused: true};
  await open(undefined, '', swing);
  await until(() => expect(swing.shows).toEqual(['show?page=1&recording=1']));
  await until(() => expect(text('turn')).toBe('TURN 121'));
  expect(text('mode')).toBe('REPLAY');
  expect(isVisible('to-desktop')).toBe(false);
  expect(server.openConnections).toBe(0);
  await until(() => expect(swing.reached).toEqual(['recording=1&turn=120&paused=true']));

  click('play');
  await until(() => expect(swing.reached.at(-1)).toMatch(/turn=12[1-9]&paused=false/));
  click('play');
  const turnShown = Number(text('turn').slice(5));
  dispatchEvent(new Event('pagehide'));
  expect(swing.reached.at(-1)).toMatch(/paused=true/);
  expect(Number(/turn=(\d+)/.exec(swing.reached.at(-1)!)![1])).toBeGreaterThanOrEqual(turnShown - 1);
  expect(shown.heard).toEqual([]);
});

it('WEB-015: Positive: a page with a live battle follows when the Swing client plays a recording, another one, and none', async () => {
  await open();
  await until(() => expect(server.openConnections).toBe(1));
  server.send(tick(1));
  await until(() => expect(desktop.shows).toEqual(['show?page=1']));

  desktop.file = recorded(...shortBattle(300));
  desktop.tell({type: 'recording', recording: offer(1)});
  await until(() => expect(desktop.shows.at(-1)).toBe('show?page=1&recording=1'));
  await until(() => expect(server.openConnections).toBe(0));
  desktop.file = recorded(...shortBattle(50));
  desktop.position = {turn: 0, paused: true};
  desktop.tell({type: 'recording', recording: offer(2)});
  await until(() => expect(desktop.shows.at(-1)).toBe('show?page=1&recording=2'));
  await until(() => expect((document.getElementById('timeline') as HTMLInputElement).max).toBe('50'));

  desktop.tell({type: 'recording'});
  await until(() => expect(server.openConnections).toBe(1));
  expect(isVisible('playback')).toBe(false);
  server.send(tick(4));
  await until(() => expect(text('turn')).toBe('TURN 4'));
  expect(text('mode')).toBe('LIVE');
});

it('WEB-015: Positive: the page gives the recording back when it has to rest, and gets it again when asked', async () => {
  const swing = new TestDesktop({url: server.url}, offer(1));
  swing.file = recorded(...shortBattle(300));
  await open(undefined, '', swing);
  await until(() => expect(text('mode')).toBe('REPLAY'));
  swing.tell({type: 'rest'});
  await until(() => expect(text('cover-title')).toBe('The battle is shown somewhere else'));
  expect(isVisible('playback')).toBe(false);
  swing.position = {turn: 200, paused: true};
  click('cover-button');
  await until(() => expect(swing.shows.at(-1)).toBe('show?page=2&recording=1'));
  await until(() => expect(text('turn')).toBe('TURN 201'));
});

it('WEB-015: Negative: a recording the page cannot play stays in the Swing client, and the page says why', async () => {
  const swing = new TestDesktop({url: server.url}, offer(1, 'broken.battle'));
  swing.file = Buffer.from('broken');
  await open(undefined, '', swing);
  await until(() => expect(text('cover-title')).toBe('The battle is shown somewhere else'));
  expect(isVisible('notice')).toBe(true);
  expect(text('notice')).toMatch(/^broken\.battle cannot be played/);
  expect([swing.shows, swing.sessions]).toEqual([[], [false]]);
});

it('WEB-015: Negative: a file opened on the page takes the place of the recording from the Swing client, which is told nothing about it', async () => {
  const swing = new TestDesktop({url: server.url}, offer(1));
  swing.file = recorded(...shortBattle(300));
  swing.position = {turn: 7, paused: true};
  await open(undefined, '', swing);
  await until(() => expect(text('turn')).toBe('TURN 8'));
  drop(fileOf(recorded(...shortBattle(20))));
  await until(() => expect(isVisible('to-desktop')).toBe(true));
  expect(swing.sessions).toEqual([false]);
  const {length} = swing.reached;
  await pause(400);
  expect(swing.reached.length).toBe(length);
  expect(swing.reached.at(-1)).toBe('recording=1&turn=7&paused=true');
});

it.each([['at once', false], ['after another recording', true]])(
  'WEB-011: Negative: a damaged file does not stop the recording from the Swing client that is being opened %s', async (_, isSecond) => {
    const swing = new TestDesktop({url: server.url}, offer(1));
    swing.file = recorded(...shortBattle(300));
    swing.position = {turn: 7, paused: true};
    let send = () => {};
    const slow = () => { swing.isReady = new Promise(resolve => { send = resolve; }); };
    if (!isSecond) slow();
    await open(undefined, '', swing);
    if (isSecond) {
      await until(() => expect(text('turn')).toBe('TURN 8'));
      slow();
      swing.position = {turn: 20, paused: true};
      swing.tell({type: 'recording', recording: offer(2)});
    }
    await until(() => expect(text('cover-title')).toBe('Opening battle.battle.gz'));
    drop(fileOf(Buffer.from('{"hello": 1}'), 'notes.txt'));
    await until(() => expect(text('notice')).toMatch(/^notes\.txt cannot be played/));
    send();
    await until(() => expect(text('turn')).toBe(isSecond ? 'TURN 21' : 'TURN 8'));
    expect(swing.shows.at(-1)).toBe(`show?page=1&recording=${isSecond ? 2 : 1}`);
    expect(isVisible('cover')).toBe(false);
    expect(isVisible('notice')).toBe(true); // the player can still read what was wrong with the file
  });

it('WEB-015: Negative: a file opened before the recording from the Swing client has arrived is played instead of it', async () => {
  const swing = new TestDesktop({url: server.url}, offer(1));
  swing.file = recorded(...shortBattle(300));
  let send = () => {};
  swing.isReady = new Promise(resolve => { send = resolve; });
  await open(undefined, '', swing);
  await until(() => expect(text('cover-title')).toBe('Opening battle.battle.gz'));
  drop(fileOf(recorded(...shortBattle(20))));
  await until(() => expect(isVisible('to-desktop')).toBe(true));
  send();
  await pause(200);
  expect((document.getElementById('timeline') as HTMLInputElement).max).toBe('20');
  expect([swing.shows, swing.reached]).toEqual([[], []]);
});

it('WEB-009: Positive: a page that rests plays a dropped recording with sound, and says that it is being read until then', async () => {
  // The browser starts no sound before the player has touched the page.
  Object.defineProperty(navigator, 'userActivation', {value: {hasBeenActive: true}, configurable: true});
  await open();
  await until(() => expect(server.openConnections).toBe(1));
  const file = fileOf(recorded(...shortBattle(20)));
  let finish = () => {};
  const isRead = new Promise<void>(resolve => { finish = resolve; });
  const slice = file.slice.bind(file);
  Object.assign(file, {slice: (from: number, to: number) => {
    const part = slice(from, to);
    return {arrayBuffer: async () => { await isRead; return part.arrayBuffer(); }};
  }});
  drop(file);
  desktop.tell({type: 'rest'});
  await until(() => expect(text('cover-title')).toBe('The battle is shown somewhere else'));
  expect([isVisible('notice'), text('notice')]).toEqual([true, 'Opening battle.battle']);
  expect(shown.hasSound).toBe(false);
  finish();
  await until(() => expect(text('mode')).toBe('REPLAY'));
  expect(isVisible('notice')).toBe(false);
  await until(() => expect(shown.heard).toEqual(['death']));
});

const goTo = (index: number) => {
  const timeline = document.getElementById('timeline') as HTMLInputElement;
  timeline.value = String(index);
  timeline.dispatchEvent(new Event('input'));
  timeline.dispatchEvent(new Event('change'));
};
const consoleRows = () => [...document.querySelectorAll('.console .listing:not([hidden]) .lines > div')].map(({textContent}) => textContent);
const openConsole = (name: string) => document.querySelector<HTMLElement>(`.open-console[aria-label="Console of ${name}"]`)!.click();
const writes = (stdOut: string) => ({botStates: [bot(1, {stdOut}), bot(2)]});

it('WEB-016: Positive: the console of a bot in a live battle has all it has written since the page was opened', async () => {
  await open();
  await until(() => expect(server.openConnections).toBe(1));
  server.send(tick(7, writes('first')));
  await until(() => expect(text('turn')).toBe('TURN 7'));
  server.send(tick(8, writes('second')));
  await until(() => expect(text('turn')).toBe('TURN 8'));
  openConsole('Bot 1');
  await until(() => expect(consoleRows()).toEqual([
    'The text begins at round 1, turn 7. The page does not have what was written before.', '7first', '8second']));
  const button = document.querySelector('.open-console')!;
  expect(button.getAttribute('aria-pressed')).toBe('true');
  server.send(tick(1, {roundNumber: 2, ...writes('again')}));
  await until(() => expect(consoleRows().slice(-2)).toEqual(['Round 2', '1again']));

  server.send(started(), tick(1, writes('another battle')));
  await until(() => expect(consoleRows()).toEqual(['Round 1', '1another battle']));
  document.querySelector<HTMLElement>('.open-console')!.click();
  expect(isVisible('consoles')).toBe(false);
  expect(button.getAttribute('aria-pressed')).toBe('false');
});

it('WEB-018: Positive: the console of a bot in a recording follows the turn that is shown', async () => {
  await open();
  drop(fileOf(recorded(started(), ...Array.from({length: 300}, (_, index) =>
    tick(index + 1, writes((index + 1) % 100 ? '' : `line ${index + 1}`))), ended)));
  await until(() => expect(isVisible('playback')).toBe(true));
  press(' ');
  await until(() => expect(document.querySelector('.open-console[aria-label="Console of Corners"]')).not.toBeNull());
  openConsole('Corners');
  goTo(250);
  await until(() => expect(consoleRows()).toEqual(['Round 1', '100line 100', '200line 200']));
  goTo(198);
  await until(() => expect(consoleRows()).toEqual(['Round 1', '100line 100']));
  press('ArrowRight');
  await until(() => expect(consoleRows()).toEqual(['Round 1', '100line 100', '200line 200']));
});

const chooseTab = (name: string) =>
  [...document.querySelectorAll<HTMLElement>('.tabs button')].find(({textContent}) => textContent === name)!.click();
const eventRows = () => [...document.querySelectorAll('details.event summary')].map(({textContent}) => textContent);
const propertyOf = (name: string) =>
  [...document.querySelectorAll('.properties tr')].find(row => row.firstElementChild!.textContent === name)?.lastElementChild!.textContent;

it('WEB-021: Positive: the events of a bot in a live battle are those since the page was opened', async () => {
  await open();
  await until(() => expect(server.openConnections).toBe(1));
  server.send(tick(7, {events: [wall(7, 1)]}));
  await until(() => expect(text('turn')).toBe('TURN 7'));
  server.send(tick(8, {events: [scan(8, 1, 2)]}));
  await until(() => expect(text('turn')).toBe('TURN 8'));
  openConsole('Bot 1');
  chooseTab('Events');
  await until(() => expect(eventRows()).toEqual(['7BotHitWallEvent', '8ScannedBotEvent2 (Bot 2 1.0) · energy 87.7 · x 10 · y 20.3']));
  server.send(started(), tick(1, {events: [wall(1, 1)]}));
  await until(() => expect(document.querySelector('.open-console[aria-label="Console of Corners"]')).not.toBeNull());
  await until(() => expect(eventRows()).toEqual(['1BotHitWallEvent']));
});

it.each(['Walls', 'Bot 1'])('WEB-020: Negative: nothing from the battle before is shown when the page comes back to another one (%s)', async name => {
  await open();
  await until(() => expect(server.openConnections).toBe(1));
  server.send(tick(1, {...writes('before'), events: [wall(1, 1)]}));
  await until(() => expect(text('turn')).toBe('TURN 1'));
  openConsole('Bot 1');
  chooseTab('Events');
  await until(() => expect(eventRows()).toEqual(['1BotHitWallEvent']));
  desktop.tell({type: 'rest'});
  await until(() => expect(server.openConnections).toBe(0));
  document.getElementById('cover-button')!.click();
  await until(() => expect(server.openConnections).toBe(1));
  await until(() => expect(text('cover-title')).toBe('No battle is running'));
  server.send(tick(50, {botStates: [bot(1, {name}), bot(2)], events: [wall(50, 1)]}));
  await until(() => expect(text('turn')).toBe('TURN 50'));
  await until(() => expect(document.querySelector(`.open-console[aria-label="Console of ${name}"]`)).not.toBeNull());
  if (!isVisible('consoles')) openConsole(name);
  chooseTab('Events');
  await until(() => expect(eventRows()).toEqual(['50BotHitWallEvent']));
  chooseTab('Console');
  await until(() => expect(consoleRows()).toEqual(['The text begins at round 1, turn 50. The page does not have what was written before.']));
});

it('WEB-022: Positive: the properties of a bot in a live battle are those of the turn that is shown', async () => {
  await open();
  await until(() => expect(server.openConnections).toBe(1));
  server.send(tick(7));
  await until(() => expect(text('turn')).toBe('TURN 7'));
  openConsole('Bot 1');
  chooseTab('Properties');
  await until(() => expect(propertyOf('turn')).toBe('7'));
  server.send(tick(8, {botStates: [bot(1, {energy: 55.5}), bot(2)]}));
  await until(() => expect([propertyOf('turn'), propertyOf('energy')]).toEqual(['8', '55.5']));
});

/** Plays a recording, stops it and opens the console of a bot that loses energy and hits the wall every 100 turns. */
async function openRecordedConsole(tab: string) {
  await open();
  drop(fileOf(recorded(started(), ...Array.from({length: 300}, (_, index) => tick(index + 1, {
    botStates: [bot(1, {energy: 400 - index}), bot(2)], events: (index + 1) % 100 ? [] : [wall(index + 1, 1)],
  })), ended)));
  await until(() => expect(isVisible('playback')).toBe(true));
  press(' ');
  await until(() => expect(document.querySelector('.open-console[aria-label="Console of Corners"]')).not.toBeNull());
  openConsole('Corners');
  chooseTab(tab);
}

it('WEB-021: Positive: the events of a bot in a recording follow the turn that is shown', async () => {
  await openRecordedConsole('Events');
  goTo(250);
  await until(() => expect(eventRows()).toEqual(['100BotHitWallEvent', '200BotHitWallEvent']));
  goTo(198);
  await until(() => expect(eventRows()).toEqual(['100BotHitWallEvent']));
  press('ArrowRight');
  await until(() => expect(eventRows()).toEqual(['100BotHitWallEvent', '200BotHitWallEvent']));
});

it('WEB-022: Positive: the properties of a bot in a recording follow the turn that is shown', async () => {
  await openRecordedConsole('Properties');
  goTo(198);
  await until(() => expect([propertyOf('turn'), propertyOf('energy')]).toEqual(['199', '202']));
  press('ArrowRight');
  await until(() => expect([propertyOf('turn'), propertyOf('energy')]).toEqual(['200', '201']));
});
