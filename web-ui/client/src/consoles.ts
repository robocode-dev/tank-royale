import {type BotColors, DEFAULT_COLORS} from './battle.js';
import type {BotText, BotTexts, Note} from './bot-texts.js';
import {tankIcon} from './tank-icon.js';
import {type StyledText, type TerminalColor, terminalLines} from './terminal-text.js';
import {format, type TextKey} from './texts.js';

export const MAX_CHARACTERS = 100_000;
/** Many short lines cost more to show than few long ones. */
export const MAX_LINES = 5000;
/** Only the newest lines are on the page until the viewer wants to read the others, or a long text would slow the battle down. */
export const NEWEST_LINES = 150;
const MAX_OPEN = 3;
const MILLIS_BETWEEN = 100;
/** Someone who is this close to the end is reading the newest line. */
const PIXELS_FROM_END = 12;

type Texts = Record<TextKey, string>;

interface Line {
  /** The turn, on the first line of what is written in it. */
  turn?: number;
  kind: Note['kind'];
  parts: StyledText[];
}

/** The console of one bot. */
class Console {
  readonly element = document.createElement('section');
  text?: BotText;
  private readonly output = document.createElement('div');
  private readonly empty = document.createElement('p');
  private readonly icon: SVGElement;
  /** The moment of the battle, and the moment of the newest line. It is earlier while the viewer reads. */
  private moment = -1;
  private shownUntil = -1;
  /** The last moment the viewer has cleared. */
  private clearedUntil = -1;
  private colors?: BotColors;
  /** The viewer has scrolled up, so nothing moves. */
  private isReading = false;
  private hasAllLines = false;

  constructor(private readonly texts: Texts, name: string, onClose: () => void, onCopied: () => void) {
    this.element.className = 'console';
    this.element.setAttribute('aria-label', format(texts.consoleOf, name));
    this.element.innerHTML = '<div class="row"><svg viewBox="-19 -19 45 38" aria-hidden="true"></svg><h2></h2></div>';
    this.icon = this.element.querySelector('svg')!;
    this.element.querySelector('h2')!.textContent = name;
    const button = (key: TextKey, action: () => void) => {
      const element = document.createElement('button');
      element.textContent = texts[key];
      element.addEventListener('click', action);
      this.element.firstElementChild!.append(element);
    };
    button('copy', () => void copy(this.copied()).then(onCopied));
    button('clear', () => this.clear());
    button('close', onClose);
    this.output.className = 'lines';
    this.output.tabIndex = 0;
    this.output.addEventListener('scroll', () => {
      const {scrollHeight, scrollTop, clientHeight} = this.output;
      const isAtEnd = scrollHeight - scrollTop - clientHeight < PIXELS_FROM_END;
      if (!isAtEnd) this.showAllLines();
      this.isReading = !isAtEnd;
    });
    // The first line is among those that are not on the page yet.
    this.output.addEventListener('keydown', ({key}) => {
      if (key === 'Home') this.showAllLines();
    });
    this.output.addEventListener('pointerdown', ({target, offsetX}) => {
      if (target === this.output && offsetX >= this.output.clientWidth) this.showAllLines(); // the scroll bar
    });
    this.empty.className = 'muted';
    this.empty.textContent = texts.consoleEmpty;
    this.element.append(this.empty, this.output);
  }

  /** Shows what the bot had written at a moment, which can be earlier than the one shown. */
  show(text: BotText, moment: number, colors: BotColors) {
    if (this.colors !== colors) {
      this.colors = colors;
      this.icon.innerHTML = tankIcon(colors);
    }
    if (this.text !== text) {
      this.text = text;
      this.clearedUntil = -1;
      this.remove();
    }
    this.moment = moment;
    if (moment < this.clearedUntil) this.clearedUntil = -1;
    if (moment < this.shownUntil) {
      // Back in a recording. What comes later is not known yet.
      if (text.countUntil(moment) === text.countUntil(this.shownUntil)) this.shownUntil = moment;
      else this.remove();
    }
    if (moment === this.shownUntil || this.isReading || this.hasMarkedText()) return;
    const added = this.linesBetween(this.shownUntil, moment, NEWEST_LINES);
    this.shownUntil = moment;
    if (added.length) this.add(added);
    this.empty.hidden = this.clearedUntil >= 0 || text.hasWritten(moment);
  }

  /** What would move if new lines came. */
  private hasMarkedText() {
    const selection = getSelection();
    return selection !== null && !selection.isCollapsed && this.output.contains(selection.anchorNode);
  }

  /** The lines after one moment and until another, or only the last of them if there are too many. */
  private linesBetween(after: number, until: number, maxLines: number): Line[] {
    const {notes} = this.text!;
    const start = this.text!.countUntil(Math.max(after, this.clearedUntil));
    const lines: Line[][] = [];
    let [count, characters] = [0, 0];
    for (let index = this.text!.countUntil(until) - 1; index >= start && count < maxLines && characters < MAX_CHARACTERS; index--) {
      const ofNote = this.linesOf(notes[index]!);
      lines.push(ofNote);
      count += ofNote.length;
      characters += notes[index]!.text.length;
    }
    return lines.reverse().flat().slice(-maxLines);
  }

  private linesOf({kind, text, turn, round}: Note): Line[] {
    const message = {
      round: () => format(this.texts.consoleRound, round), begin: () => format(this.texts.consoleBegins, round, turn),
      destroyed: () => this.texts.consoleDestroyed, output: undefined, error: undefined,
    }[kind];
    const lines = message ? [[{text: message()}]] : terminalLines(text);
    return lines.map((parts, index) =>
      ({kind, parts, turn: index || kind === 'round' || kind === 'begin' ? undefined : turn}));
  }

  /** Adds lines at the end. */
  private add(added: Line[]) {
    const {output} = this;
    const excess = output.childElementCount + added.length - NEWEST_LINES;
    if (excess >= output.childElementCount) output.replaceChildren();
    else for (let count = 0; count < excess; count++) output.firstChild!.remove();
    this.hasAllLines = false;
    output.append(...added.map(elementOf));
    output.scrollTop = output.scrollHeight;
  }

  /** Puts the earlier lines on the page too, without moving those that are there. */
  private showAllLines() {
    if (this.hasAllLines || !this.text) return;
    this.hasAllLines = true;
    const {output} = this;
    const lines = this.linesBetween(-1, this.shownUntil, MAX_LINES);
    const earlier = lines.slice(0, Math.max(0, lines.length - output.childElementCount));
    const {scrollHeight, scrollTop} = output;
    output.prepend(...earlier.map(elementOf));
    output.scrollTop = scrollTop + output.scrollHeight - scrollHeight;
  }

  /** Takes everything away, so that it can be shown again from the beginning. */
  private remove() {
    this.shownUntil = -1;
    this.output.replaceChildren();
    this.isReading = this.hasAllLines = false;
  }

  private clear() {
    this.remove();
    this.shownUntil = this.clearedUntil = this.moment;
    this.empty.hidden = true;
  }

  private copied() {
    if (!this.text) return '';
    return this.linesBetween(-1, this.moment, MAX_LINES).map(({turn, parts}) =>
      `${turn === undefined ? '' : `${turn} `}${parts.map(({text}) => text).join('')}\n`).join('');
  }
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
    const console = new Console(this.texts, name, () => this.close(id), () => this.notify(this.texts.copied));
    this.open.set(id, console);
    this.place.append(console.element);
    this.place.hidden = false;
    this.shownAt = -Infinity;
  }

  /** Brings the consoles up to a moment. That is seen as at once ten times a second, and costs less than with every picture. */
  show(texts: BotTexts, moment: number, colors: ReadonlyMap<number, BotColors>, now: number) {
    if (now - this.shownAt < MILLIS_BETWEEN) return;
    this.shownAt = now;
    for (const [id, console] of this.open) {
      const text = texts.of(id);
      // Another battle can have other bots.
      if (!text || console.text && console.text.name !== text.name) this.close(id);
      else console.show(text, moment, colors.get(id) ?? DEFAULT_COLORS);
    }
  }

  private close(id: number) {
    this.open.get(id)?.element.remove();
    this.open.delete(id);
    this.place.hidden = !this.open.size;
  }
}
