// @vitest-environment jsdom
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {BotTexts} from '../src/bot-texts.js';
import {BattleLog} from '../src/battle-log.js';
import {Consoles, MAX_CHARACTERS} from '../src/consoles.js';
import {MAX_LINES, NEWEST_LINES} from '../src/listing.js';
import type {TickEvent} from '../src/protocol.js';
import {LANGUAGES} from '../src/texts.js';
import {bot, bullet, killed, scan, tick, wall} from './server.js';

const LINE = 20;
let place: HTMLElement;
let consoles: Consoles;
let texts: BotTexts;
let log: BattleLog;
let ticks: Map<number, TickEvent>;
let messages: string[];
let now = 0;
/** How many lines can be seen in the list. */
let visibleLines = 10;

const show = (moment: number, from = texts) => consoles.show({texts: from, log}, moment, new Map(), now += 1000);
const lines = (index = 0) => place.children[index]!.querySelector('.lines') as HTMLElement;
const rows = (index = 0) => [...lines(index).children].map(row => [...row.children].map(part => part.textContent).join('|'));
const press = (text: string, index = 0) =>
  [...place.children[index]!.querySelectorAll('button')].find(button => button.textContent === text)!.click();
const write = (moment: number, stdOut: string) => texts.add(tick(moment, {botStates: [bot(1, {stdOut}), bot(2)]}), moment, moment === 1);

/** The simulated page has no heights, so every line is 20 pixels high here, and ten of them can be seen. */
function measure() {
  const element = lines();
  Object.defineProperties(element, {
    scrollHeight: {get: () => element.childElementCount * LINE}, clientHeight: {get: () => visibleLines * LINE}, clientWidth: {value: 300},
  });
  return element;
}

/** The viewer scrolls, with the wheel. */
function scrollTo(top: number) {
  lines().dispatchEvent(new WheelEvent('wheel', {deltaY: top < lines().scrollTop ? -100 : 100}));
  browserScrollsTo(top);
}

/** The browser tells of a scroll that the viewer did not make. */
function browserScrollsTo(top: number) {
  lines().scrollTop = top;
  lines().dispatchEvent(new Event('scroll'));
}
const lineAtTop = () => rows()[Math.floor(lines().scrollTop / LINE)];

beforeEach(() => {
  document.body.innerHTML = '<aside hidden></aside>';
  place = document.querySelector('aside')!;
  messages = [];
  visibleLines = 10;
  texts = new BotTexts(MAX_CHARACTERS);
  ticks = new Map();
  log = new BattleLog(moment => ticks.get(moment));
  consoles = new Consoles(place, LANGUAGES.en!, message => messages.push(message));
});

describe('the console', () => {
  it('WEB-016: Positive: both outputs are shown with turn numbers, rounds, styles and the end of the bot', () => {
    texts.add(tick(1, {botStates: [bot(1, {stdOut: 'Hello\nthere\n'})]}), 1, true);
    texts.add(tick(2, {botStates: [bot(1, {stdOut: '\x1b[1;31mred\x1b[0m plain', stdErr: 'wrong'})]}), 2, false);
    texts.add(tick(3, {botStates: [], events: [killed(1)]}), 3, false);
    consoles.toggle(1, 'Corners');
    show(3);
    expect(rows()).toEqual(['|Round 1', '1|Hello', '|there', '2|red plain', '2|wrong', '3|The bot was destroyed']);
    expect([...lines().children].map(({className}) => className)).toEqual(['round', 'output', 'output', 'output', 'error', 'destroyed']);
    const red = lines().querySelector<HTMLElement>('span span')!;
    expect([red.textContent, red.style.color, red.style.fontWeight]).toEqual(['red', 'var(--terminal-1)', 'bold']);
    expect(place.querySelector('h2')!.textContent).toBe('Corners');
  });

  it('WEB-016: Negative: what a bot writes does not become a part of the page', () => {
    write(1, '<img src=x onerror=alert(1)>\x1b[38;2;1;2;3m</div><script>');
    consoles.toggle(1, '<b>Corners');
    show(1);
    expect(rows()[1]).toBe('1|<img src=x onerror=alert(1)></div><script>');
    expect(place.querySelector('img, script, b')).toBeNull();
  });

  it('WEB-016: Positive: three consoles can be open, and a fourth takes the place of the first', () => {
    texts.add(tick(1, {botStates: [1, 2, 3, 4].map(id => bot(id, {stdOut: `I am ${id}`}))}), 1, true);
    for (const id of [1, 2, 3]) consoles.toggle(id, `Bot ${id}`);
    show(1);
    expect(messages).toEqual([]);
    consoles.toggle(4, 'Bot 4');
    show(1);
    expect([...place.querySelectorAll('h2')].map(({textContent}) => textContent)).toEqual(['Bot 2', 'Bot 3', 'Bot 4']);
    expect(rows(2)).toEqual(['|Round 1', '1|I am 4']);
    expect(messages).toEqual(['The console of Bot 1 was closed, because three can be open at once.']);
    press('Close');
    consoles.toggle(3, 'Bot 3');
    expect([1, 2, 3, 4].map(id => consoles.isOpen(id))).toEqual([false, false, false, true]);
    press('Close');
    expect(place.hidden).toBe(true);
  });

  it('WEB-016: Positive: it says so while the bot has written nothing', () => {
    write(1, '');
    consoles.toggle(1, 'Corners');
    show(1);
    const empty = place.querySelector('p')!;
    expect([empty.hidden, empty.textContent]).toEqual([false, 'The bot has not written anything yet.']);
    write(2, 'x');
    show(2);
    expect(empty.hidden).toBe(true);
  });

  it('WEB-016: Negative: a console does not go on with another bot in the next battle', () => {
    write(1, 'x');
    consoles.toggle(1, 'Bot 1');
    show(1);
    const next = new BotTexts();
    next.add(tick(1, {botStates: [bot(1, {name: 'Another'})]}), 1, true);
    show(1, next);
    expect(consoles.isOpen(1)).toBe(false);
  });

  it('WEB-016: Positive: the text is copied with its turns, and can be cleared', async () => {
    const written: string[] = [];
    vi.stubGlobal('navigator', {clipboard: {writeText: async (text: string) => void written.push(text)}});
    write(1, 'one\ntwo');
    write(2, '\x1b[31mthree');
    consoles.toggle(1, 'Corners');
    show(2);
    press('Copy');
    await vi.waitFor(() => expect(messages).toEqual(['The text has been copied.']));
    expect(written).toEqual(['Round 1\n1 one\ntwo\n2 three\n']);
    press('Clear');
    expect(rows()).toEqual([]);
    write(3, 'four');
    show(3);
    expect(rows()).toEqual(['3|four']);
    vi.unstubAllGlobals();
  });

  it('WEB-017: Positive: the newest line is followed, and only the newest lines are on the page', () => {
    consoles.toggle(1, 'Corners');
    measure();
    for (let turn = 1; turn <= 400; turn++) {
      write(turn, `line ${turn}`);
      show(turn);
      expect(lines().scrollTop).toBe(lines().childElementCount * LINE);
    }
    expect(rows().length).toBe(NEWEST_LINES);
    expect(rows().at(-1)).toBe('400|line 400');
  });

  it('WEB-017: Positive: what is being read stays where it is until the viewer is back at the end', () => {
    consoles.toggle(1, 'Corners');
    measure();
    for (let turn = 1; turn <= 400; turn++) write(turn, `line ${turn}`);
    show(400);
    scrollTo(100 * LINE);
    expect(lineAtTop()).toBe('351|line 351');
    expect(rows().length).toBe(401); // all the earlier ones can be reached now
    const {scrollTop} = lines();
    for (let turn = 401; turn <= 700; turn++) {
      write(turn, `line ${turn}`);
      show(turn);
    }
    expect([lines().scrollTop, lineAtTop()]).toEqual([scrollTop, '351|line 351']);
    scrollTo(391 * LINE);
    show(701);
    expect(rows().at(-1)).toBe('700|line 700');
    expect(rows().length).toBe(NEWEST_LINES);
  });

  it('WEB-017: Positive: the newest line is still followed when the list gets lower, as when another console is opened', () => {
    consoles.toggle(1, 'Corners');
    measure();
    for (let turn = 1; turn <= 50; turn++) write(turn, `line ${turn}`);
    show(50);
    // The list is halved. Its end is now further down, and some browsers tell of that as a scroll, which nobody made.
    const endBefore = lines().scrollHeight - visibleLines * LINE;
    visibleLines = 5;
    browserScrollsTo(endBefore - 0.5);
    browserScrollsTo(endBefore - 3 * LINE); // and a moment later of a place it had on the way, as WebKit does
    for (let turn = 51; turn <= 60; turn++) {
      write(turn, `line ${turn}`);
      show(turn);
    }
    expect(rows().at(-1)).toBe('60|line 60');
  });

  it('WEB-017: Negative: a viewer who scrolls up in a list that has got lower is still left to read', () => {
    consoles.toggle(1, 'Corners');
    measure();
    for (let turn = 1; turn <= 400; turn++) write(turn, `line ${turn}`);
    show(400);
    visibleLines = 5;
    browserScrollsTo(lines().scrollHeight - 10 * LINE - 0.5); // the list got lower
    scrollTo(100 * LINE); // and then the viewer scrolls up
    for (let turn = 401; turn <= 410; turn++) {
      write(turn, `line ${turn}`);
      show(turn);
    }
    expect(lineAtTop()).toBe('351|line 351');
    expect(rows().at(-1)).toBe('400|line 400');
  });

  it('WEB-017: Positive: the newest line is still followed when the browser tells of an earlier place without a new height', () => {
    consoles.toggle(1, 'Corners');
    measure();
    for (let turn = 1; turn <= 50; turn++) write(turn, `line ${turn}`);
    show(50);
    browserScrollsTo(lines().scrollHeight - 16 * LINE); // nobody touched the list
    for (let turn = 51; turn <= 60; turn++) {
      write(turn, `line ${turn}`);
      show(turn);
    }
    expect(rows().at(-1)).toBe('60|line 60');
  });

  it('WEB-017: Negative: a viewer who goes on scrolling in a way the page is not told about is left to read', () => {
    consoles.toggle(1, 'Corners');
    measure();
    for (let turn = 1; turn <= 400; turn++) write(turn, `line ${turn}`);
    show(400);
    // As with a scroll bar that tells the page nothing: only the scrolls come, one after the other.
    for (const top of [100, 80, 60, 40]) browserScrollsTo(top * LINE);
    for (let turn = 401; turn <= 410; turn++) {
      write(turn, `line ${turn}`);
      show(turn);
    }
    expect(rows().at(-1)).toBe('400|line 400');
    expect(lines().scrollTop).toBe(40 * LINE);
  });

  it('WEB-017: Positive: the Home key leads to the first line', () => {
    consoles.toggle(1, 'Corners');
    measure();
    for (let turn = 1; turn <= 400; turn++) write(turn, `line ${turn}`);
    show(400);
    lines().dispatchEvent(new KeyboardEvent('keydown', {key: 'Home'}));
    expect(rows()[0]).toBe('|Round 1');
  });

  it('WEB-017: Positive: text that the viewer marks does not move', () => {
    write(1, 'mark me');
    consoles.toggle(1, 'Corners');
    show(1);
    getSelection()!.selectAllChildren(lines().children[1]!);
    write(2, 'later');
    show(2);
    expect(rows()).toEqual(['|Round 1', '1|mark me']);
    getSelection()!.removeAllRanges();
    show(2);
    expect(rows().at(-1)).toBe('2|later');
  });

  it('WEB-017: Negative: a bot that writes without end does not fill the page', () => {
    write(1, '\n'.repeat(90_000));
    consoles.toggle(1, 'Corners');
    measure();
    show(1);
    expect(rows().length).toBe(NEWEST_LINES);
    scrollTo(0);
    expect(rows().length).toBe(MAX_LINES);
  });

  it('WEB-018: Positive: the text is that of the moment shown, also after a jump in either direction', () => {
    for (let turn = 1; turn <= 300; turn++) write(turn, turn % 10 ? '' : `line ${turn}`);
    consoles.toggle(1, 'Corners');
    const until = (last: number) =>
      ['|Round 1', ...Array.from({length: Math.floor(last / 10)}, (_, index) => `${index * 10 + 10}|line ${index * 10 + 10}`)];
    for (const moment of [25, 24, 26, 300, 9, 10, 155, 154, 1, 299]) {
      show(moment);
      expect(rows(), `moment ${moment}`).toEqual(until(moment));
    }
    expect(place.querySelector('p')!.hidden).toBe(true);
    show(5);
    expect(place.querySelector('p')!.hidden).toBe(false);
  });

  it('WEB-018: Positive: cleared text stays away until the viewer goes back before it', () => {
    for (let turn = 1; turn <= 30; turn++) write(turn, `line ${turn}`);
    consoles.toggle(1, 'Corners');
    show(20);
    press('Clear');
    show(22);
    expect(rows()).toEqual(['21|line 21', '22|line 22']);
    show(21);
    expect(rows()).toEqual(['21|line 21']);
    show(3);
    expect(rows()).toEqual(['|Round 1', '1|line 1', '2|line 2', '3|line 3']);
    show(21);
    expect(rows().length).toBe(22);
  });

  it('WEB-018: Positive: cleared text is back when the viewer has gone back before it on another tab', () => {
    for (let turn = 1; turn <= 30; turn++) play(turn, {botStates: [bot(1, {stdOut: `line ${turn}`}), bot(2)]});
    consoles.toggle(1, 'Corners');
    show(20);
    press('Clear');
    press('Events');
    show(5);
    show(25);
    press('Console');
    expect(rows().length).toBe(26);
  });

  it('WEB-018: Positive: earlier lines can be reached after going back while reading', () => {
    consoles.toggle(1, 'Corners');
    measure();
    for (let turn = 1; turn <= MAX_LINES + 1000; turn++) write(turn, `line ${turn}`);
    show(MAX_LINES + 1000);
    scrollTo(100 * LINE);
    show(1100);
    scrollTo(0);
    expect(rows()[1]).toBe('1|line 1');
  });

  it('WEB-018: Negative: a viewer who reads later text does not keep it after going back', () => {
    consoles.toggle(1, 'Corners');
    measure();
    for (let turn = 1; turn <= 400; turn++) write(turn, `line ${turn}`);
    show(400);
    scrollTo(100 * LINE);
    show(50);
    expect(rows().at(-1)).toBe('50|line 50');
  });
});

const names = new Map([[1, {name: 'Corners', version: '1.0'}], [2, {name: 'Walls', version: '2.0'}]]);

/** Plays a turn. Bot 1 is the one whose console is open. */
function play(moment: number, more: Partial<TickEvent> = {}) {
  const turn = tick(moment, more);
  ticks.set(moment, turn);
  texts.add(turn, moment, moment === 1);
  log.add(turn, moment, moment === 1, names);
}

const list = () => place.querySelectorAll('.lines')[1] as HTMLElement;
const eventRows = () => [...list().children].map(row =>
  row.matches('details') ? [...row.querySelector('summary')!.children].map(part => part.textContent).join('|') : row.textContent);
const openEvent = (index: number) => list().querySelectorAll('summary')[index]!.click();

describe('the events of a bot', () => {
  function measureEvents() {
    const element = list();
    const height = () => [...element.children].reduce((sum, row) => sum + ((row as HTMLDetailsElement).open ? 8 : 1), 0) * LINE;
    Object.defineProperties(element, {scrollHeight: {get: height}, clientHeight: {value: 10 * LINE}});
  }
  const scrollEvents = (top: number) => {
    list().scrollTop = top;
    list().dispatchEvent(new Event('scroll'));
  };

  it('WEB-020: Positive: each event is one line with its most important values, and a click shows all its fields', () => {
    consoles.toggle(1, 'Corners');
    play(1);
    play(2, {bulletStates: [bullet(5)], events: [scan(2, 1, 2), scan(2, 2, 1)]});
    show(2);
    press('Events');
    expect(eventRows()).toEqual(['Round 1', '2|ScannedBotEvent|2 (Walls 2.0) · energy 87.7 · x 10 · y 20.3']);
    expect(list().querySelector('dl')).toBeNull();
    openEvent(0);
    expect([...list().querySelectorAll('dl > div')].map(row => [...row.children].map(({textContent}) => textContent).join(': '))).toEqual([
      'scannedBotId: 2 (Walls 2.0)', 'energy: 87.65', 'x: 10', 'y: 20.25', 'direction: 30', 'speed: 4']);
    openEvent(0);
    expect(list().querySelector('details')!.open).toBe(false);
  });

  it('WEB-020: Positive: kinds of events can be hidden, and the one that comes every turn is hidden at first', () => {
    consoles.toggle(1, 'Corners');
    play(1, {events: [wall(1, 1), scan(1, 1, 2)]});
    show(1);
    press('Events');
    const kind = (name: string) => [...place.querySelectorAll<HTMLElement>('.kinds button')].find(({textContent}) => textContent === name)!;
    expect([...place.querySelectorAll('.kinds [aria-pressed=false]')].map(({textContent}) => textContent)).toEqual(['Every turn']);
    kind('Scans').click();
    expect(eventRows()).toEqual(['Round 1', '1|BotHitWallEvent|']);
    kind('Every turn').click();
    expect(eventRows()).toEqual(['Round 1', '1|TickEvent|round 1', '1|BotHitWallEvent|']);
    kind('Every turn').click();
    kind('Collisions').click();
    expect(eventRows()).toEqual(['Round 1']);
    const empty = list().previousElementSibling as HTMLElement;
    expect([empty.hidden, empty.textContent]).toEqual([false, 'No events of these kinds yet.']);
    press('Clear');
    kind('Scans').click();
    expect(eventRows()).toEqual([]);
  });

  it('WEB-020: Negative: a name from a recording does not become a part of the page', () => {
    names.set(2, {name: '<img src=x>', version: ''});
    consoles.toggle(1, 'Corners');
    play(1, {events: [scan(1, 1, 2)]});
    show(1);
    press('Events');
    openEvent(0);
    names.set(2, {name: 'Walls', version: '2.0'});
    expect(eventRows()[1]).toContain('2 (<img src=x>)');
    expect(place.querySelector('img')).toBeNull();
  });

  it('WEB-020: Positive: the events are copied with all their fields', async () => {
    const written: string[] = [];
    vi.stubGlobal('navigator', {clipboard: {writeText: async (text: string) => void written.push(text)}});
    const shot = Object.assign({type: 'BulletFiredEvent' as const, bullet: bullet(5)}, {turnNumber: 1});
    consoles.toggle(1, 'Corners');
    play(1, {events: [shot]});
    show(1);
    press('Events');
    press('Copy');
    await vi.waitFor(() => expect(written).toEqual([
      'Round 1\n1 BulletFiredEvent\n  bullet: \n    bulletId: 5\n    power: 1\n    x: 300\n    y: 300\n    direction: 0\n    color: not set\n']));
    vi.unstubAllGlobals();
  });

  it('WEB-021: Positive: an opened event stays open and in place until the viewer goes to the end', async () => {
    consoles.toggle(1, 'Corners');
    for (let turn = 1; turn <= 300; turn++) play(turn, {events: [wall(turn, 1)]});
    show(200);
    press('Events');
    measureEvents();
    expect(eventRows().length).toBe(NEWEST_LINES);
    scrollEvents(1e6);
    openEvent(NEWEST_LINES - 1);
    await new Promise(resolve => setTimeout(resolve)); // the page is told a little later that it was opened
    const {scrollTop} = list();
    show(250);
    expect([eventRows().at(-1), list().scrollTop]).toEqual(['200|BotHitWallEvent|', scrollTop]);
    list().dispatchEvent(new KeyboardEvent('keydown', {key: 'End'}));
    show(251);
    expect(eventRows().at(-1)).toBe('251|BotHitWallEvent|');
    expect([...list().querySelectorAll('details')].filter(({open}) => open).length).toBe(1);
  });

  it('WEB-021: Negative: the list does not move on when one of two opened events is closed', async () => {
    consoles.toggle(1, 'Corners');
    for (let turn = 1; turn <= 100; turn++) play(turn, {events: [wall(turn, 1)]});
    show(50);
    press('Events');
    measureEvents();
    openEvent(48);
    openEvent(49);
    await new Promise(resolve => setTimeout(resolve));
    openEvent(49);
    await new Promise(resolve => setTimeout(resolve)); // the page is told that it was closed before the browser scrolls
    scrollEvents(list().scrollHeight - 10 * LINE); // where the browser moves it to
    await new Promise(resolve => setTimeout(resolve));
    show(100);
    expect(eventRows().at(-1)).toBe('50|BotHitWallEvent|');
    scrollEvents(1e6);
    show(100);
    expect(eventRows().at(-1)).toBe('100|BotHitWallEvent|');
  });

  it('WEB-021: Positive: an opened event stays open when the viewer steps back', async () => {
    consoles.toggle(1, 'Corners');
    for (let turn = 1; turn <= 20; turn++) play(turn, {events: [wall(turn, 1)]});
    show(20);
    press('Events');
    openEvent(4);
    await new Promise(resolve => setTimeout(resolve));
    show(19);
    show(6);
    expect(eventRows().at(-1)).toBe('6|BotHitWallEvent|');
    expect(list().querySelector('details[open] .at')!.textContent).toBe('5');
    show(4);
    show(8);
    expect(list().querySelector('details[open]')).toBeNull();
    expect(eventRows().length).toBe(9);
  });

  it('WEB-021: Positive: the events are those until the moment shown, also after a jump in either direction', () => {
    consoles.toggle(1, 'Corners');
    for (let turn = 1; turn <= 400; turn++) play(turn, {events: turn % 10 ? [] : [wall(turn, 1)]});
    show(1);
    press('Events');
    for (const moment of [25, 24, 400, 9, 10, 155, 154, 1, 399]) {
      show(moment);
      expect(eventRows(), `moment ${moment}`).toEqual(['Round 1',
        ...Array.from({length: Math.floor(moment / 10)}, (_, index) => `${index * 10 + 10}|BotHitWallEvent|`)]);
    }
  });

  it('WEB-021: Positive: a tab is up to date when it is chosen, and the other keeps its place', () => {
    consoles.toggle(1, 'Corners');
    measure();
    for (let turn = 1; turn <= 400; turn++) play(turn, {botStates: [bot(1, {stdOut: `line ${turn}`}), bot(2)], events: [wall(turn, 1)]});
    show(300);
    scrollTo(100 * LINE);
    const {scrollTop} = lines();
    press('Events');
    show(400);
    expect(eventRows().at(-1)).toBe('400|BotHitWallEvent|');
    lines().scrollTop = 0; // a hidden list loses its place
    lines().dispatchEvent(new Event('scroll'));
    press('Console');
    expect([lines().scrollTop, rows().at(-1)]).toEqual([scrollTop, '300|line 300']);
  });
});

describe('the properties of a bot', () => {
  const property = (name: string) => [...place.querySelectorAll('tr')].find(row => row.firstElementChild!.textContent === name)!.lastElementChild!;

  it('WEB-022: Positive: they are those of the moment shown, and the last ones when the bot is destroyed', () => {
    consoles.toggle(1, 'Corners');
    play(1, {botStates: [bot(1, {energy: 90, bodyColor: '#FF0000', stdOut: '\x1b[31mhi'}), bot(2)]});
    play(2, {botStates: [bot(1, {energy: 80.5}), bot(2)]});
    play(3, {botStates: [bot(2)], events: [killed(1, 3)]});
    show(1);
    press('Properties');
    const values = () => ['turn', 'energy', 'body color', 'standard output'].map(name => property(name).textContent);
    expect(values()).toEqual(['1', '90', '#FF0000', 'hi']);
    expect(property('body color').querySelector('i')!.style.background).toBe('rgb(255, 0, 0)');
    const destroyed = place.querySelector<HTMLElement>('.properties p')!;
    expect(destroyed.hidden).toBe(true);
    show(3);
    expect(values()).toEqual(['2', '80.5', 'not set', 'not set']);
    expect([destroyed.hidden, destroyed.textContent]).toEqual([false, 'The bot was destroyed']);
    show(1);
    expect(values()).toEqual(['1', '90', '#FF0000', 'hi']);
    expect([...place.querySelectorAll<HTMLElement>('.row + .row > button')].map(({hidden}) => hidden)).toEqual([true, true]);
  });

  it('WEB-022: Negative: something from a recording that is not a color is only shown as text', () => {
    consoles.toggle(1, 'Corners');
    play(1, {botStates: [bot(1, {bodyColor: 'url(//example.com/x)', gunColor: '<img src=x>'})]});
    show(1);
    press('Properties');
    expect([property('body color').innerHTML, property('gun color').innerHTML]).toEqual(['url(//example.com/x)', '&lt;img src=x&gt;']);
  });
});
