import {type Battle, DEFAULT_COLORS} from './battle.js';
import {tankIcon} from './tank-icon.js';

export interface Place {
  id: number;
  name: string;
  energy: number;
  isDestroyed: boolean;
}

/** The bots with the most energy first, and then the destroyed ones with the latest first. */
export function placesIn(battle: Battle): Place[] {
  const alive = new Map(battle.latest?.bots.map(bot => [bot.id, bot]));
  return [...battle.names.values()]
    .filter(({id}) => alive.has(id) || battle.destroyed.has(id))
    .map(({id, name}) => ({id, name, energy: alive.get(id)?.energy ?? 0, isDestroyed: !alive.has(id)}))
    .sort((a, b) => Number(a.isDestroyed) - Number(b.isDestroyed) || b.energy - a.energy
      || (battle.destroyed.get(b.id) ?? 0) - (battle.destroyed.get(a.id) ?? 0) || a.id - b.id);
}

interface Row {
  item: HTMLLIElement;
  button: HTMLButtonElement;
  icon: SVGElement;
  name: HTMLElement;
  energy: HTMLElement;
  bar: HTMLElement;
  console: HTMLButtonElement;
  colors?: unknown;
}

const CONSOLE_ICON = '<svg viewBox="0 0 16 16" aria-hidden="true"><path d="M1.5 2.5h13v11h-13zM4 5.5l2.5 2.5L4 10.5M8 10.5h4"/></svg>';

/** The list of bots with their energy. A click chooses a bot, and a button opens its console. */
export class Standing {
  private readonly rows = new Map<number, Row>();

  constructor(private readonly list: HTMLElement, private readonly onPick: (id: number) => void,
    private readonly consoles: {isOpen(id: number): boolean; toggle(id: number, name: string): void; label(name: string): string}) {}

  show(battle: Battle, selected: number | undefined) {
    const places = placesIn(battle);
    const shown = new Set(places.map(({id}) => id));
    for (const [id, {item}] of this.rows) {
      if (!shown.has(id)) {
        item.remove();
        this.rows.delete(id);
      }
    }
    places.forEach((place, index) => {
      const row = this.rows.get(place.id) ?? this.create(place.id);
      const colors = battle.colors.get(place.id) ?? DEFAULT_COLORS;
      if (row.colors !== colors) {
        const drawing = tankIcon(colors);
        if (row.icon.innerHTML !== drawing) row.icon.innerHTML = drawing;
        row.colors = colors;
      }
      if (row.name.textContent !== place.name) {
        row.name.textContent = place.name;
        row.console.setAttribute('aria-label', this.consoles.label(place.name));
        row.console.title = this.consoles.label(place.name);
      }
      row.console.setAttribute('aria-pressed', String(this.consoles.isOpen(place.id)));
      row.energy.textContent = place.isDestroyed ? '' : place.energy.toFixed(1);
      row.bar.style.width = `${Math.max(0, Math.min(100, place.energy))}%`;
      row.button.classList.toggle('destroyed', place.isDestroyed);
      row.button.setAttribute('aria-pressed', String(place.id === selected));
      if (this.list.children[index] !== row.item) this.list.insertBefore(row.item, this.list.children[index] ?? null);
    });
  }

  private create(id: number): Row {
    const item = document.createElement('li');
    item.innerHTML = `<button class="bot"><svg viewBox="-19 -19 45 38" aria-hidden="true"></svg><b></b>
      <span></span><span class="bar"><i></i></span></button><button class="open-console">${CONSOLE_ICON}</button>`;
    const find = <T extends Element>(selector: string) => item.querySelector<T>(selector)!;
    const row: Row = {
      item, button: find('button'), icon: find('svg'), name: find('b'), energy: find('b + span'), bar: find('i'),
      console: find('.open-console'),
    };
    row.button.addEventListener('click', () => this.onPick(id));
    row.console.addEventListener('click', () => {
      this.consoles.toggle(id, row.name.textContent!);
      row.console.setAttribute('aria-pressed', String(this.consoles.isOpen(id)));
    });
    this.rows.set(id, row);
    return row;
  }
}
