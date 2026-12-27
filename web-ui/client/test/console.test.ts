// @vitest-environment jsdom
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {BotTexts} from '../src/bot-texts.js';
import {Consoles, MAX_CHARACTERS, MAX_LINES, NEWEST_LINES} from '../src/consoles.js';
import {LANGUAGES} from '../src/texts.js';
import {bot, killed, tick} from './server.js';

const LINE = 20;
let place: HTMLElement;
let consoles: Consoles;
let texts: BotTexts;
let messages: string[];
let now = 0;

const show = (moment: number, from = texts) => consoles.show(from, moment, new Map(), now += 1000);
const lines = (index = 0) => place.querySelectorAll('.lines')[index] as HTMLElement;
const rows = (index = 0) => [...lines(index).children].map(row => [...row.children].map(part => part.textContent).join('|'));
const press = (text: string, index = 0) =>
  [...place.children[index]!.querySelectorAll('button')].find(button => button.textContent === text)!.click();
const write = (moment: number, stdOut: string) => texts.add(tick(moment, {botStates: [bot(1, {stdOut}), bot(2)]}), moment, moment === 1);

/** The simulated page has no heights, so every line is 20 pixels high here, and ten of them can be seen. */
function measure() {
  const element = lines();
  Object.defineProperties(element, {
    scrollHeight: {get: () => element.childElementCount * LINE}, clientHeight: {value: 10 * LINE}, clientWidth: {value: 300},
  });
  return element;
}

function scrollTo(top: number) {
  lines().scrollTop = top;
  lines().dispatchEvent(new Event('scroll'));
}
const lineAtTop = () => rows()[Math.floor(lines().scrollTop / LINE)];

beforeEach(() => {
  document.body.innerHTML = '<aside hidden></aside>';
  place = document.querySelector('aside')!;
  messages = [];
  texts = new BotTexts(MAX_CHARACTERS);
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
