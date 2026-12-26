import {Battle, DEFAULT_COLORS} from './battle.js';
import {Connection, type ConnectionState, type ServerAddress} from './connection.js';
import {Desktop} from './desktop.js';
import {Playhead} from './playhead.js';
import type {ServerMessage} from './protocol.js';
import {type Camera, View} from './scene/view.js';
import {Sound} from './sound.js';
import {Standing} from './standing.js';
import {tankIcon} from './tank-icon.js';
import {chooseLanguage, format, LANGUAGES, type TextKey} from './texts.js';

const find = <T extends HTMLElement>(id: string) => document.getElementById(id) as T;

// ---- Texts and theme

const language = chooseLanguage(location.search, navigator.languages);
const texts = LANGUAGES[language]!;
document.documentElement.lang = language;
document.querySelectorAll<HTMLElement>('[data-text]').forEach(element => {
  element.textContent = texts[element.dataset.text as TextKey];
});
document.querySelectorAll<HTMLElement>('[data-label]').forEach(element => {
  element.setAttribute('aria-label', texts[element.dataset.label as TextKey]);
});
document.querySelector('.brand svg')!.innerHTML = tankIcon(DEFAULT_COLORS);

const themeChoice = find<HTMLSelectElement>('theme');
const prefersLight = matchMedia('(prefers-color-scheme: light)');
function showTheme() {
  const {value} = themeChoice;
  document.documentElement.dataset.theme = value === 'system' ? (prefersLight.matches ? 'light' : 'dark') : value;
}
const savedTheme = localStorage.getItem('theme');
themeChoice.value = savedTheme === 'dark' || savedTheme === 'light' ? savedTheme : 'system';
themeChoice.addEventListener('change', () => {
  localStorage.setItem('theme', themeChoice.value);
  showTheme();
});
prefersLight.addEventListener('change', showTheme);
showTheme();

// ---- The battle

const battle = new Battle();
const playhead = new Playhead();
const sound = new Sound(() => updateSound());
let connection: Connection | undefined;
let connectionState: ConnectionState = 'connecting';
let server: ServerAddress | undefined;
/** The battle is shown in the Swing client or on another page, and this page uses no resources on it. */
let isResting = false;
let isDesktopGone = false;
let hasClosedResults = false;
let roundShown = -1;
let turnHeard = 0;
/** The Swing client has been told that this page shows the battle. */
let hasTakenOver = false;
/** Messages that wait until the end of the round before them has been shown. */
const waiting: ServerMessage[] = [];
const MAX_WAITING = 30;

const view = createView();
const standing = new Standing(find('bots'), pick);

const desktop = new Desktop({
  onServer(address) {
    isDesktopGone = false;
    const isSame = connection && server?.url === address.url && server.secret === address.secret;
    server = address;
    hasTakenOver = false;
    if (!isSame) connect();
  },
  onRest() {
    isResting = true;
    sound.silence();
    connection?.close();
    connection = undefined;
    updateCover();
  },
  onGone() {
    isDesktopGone = true;
    updateCover();
  },
});

function connect() {
  connection?.close();
  waiting.length = 0;
  if (!server) return;
  connection = new Connection(server, {
    onState(state) {
      connectionState = state;
      updateCover();
    },
    onMessage(message) {
      waiting.push(message);
      receiveWaiting();
    },
  });
}

function receiveWaiting() {
  while (waiting.length && !hasToWait(waiting[0]!)) receive(waiting.shift()!);
}

/** A new round would remove the end of the old one before it has been seen and heard. */
function hasToWait(message: ServerMessage) {
  return message.type === 'TickEventForObserver' && battle.isNewRound(message)
    && playhead.position < (battle.latest?.number ?? 0)
    && isBattleShown() && !document.hidden && waiting.length <= MAX_WAITING;
}

function receive(message: ServerMessage) {
  battle.receive(message);
  if (message.type === 'TickEventForObserver') {
    // The Swing client shows the battle until this page is able to.
    if (view && !hasTakenOver) {
      hasTakenOver = true;
      void desktop.show();
    }
    if (battle.roundKey !== roundShown) {
      roundShown = battle.roundKey;
      playhead.restart();
      turnHeard = message.turnNumber - 1;
      hasClosedResults = false;
      updateCover();
    }
    playhead.onTurn(message.turnNumber, performance.now());
  } else {
    updateCover();
  }
  find('paused').hidden = !battle.isPaused || battle.phase !== 'running';
}

function createView(): View | undefined {
  try {
    return new View(find<HTMLCanvasElement>('canvas'), {onCamera: showCamera, onPick: pick});
  } catch (error) {
    console.error(error);
    return undefined;
  }
}

function pick(id: number) {
  if (view) view.selected = id;
}

// ---- What covers the battle

interface Cover {
  title: string;
  help?: string;
  button?: {text: string; action: () => void};
  hasResults?: boolean;
}

function coverNow(): Cover | undefined {
  const say = (title: TextKey, help: TextKey): Cover => ({title: texts[title], help: texts[help]});
  if (!view) return say('no3d', 'no3dHelp');
  if (isDesktopGone && connectionState !== 'connected' && !isResting) return say('gone', 'goneHelp');
  if (isResting) return {...say('elsewhere', 'elsewhereHelp'), button: {text: texts.showHere, action: showHere}};
  if (connectionState !== 'connected') {
    return connectionState === 'refused' ? say('refused', 'refusedHelp')
      // While it tries again and again, the message stays the same.
      : connectionState === 'lost' || hasLostConnection ? say('lost', 'lostHelp') : say('connecting', 'connectingHelp');
  }
  if (battle.phase === 'none') return say('noBattle', 'noBattleHelp');
  if (battle.phase === 'aborted') return say('aborted', 'noBattleHelp');
  if (battle.phase === 'ended' && !hasClosedResults) {
    return {
      title: format(texts.wins, battle.results[0]?.name ?? ''),
      hasResults: true,
      button: {text: texts.close, action: () => {
        hasClosedResults = true;
        updateCover();
      }},
    };
  }
  return undefined;
}

let hasLostConnection = false;

function updateCover() {
  hasLostConnection = connectionState === 'lost' || (hasLostConnection && connectionState !== 'connected');
  const cover = coverNow();
  find('cover').hidden = !cover;
  find('indicator').hidden = !isBattleShown();
  if (!cover) return;
  find('cover-title').textContent = cover.title;
  find('cover-help').textContent = cover.help ?? '';
  find('cover-results').replaceChildren(...cover.hasResults ? [resultsTable()] : []);
  const button = find<HTMLButtonElement>('cover-button');
  button.hidden = !cover.button;
  button.textContent = cover.button?.text ?? '';
  button.onclick = cover.button?.action ?? null;
}

function resultsTable() {
  const table = document.createElement('table');
  const addRow = (cell: 'th' | 'td', values: string[]) => {
    const row = table.insertRow();
    values.forEach((value, column) => {
      const element = document.createElement(cell);
      element.textContent = value;
      if (column === 2) element.className = 'number';
      row.append(element);
    });
  };
  addRow('th', [texts.place, texts.bot, texts.score]);
  battle.results.forEach(({rank, name, version, totalScore}) =>
    addRow('td', [String(rank), `${name} ${version}`, String(Math.round(totalScore))]));
  return table;
}

function showHere() {
  isResting = false;
  sound.start();
  battle.phase = 'none';
  connectionState = 'connecting';
  hasLostConnection = false;
  updateCover();
  desktop.resume();
}

const isBattleShown = () => view !== undefined && !isResting && connectionState === 'connected' && battle.phase !== 'none';

// ---- Controls

function showCamera(camera: Camera) {
  document.querySelectorAll<HTMLElement>('[data-camera]').forEach(button =>
    button.setAttribute('aria-pressed', String(button.dataset.camera === camera)));
}

document.querySelectorAll<HTMLElement>('[data-camera]').forEach(button => button.addEventListener('click', () => {
  const camera = button.dataset.camera as Camera;
  view?.setCamera(camera);
  showCamera(camera);
}));

const showNames = find<HTMLInputElement>('names');
const showRadar = find<HTMLInputElement>('radar');
const showShadows = find<HTMLInputElement>('shadows');
const soundOn = find<HTMLInputElement>('sound');
const volume = find<HTMLInputElement>('volume');

showRadar.addEventListener('change', () => {
  if (view) view.showRadar = showRadar.checked;
});
let decidesShadowsItself = true;
showShadows.addEventListener('change', () => {
  decidesShadowsItself = false;
  view?.setShadows(showShadows.checked);
  find('notice').hidden = true;
});
soundOn.addEventListener('change', () => updateSound());
volume.addEventListener('input', () => updateSound());
find('toggle-standing').addEventListener('click', event => {
  const panel = find('standing');
  panel.hidden = !panel.hidden;
  (event.currentTarget as HTMLElement).setAttribute('aria-pressed', String(!panel.hidden));
});

function updateSound() {
  sound.isOn = soundOn.checked;
  sound.volume = Number(volume.value) / 100;
  if (sound.isOn && !sound.isReady && navigator.userActivation?.hasBeenActive && !isResting) sound.start();
  find('sound-help').hidden = !sound.isOn || sound.isReady || !isBattleShown();
}

// ---- Drawing

const labels = new Map<number, HTMLElement>();

function drawLabels() {
  const energy = new Map(battle.latest?.bots.map(bot => [bot.id, bot.energy]));
  const shown = new Set<number>();
  for (const {id, x, y} of showNames.checked && view ? view.labels() : []) {
    const value = energy.get(id) ?? 0;
    let label = labels.get(id);
    if (!label) {
      label = document.createElement('div');
      label.append('', document.createElement('i'));
      find('labels').append(label);
      labels.set(id, label);
    }
    shown.add(id);
    label.firstChild!.nodeValue = battle.names.get(id)?.name ?? '';
    label.className = id === view!.selected ? 'label selected' : 'label';
    label.style.transform = `translate(${x}px,${y}px) translate(-50%,-100%)`;
    label.style.setProperty('--energy', `${Math.max(0, Math.min(100, value))}%`);
    label.style.setProperty('--state', value < 25 ? '#ff7b72' : value < 55 ? '#f0a060' : '#6fcf73');
    label.hidden = false;
  }
  for (const [id, label] of labels) label.hidden = !shown.has(id);
}

function playSounds() {
  const turnShown = Math.floor(playhead.position);
  // After a jump, only the latest are heard.
  const from = Math.max(turnHeard, turnShown - 5);
  for (const turn of battle.turns) {
    if (turn.number > from && turn.number <= turnShown) {
      turn.happenings.forEach(happening => sound.play(happening, (x, y) => view!.hear(x, y)));
    }
  }
  turnHeard = Math.max(turnHeard, turnShown);
}

const pace = {since: 0, pictures: 0, slow: 0};

/** Shadows cost the most, so they are turned off on a computer that cannot keep up. The viewer has the last word. */
function keepUp(now: number, gap: number) {
  if (!decidesShadowsItself || !showShadows.checked) return;
  if (gap > 1000 || !pace.since) {
    Object.assign(pace, {since: now, pictures: 0, slow: 0}); // the page has been hidden, or it has just begun
    return;
  }
  pace.pictures++;
  if (gap > 36) pace.slow++;
  if (now - pace.since < 3000) return;
  if (pace.slow > pace.pictures * 0.05) {
    showShadows.checked = false;
    view?.setShadows(false);
    find('notice').textContent = texts.shadowsOff;
    find('notice').hidden = false;
    setTimeout(() => {
      find('notice').hidden = true;
    }, 9000);
  }
  Object.assign(pace, {since: now, pictures: 0, slow: 0});
}

let lastPicture = 0;
let lastStanding = 0;

function drawPicture(now: number) {
  requestAnimationFrame(drawPicture);
  const gap = now - lastPicture;
  lastPicture = now;
  if (!view || !isBattleShown() || !battle.latest) {
    pace.since = 0;
    return;
  }
  const seconds = Math.min(0.1, gap / 1000);
  playhead.advance(seconds);
  view.resize();
  view.draw(battle, playhead.position, seconds);
  drawLabels();
  playSounds();
  receiveWaiting();
  keepUp(now, gap);

  find('turn').textContent = format(texts.turn, Math.floor(playhead.position));
  if (now - lastStanding > 200) {
    lastStanding = now;
    find('round').textContent = format(texts.round, battle.round);
    find('left').textContent = format(texts.left, battle.latest.bots.length);
    standing.show(battle, view.selected);
    updateSound();
  }
}

updateCover();
requestAnimationFrame(drawPicture);
