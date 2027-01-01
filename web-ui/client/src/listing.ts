/** Something with one place in the list. */
export interface Row {
  /** When it is shown. A later moment has a higher number. */
  moment: number;
  /** What is copied. */
  text: string;
  createElement(): HTMLElement;
}

/** Where the rows come from. */
export interface RowSource {
  /** The rows after one moment and until another, or only the last of them if there are too many. */
  rows(after: number, until: number, max: number): Row[];
  /** There is something to show at a moment, other than the round it belongs to. */
  hasAny(until: number): boolean;
}

/** Many rows cost more to show than few, however little there is in them. */
export const MAX_LINES = 5000;
/** Only the newest rows are on the page until the viewer wants to read the others, or a long list would slow the battle down. */
export const NEWEST_LINES = 150;
/** Someone who is this close to the end is reading the newest row. */
const PIXELS_FROM_END = 12;
/** A scroll this long after the viewer touched the list is the viewer's own. */
const TOUCH_MILLIS = 1500;
/** Scrolls that nobody seems to have made, and that come this close after each other, are a viewer who goes on scrolling. */
const INSISTING_MILLIS = 400;

/** A list that grows while the battle goes on, and holds still while the viewer reads. A row can be a `details` element. */
export class Listing {
  readonly element = document.createElement('div');
  private readonly output = document.createElement('div');
  private readonly empty = document.createElement('p');
  private source?: RowSource;
  /** The rows on the page. */
  private readonly shown: {moment: number; element: HTMLElement}[] = [];
  /** The moment of the battle, and the moment of the newest row. It is earlier while the viewer reads. */
  private moment = -1;
  private shownUntil = -1;
  /** The last moment the viewer has cleared. */
  private clearedUntil = -1;
  /** The viewer has scrolled up or opened a row, so nothing moves. */
  private isReading = false;
  private hasAllLines = false;
  /** Where the page itself has scrolled to. */
  private scrolledTo = -1;
  /** How high the rows were before the viewer opened or closed one. */
  private heightBefore = 0;
  /** How high the list itself was when it was last scrolled to a place. */
  private heightWhenScrolled = 0;
  /** When the viewer last touched the list, in milliseconds. */
  private touchedAt = -Infinity;
  /** The scrolls away from the end that nobody seems to have made, and when the last one came. */
  private unexplained = 0;
  private unexplainedAt = -Infinity;

  constructor(emptyText: string) {
    this.element.className = 'listing';
    this.output.className = 'lines';
    this.output.tabIndex = 0;
    this.output.addEventListener('scroll', () => this.onScroll());
    const touched = () => {
      this.touchedAt = performance.now();
    };
    for (const kind of ['wheel', 'keydown', 'pointerdown', 'touchstart']) this.output.addEventListener(kind, touched, {passive: true, capture: true});
    this.output.addEventListener('wheel', ({deltaY}) => {
      if (deltaY > 0 && this.isAtEnd()) this.isReading = false; // it cannot scroll further
    }, {passive: true});
    this.output.addEventListener('keydown', ({key}) => {
      if (key === 'Home') this.showAllLines(); // the first row is among those that are not on the page yet
      if (key === 'End') {
        this.isReading = false;
        this.scrollTo(this.output.scrollHeight);
      }
    });
    this.output.addEventListener('pointerdown', ({target, offsetX}) => {
      if (target === this.output && offsetX >= this.output.clientWidth) this.showAllLines(); // the scroll bar
    });
    // It holds still from the click. The toggling is told later, and by then the row could have moved away.
    this.output.addEventListener('click', ({target}) => {
      if (!(target as Element).closest('summary')) return;
      this.isReading = true;
      this.heightBefore = this.output.scrollHeight;
    });
    this.output.addEventListener('toggle', ({target}) => this.onToggle(target as HTMLDetailsElement), {capture: true});
    // A list that follows the battle stays at its end when it gets another height. Some browsers tell of that as a scroll.
    if (typeof ResizeObserver !== 'undefined') new ResizeObserver(() => this.onResize()).observe(this.output);
    this.empty.className = 'muted';
    this.empty.textContent = emptyText;
    this.element.append(this.empty, this.output);
  }

  set isVisible(isVisible: boolean) {
    if (isVisible === !this.element.hidden) return;
    const {scrollTop} = this.output;
    if (!isVisible) this.scrolledTo = scrollTop;
    this.element.hidden = !isVisible;
    // A hidden list loses its place.
    if (isVisible) this.scrollTo(this.isReading ? this.scrolledTo : this.output.scrollHeight);
  }

  /** Tells a list that is hidden which moment is shown. */
  pass(moment: number) {
    this.moment = moment;
    if (moment >= this.clearedUntil) return;
    this.clearedUntil = -1;
    this.remove();
  }

  /** Begins again with other rows. What the viewer has cleared stays away if they are from the same battle. */
  setSource(source: RowSource, isSameBattle: boolean) {
    this.source = source;
    if (!isSameBattle) this.clearedUntil = -1;
    this.remove();
  }

  /** Shows what there was at a moment, which can be earlier than the one shown. */
  show(moment: number) {
    const {source} = this;
    if (!source) return;
    this.moment = moment;
    if (moment < this.clearedUntil) this.clearedUntil = -1;
    this.empty.hidden = this.clearedUntil >= 0 || source.hasAny(moment);
    if (moment < this.shownUntil) this.goBack(moment);
    if (moment === this.shownUntil || this.isReading || this.hasMarkedText()) return;
    const added = source.rows(Math.max(this.shownUntil, this.clearedUntil), moment, NEWEST_LINES);
    this.shownUntil = moment;
    if (added.length) this.add(added);
  }

  clear() {
    this.remove();
    this.shownUntil = this.clearedUntil = this.moment;
    this.empty.hidden = true;
  }

  /** The text of all rows, also of those that are not on the page. */
  copied() {
    return this.source?.rows(this.clearedUntil, this.moment, MAX_LINES).map(({text}) => `${text}\n`).join('') ?? '';
  }

  /** What would move if new rows came. */
  private hasMarkedText() {
    const selection = getSelection();
    return selection !== null && !selection.isCollapsed && this.output.contains(selection.anchorNode);
  }

  private isAtEnd() {
    const {scrollHeight, scrollTop, clientHeight} = this.output;
    return scrollHeight - scrollTop - clientHeight < PIXELS_FROM_END;
  }

  private scrollTo(top: number) {
    this.output.scrollTop = top;
    this.scrolledTo = this.output.scrollTop;
    this.heightWhenScrolled = this.output.clientHeight;
  }

  /** The list got another height, for example because another console was opened. Nobody has scrolled. */
  private onResize(): boolean {
    if (this.element.hidden || this.output.clientHeight === this.heightWhenScrolled) return false;
    if (this.isReading) this.heightWhenScrolled = this.output.clientHeight;
    else this.scrollTo(this.output.scrollHeight);
    return true;
  }

  private onScroll() {
    if (this.element.hidden || this.output.scrollTop === this.scrolledTo) return;
    // With a new height the end is somewhere else, which must not be taken for the viewer scrolling up to read.
    if (!this.isReading && this.onResize()) return;
    this.scrolledTo = -1;
    const hasShrunk = this.output.scrollHeight < this.heightBefore;
    this.heightBefore = 0;
    if (hasShrunk && this.hasOpened()) return; // the browser moved the end up when a row was closed
    const isAtEnd = this.isAtEnd();
    if (!isAtEnd && !this.isReading && this.isUnexplained()) return this.scrollTo(this.output.scrollHeight);
    if (!isAtEnd) this.showAllLines();
    this.isReading = !isAtEnd;
  }

  /**
   * The list is away from its end although the viewer has not touched it. WebKit tells of a place the list had before,
   * a moment after the list got another height or other rows, and the list would then stop following the battle for
   * good. So the first such scrolls are not believed, and the list goes to its end again. A viewer who scrolls in a way
   * the page is not told about, such as with the scroll bar in some browsers, goes on scrolling and is then believed.
   */
  private isUnexplained() {
    const now = performance.now();
    if (now - this.touchedAt < TOUCH_MILLIS) return false;
    this.unexplained = now - this.unexplainedAt < INSISTING_MILLIS ? this.unexplained + 1 : 1;
    this.unexplainedAt = now;
    return this.unexplained <= 2;
  }

  private onToggle(row: HTMLDetailsElement) {
    if (!row.open) {
      this.isReading = !this.isAtEnd() || this.hasOpened();
      return;
    }
    // Brings what was opened into view, but not its first line out of it.
    const [list, opened] = [this.output.getBoundingClientRect(), row.getBoundingClientRect()];
    const below = Math.min(opened.bottom - list.bottom, opened.top - list.top);
    if (below > 0) this.scrollTo(this.output.scrollTop + below);
  }

  private hasOpened() {
    return this.output.querySelector('details[open]') !== null;
  }

  /** Adds rows at the end. */
  private add(added: Row[]) {
    const {output, shown} = this;
    const excess = Math.max(0, shown.length + added.length - NEWEST_LINES);
    if (excess >= shown.length) output.replaceChildren();
    else for (let count = 0; count < excess; count++) output.firstChild!.remove();
    shown.splice(0, excess);
    this.hasAllLines = false;
    const rows = added.map(elementOf);
    shown.push(...rows);
    output.append(...rows.map(({element}) => element));
    this.scrollTo(output.scrollHeight);
  }

  /** Takes the rows of later moments away. */
  private goBack(moment: number) {
    const {output, shown} = this;
    this.shownUntil = moment;
    const count = shown.findLastIndex(row => row.moment <= moment) + 1;
    if (!count) output.replaceChildren();
    for (const {element} of shown.splice(count)) element.remove();
    this.hasAllLines = false;
    if (!count) this.isReading = false;
    this.showEarlier(NEWEST_LINES);
    this.isReading &&= !this.isAtEnd() || this.hasOpened();
    if (!this.isReading) this.scrollTo(output.scrollHeight);
  }

  private showAllLines() {
    if (this.hasAllLines) return;
    this.hasAllLines = true;
    this.showEarlier(MAX_LINES);
  }

  /** Puts earlier rows on the page until there are enough, without moving those that are there. */
  private showEarlier(wanted: number) {
    const {output, shown} = this;
    if (shown.length >= wanted) return;
    const rows = this.source?.rows(this.clearedUntil, this.shownUntil, wanted) ?? [];
    const earlier = rows.slice(0, Math.max(0, rows.length - shown.length)).map(elementOf);
    if (!earlier.length) return;
    shown.unshift(...earlier);
    const {scrollHeight, scrollTop} = output;
    output.prepend(...earlier.map(({element}) => element));
    this.scrollTo(scrollTop + output.scrollHeight - scrollHeight);
  }

  /** Takes everything away, so that it can be shown again from the beginning. */
  private remove() {
    this.shownUntil = -1;
    this.shown.length = 0;
    this.output.replaceChildren();
    this.isReading = this.hasAllLines = false;
  }
}

const elementOf = (row: Row) => ({moment: row.moment, element: row.createElement()});
