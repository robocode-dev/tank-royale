import {type BotColors, DEFAULT_COLORS} from './battle.js';
import type {BattleLog, LogEntry} from './battle-log.js';
import {type BotEvent, type Field, type Group, GROUPS, PROPERTY_NAMES, propertyValues} from './bot-events.js';
import type {BotText, BotTexts, Note} from './bot-texts.js';
import {Listing, type Row, type RowSource} from './listing.js';
import {tankIcon} from './tank-icon.js';
import {type StyledText, type TerminalColor, terminalLines} from './terminal-text.js';
import {format, type TextKey} from './texts.js';

export const MAX_CHARACTERS = 100_000;
const MAX_OPEN = 3;
const MILLIS_BETWEEN = 100;

type Texts = Record<TextKey, string>;
type Tab = 'output' | 'properties' | 'events';

const TABS: [Tab, TextKey][] = [['output', 'tabConsole'], ['properties', 'tabProperties'], ['events', 'tabEvents']];
const GROUP_TEXTS: Record<Group, TextKey> = {
  scans: 'eventsScans', bullets: 'eventsBullets', collisions: 'eventsCollisions', deaths: 'eventsDeaths', turns: 'eventsTurns',
};

/** What the bots in the battle on the page have written and met. */
export interface BattleRecord {
  texts: BotTexts;
  log: BattleLog;
}

function createButton(text: string, action: () => void) {
  const element = document.createElement('button');
  element.textContent = text;
  element.addEventListener('click', action);
  return element;
}

/** The console of one bot. */
class Console {
  readonly element = document.createElement('section');
  text?: BotText;
  private readonly icon: SVGElement;
  private colors?: BotColors;
  private tab: Tab = 'output';
  private readonly tabs = new Map<Tab, HTMLButtonElement>();
  private readonly output: Listing;
  private readonly events: Listing;
  private readonly properties: Properties;
  /** The kinds of events the viewer wants to see. Something that comes every turn would hide the others. */
  private readonly groups = new Set<Group>(GROUPS.filter(group => group !== 'turns'));
  private readonly choices = document.createElement('div');
  private readonly listButtons: HTMLButtonElement[];
  private record?: BattleRecord;
  private moment = -1;

  constructor(private readonly texts: Texts, private readonly id: number, name: string, onClose: () => void, onCopied: () => void) {
    this.output = new Listing(texts.consoleEmpty);
    this.events = new Listing(texts.eventsEmpty);
    this.properties = new Properties(texts);
    this.element.className = 'console';
    this.element.setAttribute('aria-label', format(texts.consoleOf, name));
    this.element.innerHTML = '<div class="row"><svg viewBox="-19 -19 45 38" aria-hidden="true"></svg><h2></h2></div><div class="row"></div>';
    this.icon = this.element.querySelector('svg')!;
    this.element.querySelector('h2')!.textContent = name;
    const [title, controls] = this.element.children;
    title!.append(createButton(texts.close, onClose));

    const tabs = document.createElement('div');
    tabs.className = 'tabs';
    for (const [tab, key] of TABS) {
      const button = createButton(texts[key], () => this.choose(tab));
      this.tabs.set(tab, button);
      tabs.append(button);
    }
    this.listButtons = [
      createButton(texts.copy, () => void copy(this.list.copied()).then(onCopied)),
      createButton(texts.clear, () => this.list.clear()),
    ];
    controls!.append(tabs, ...this.listButtons);

    this.choices.className = 'kinds';
    this.choices.setAttribute('role', 'group');
    this.choices.setAttribute('aria-label', texts.eventsShown);
    this.choices.append(...GROUPS.map(group => {
      const button = createButton(texts[GROUP_TEXTS[group]], () => {
        if (!this.groups.delete(group)) this.groups.add(group);
        button.setAttribute('aria-pressed', String(this.groups.has(group)));
        this.showEvents(true);
      });
      button.setAttribute('aria-pressed', String(this.groups.has(group)));
      return button;
    }));
    this.element.append(this.choices, this.output.element, this.properties.element, this.events.element);
    this.choose('output');
  }

  /** Shows what the bot had written and met at a moment, which can be earlier than the one shown. */
  show(record: BattleRecord, text: BotText, moment: number, colors: BotColors) {
    if (this.colors !== colors) {
      this.colors = colors;
      this.icon.innerHTML = tankIcon(colors);
    }
    this.moment = moment;
    if (this.text !== text || this.record?.log !== record.log) {
      this.text = text;
      this.record = record;
      this.output.setSource(new WrittenRows(text, this.texts), false);
      this.showEvents(false);
    }
    this.update();
  }

  /** The list on the chosen tab. */
  private get list() {
    return this.tab === 'events' ? this.events : this.output;
  }

  private choose(tab: Tab) {
    this.tab = tab;
    this.tabs.forEach((button, key) => button.setAttribute('aria-pressed', String(key === tab)));
    this.output.isVisible = tab === 'output';
    this.events.isVisible = tab === 'events';
    this.choices.hidden = tab !== 'events';
    this.properties.element.hidden = tab !== 'properties';
    this.listButtons.forEach(button => button.hidden = tab === 'properties');
    this.update();
  }

  private showEvents(isSameBattle: boolean) {
    if (!this.record) return;
    this.events.setSource(new EventRows(this.record.log, this.id, this.groups, this.texts), isSameBattle);
    this.update();
  }

  /** Only what the viewer can see is brought up to date. */
  private update() {
    if (!this.record) return;
    for (const list of [this.output, this.events]) if (list.element.hidden) list.pass(this.moment);
    if (this.tab === 'properties') this.properties.show(this.record.log, this.id, this.moment);
    else this.list.show(this.moment);
  }
}

/** What the bot has written, with a row for each line. */
class WrittenRows implements RowSource {
  constructor(private readonly text: BotText, private readonly texts: Texts) {}

  rows(after: number, until: number, max: number): Row[] {
    const {notes} = this.text;
    const start = this.text.countUntil(after);
    const lines: Line[][] = [];
    let [count, characters] = [0, 0];
    for (let index = this.text.countUntil(until) - 1; index >= start && count < max && characters < MAX_CHARACTERS; index--) {
      const ofNote = this.linesOf(notes[index]!);
      lines.push(ofNote);
      count += ofNote.length;
      characters += notes[index]!.text.length;
    }
    return lines.reverse().flat().slice(-max).map(line => ({
      moment: line.moment,
      text: `${line.turn === undefined ? '' : `${line.turn} `}${line.parts.map(({text}) => text).join('')}`,
      createElement: () => elementOf(line),
    }));
  }

  hasAny(until: number) {
    return this.text.hasWritten(until);
  }

  private linesOf({kind, text, turn, round, moment}: Note): Line[] {
    const message = {
      round: () => format(this.texts.consoleRound, round), begin: () => format(this.texts.consoleBegins, round, turn),
      destroyed: () => this.texts.consoleDestroyed, output: undefined, error: undefined,
    }[kind];
    const lines = message ? [[{text: message()}]] : terminalLines(text);
    return lines.map((parts, index) =>
      ({moment, kind, parts, turn: index || kind === 'round' || kind === 'begin' ? undefined : turn}));
  }
}

interface Line {
  moment: number;
  /** The turn, on the first line of what is written in it. */
  turn?: number;
  kind: Note['kind'];
  parts: StyledText[];
}

const colorOf = (color: TerminalColor) => typeof color === 'number' ? `var(--terminal-${color})` : color;

function elementOf({turn, kind, parts}: Line) {
  const element = document.createElement('div');
  element.className = kind;
  const number = document.createElement('span');
  number.className = 'at';
  if (turn !== undefined) number.textContent = String(turn);
  const line = document.createElement('span');
  for (const {text, color, background, isBold, isItalic, isUnderlined} of parts) {
    const isPlain = color === undefined && background === undefined && !isBold && !isItalic && !isUnderlined;
    if (isPlain) {
      line.append(text);
      continue;
    }
    const part = document.createElement('span');
    part.textContent = text;
    if (color !== undefined) part.style.color = colorOf(color);
    if (background !== undefined) part.style.background = colorOf(background);
    if (isBold) part.style.fontWeight = 'bold';
    if (isItalic) part.style.fontStyle = 'italic';
    if (isUnderlined) part.style.textDecoration = 'underline';
    line.append(part);
  }
  element.append(number, line);
  return element;
}

/** The events of the bot, with a row for each. */
class EventRows implements RowSource {
  constructor(private readonly log: BattleLog, private readonly id: number, private readonly groups: ReadonlySet<Group>,
    private readonly texts: Texts) {}

  rows(after: number, until: number, max: number): Row[] {
    return this.log.events(this.id, after, until, this.groups, max).map(entry => this.rowOf(entry));
  }

  hasAny(until: number) {
    return this.log.hasEvents(this.id, until, this.groups);
  }

  private rowOf({moment, round, event}: LogEntry): Row {
    if (!event) {
      const text = format(this.texts.consoleRound, round);
      return {moment, text, createElement: () => elementOf({moment, kind: 'round', parts: [{text}]})};
    }
    const textOf = (fields: Field[], indention: string): string => fields.map(({name, value}) =>
      `\n${indention}${name}: ${Array.isArray(value) ? textOf(value, `${indention}  `) : value ?? this.texts.notSet}`).join('');
    return {moment, text: `${event.turn} ${event.name}${textOf(event.fields, '  ')}`, createElement: () => this.elementOf(event)};
  }

  private elementOf({turn, name, group, summary, fields}: BotEvent) {
    const element = document.createElement('details');
    element.className = `event ${group}`;
    element.innerHTML = '<summary><span class="at"></span><b></b><span></span></summary>';
    [String(turn), name, summary].forEach((text, index) => {
      element.firstElementChild!.children[index]!.textContent = text;
    });
    // Most events are never opened.
    element.firstElementChild!.addEventListener('click', () => {
      if (element.childElementCount === 1) element.append(this.fieldsOf(fields));
    });
    return element;
  }

  private fieldsOf(fields: Field[]) {
    const list = document.createElement('dl');
    for (const {name, value} of fields) {
      const row = document.createElement('div');
      const term = document.createElement('dt');
      term.textContent = name;
      const description = document.createElement('dd');
      if (Array.isArray(value)) description.append(this.fieldsOf(value));
      else showValue(description, value, this.texts);
      row.append(term, description);
      list.append(row);
    }
    return list;
  }
}

/** Shows a value, and beside a color what it looks like. */
function showValue(element: HTMLElement, value: string | null, texts: Texts) {
  element.classList.toggle('muted', value === null);
  element.textContent = value ?? texts.notSet;
  if (!value || !/^#([\da-f]{3,4}|[\da-f]{6}|[\da-f]{8})$/i.test(value)) return;
  const sample = document.createElement('i');
  sample.className = 'sample';
  sample.style.background = value;
  element.prepend(sample);
}

/** The values of the bot in one turn. */
class Properties {
  readonly element = document.createElement('div');
  private readonly destroyed = document.createElement('p');
  private readonly cells: HTMLElement[];
  private shown: (string | null | undefined)[] = [];

  constructor(private readonly texts: Texts) {
    this.element.className = 'properties';
    this.element.tabIndex = 0;
    this.destroyed.textContent = texts.consoleDestroyed;
    this.destroyed.hidden = true;
    const table = document.createElement('table');
    this.cells = PROPERTY_NAMES.map(name => {
      const row = table.insertRow();
      const heading = document.createElement('th');
      heading.scope = 'row';
      heading.textContent = name;
      row.append(heading);
      return row.insertCell();
    });
    this.element.append(this.destroyed, table);
  }

  show(log: BattleLog, id: number, moment: number) {
    const found = log.state(id, moment);
    this.destroyed.hidden = !found?.isDestroyed;
    const values = found ? propertyValues(found.tick, found.state) : [];
    this.cells.forEach((cell, index) => {
      const value = values[index] ?? null;
      if (value === this.shown[index]) return;
      this.shown[index] = value;
      // What the bot has written can hold codes for colors.
      showValue(cell, value && terminalLines(value).map(line => line.map(({text}) => text).join('')).join('\n'), this.texts);
    });
  }
}

async function copy(text: string) {
  try {
    await navigator.clipboard.writeText(text);
  } catch {
    // Some browsers allow that only on encrypted pages.
    const field = document.createElement('textarea');
    field.value = text;
    document.body.append(field);
    field.select();
    document.execCommand('copy');
    field.remove();
  }
}

/** The consoles that are open. */
export class Consoles {
  private readonly open = new Map<number, Console>();
  private shownAt = -Infinity;

  constructor(private readonly place: HTMLElement, private readonly texts: Texts, private readonly notify: (message: string) => void) {}

  isOpen(id: number) {
    return this.open.has(id);
  }

  /** Opens the console of a bot, or closes it if it is open. */
  toggle(id: number, name: string) {
    if (this.open.has(id)) return this.close(id);
    if (this.open.size === MAX_OPEN) {
      const [oldest, console] = this.open.entries().next().value!;
      this.close(oldest);
      this.notify(format(this.texts.consoleReplaced, console.text?.name ?? ''));
    }
    const console = new Console(this.texts, id, name, () => this.close(id), () => this.notify(this.texts.copied));
    this.open.set(id, console);
    this.place.append(console.element);
    this.place.hidden = false;
    this.shownAt = -Infinity;
  }

  /** Brings the consoles up to a moment. That is seen as at once ten times a second, and costs less than with every picture. */
  show(record: BattleRecord, moment: number, colors: ReadonlyMap<number, BotColors>, now: number) {
    if (now - this.shownAt < MILLIS_BETWEEN) return;
    this.shownAt = now;
    for (const [id, console] of this.open) {
      const text = record.texts.of(id);
      // Another battle can have other bots.
      if (!text || console.text && console.text.name !== text.name) this.close(id);
      else console.show(record, text, moment, colors.get(id) ?? DEFAULT_COLORS);
    }
  }

  private close(id: number) {
    this.open.get(id)?.element.remove();
    this.open.delete(id);
    this.place.hidden = !this.open.size;
  }
}
