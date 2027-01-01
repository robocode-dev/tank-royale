import {ansi} from '../../../lib/look/src/main/resources/bot-console.json';
import {Battle, DEFAULT_COLORS} from './battle.js';
import {LiveLog} from './battle-log.js';
import {BotTexts} from './bot-texts.js';
import {Connection, type ConnectionState, type ServerAddress} from './connection.js';
import {Consoles, MAX_CHARACTERS} from './consoles.js';
import {Desktop, type OfferedRecording} from './desktop.js';
import {Playback} from './playback.js';
import {Playhead} from './playhead.js';
import type {ServerMessage} from './protocol.js';
import {Recording, UnreadableRecording} from './recording.js';
import {type Camera, View} from './scene/view.js';
import {Sound} from './sound.js';
import {feedbackPage} from './feedback.js';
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
find('experimental').title = texts.experimentalHelp;
find<HTMLAnchorElement>('feedback').href = feedbackPage(location.search);
document.querySelector('.brand svg')!.innerHTML = tankIcon(DEFAULT_COLORS);

const themeChoice = find<HTMLSelectElement>('theme');
const prefersLight = matchMedia('(prefers-color-scheme: light)');
function showTheme() {
  const {value} = themeChoice;
  const theme = value === 'system' ? (prefersLight.matches ? 'light' : 'dark') : value as 'dark' | 'light';
  const {dataset, style} = document.documentElement;
  dataset.theme = theme;
  style.setProperty('--terminal', ansi[theme].default);
  ansi[theme].colors.forEach((color, index) => style.setProperty(`--terminal-${index}`, color));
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

/** The battle on the server. */
const battle = new Battle();
/** The recording that is shown instead of it. */
let playback: Playback | undefined;
const shownBattle = () => playback?.battle ?? battle;
/** Enough for about 2,000 turns with 20 bots that write a lot, and for many more with few. */
const MAX_LOG_CHARACTERS = 50_000_000;
/** What the bots in the live battle have written and met since the page connected to the server. */
const live = {texts: new BotTexts(MAX_CHARACTERS), log: new LiveLog(MAX_LOG_CHARACTERS)};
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
const consoles = new Consoles(find('consoles'), texts, message => notify(message, 5000));
const standing = new Standing(find('bots'), pick, {
  isOpen: id => consoles.isOpen(id),
  toggle: (id, name) => consoles.toggle(id, name),
  label: name => format(texts.consoleOf, name),
});

const desktop = new Desktop({
  onChoice(address, recording) {
    isDesktopGone = false;
    const isSame = connection && server?.url === address.url && server.secret === address.secret;
    server = address;
    hasTakenOver = false;
    if (recording) {
      disconnect();
      if (playback && offered?.number === recording.number) void takeRecording(playback, recording);
      else void openOffered(recording);
      return;
    }
    if (offered) stopPlayback();
    if (!isSame) connect();
  },
  onRest: rest,
  onGone() {
    isDesktopGone = true;
    updateCover();
  },
});

/** Another place shows the battle, and the page uses no resources on it. */
function rest() {
  isResting = true;
  sound.silence();
  disconnect();
  stopPlayback();
  updateCover();
}

function disconnect() {
  connection?.close();
  connection = undefined;
  waiting.length = 0;
  battle.phase = 'none';
  find('paused').hidden = true;
}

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

/** The moments of a live battle, where a later round comes after every turn of the ones before it. */
const liveMoment = (turn: number) => battle.roundKey * 10_000_000 + turn;

function forgetLive() {
  live.texts.clear();
  live.log.clear();
}

/** The page has connected again, and nothing tells whether the battle is still the same one. */
let mayBeAnotherBattle = false;

function receive(message: ServerMessage) {
  if (message.type === 'GameStartedEventForObserver') forgetLive();
  if (message.type === 'ServerHandshake') mayBeAnotherBattle = true;
  if (message.type === 'TickEventForObserver' && mayBeAnotherBattle) {
    mayBeAnotherBattle = false;
    forgetLive();
  }
  const isNewRound = message.type === 'TickEventForObserver' && battle.isNewRound(message);
  battle.receive(message);
  if (message.type === 'TickEventForObserver') {
    live.texts.add(message, liveMoment(message.turnNumber), isNewRound);
    live.log.add(message, liveMoment(message.turnNumber), isNewRound, battle.names);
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
  if (playback) return resultsCover(playback.battle);
  if (offered) return {title: format(texts.opening, offered.name)};
  if (isDesktopGone && connectionState !== 'connected' && !isResting) return say('gone', 'goneHelp');
  if (isResting) return {...say('elsewhere', 'elsewhereHelp'), button: {text: texts.showHere, action: showHere}};
  if (connectionState !== 'connected') {
    return connectionState === 'refused' ? say('refused', 'refusedHelp')
      // While it tries again and again, the message stays the same.
      : connectionState === 'lost' || hasLostConnection
        // A browser does not tell a page why an encrypted connection failed.
        ? say('lost', /^wss:/i.test(server?.url ?? '') ? 'lostEncryptedHelp' : 'lostHelp') : say('connecting', 'connectingHelp');
  }
  if (battle.phase === 'none') return say('noBattle', 'noBattleHelp');
  if (battle.phase === 'aborted') return say('aborted', 'noBattleHelp');
  return resultsCover(battle);
}

function resultsCover({phase, results}: Battle): Cover | undefined {
  if (phase !== 'ended' || hasClosedResults) return undefined;
  return {
    title: format(texts.wins, results[0]?.name ?? ''),
    hasResults: true,
    button: {text: texts.close, action: () => {
      hasClosedResults = true;
      updateCover();
    }},
  };
}

let hasLostConnection = false;

function updateCover() {
  hasLostConnection = connectionState === 'lost' || (hasLostConnection && connectionState !== 'connected');
  const cover = coverNow();
  find('cover').hidden = !cover;
  find('indicator').hidden = !isBattleShown();
  updateSoundHelp();
  find('mode').textContent = playback ? texts.replay : texts.live;
  find('mode').classList.toggle('replay', playback !== undefined);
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
  shownBattle().results.forEach(({rank, name, version, totalScore}) =>
    addRow('td', [String(rank), `${name} ${version}`, String(Math.round(totalScore))]));
  return table;
}

function showHere() {
  filesChosen++; // the battle is wanted instead of a file that is being read
  isReadingFile = false;
  find('notice').hidden = true;
  isResting = false;
  sound.start();
  battle.phase = 'none';
  connectionState = 'connecting';
  hasLostConnection = false;
  updateCover();
  desktop.resume();
}

const isBattleShown = () => view !== undefined
  && (playback !== undefined || !isResting && connectionState === 'connected' && battle.phase !== 'none');

// ---- Recordings

const SPEEDS = [5, 10, 15, 30, 60, 120, 250, 500, 1000];
const PLAY_ICON = 'M3 1l12 7-12 7z';
const PAUSE_ICON = 'M2 1h4v14H2zM10 1h4v14h-4z';
const timeline = find<HTMLInputElement>('timeline');
const speed = find<HTMLSelectElement>('speed');
const file = find<HTMLInputElement>('file');
/** Counts the files the viewer has chosen. Only the latest is wanted. */
let filesChosen = 0;
/** The notice says so until the file can be played, whatever else happens in the meantime. */
let isReadingFile = false;
/** Counts the recordings from the Swing client in the same way. A file that turns out to be damaged does not stop them. */
let offersOpened = 0;
/** The recording that is played here on behalf of the Swing client. */
let offered: OfferedRecording | undefined;
/** The turn the viewer has dragged the timeline to. It is shown with the next picture. */
let wantedIndex: number | undefined;
let isDragging = false;
let wasPlaying = false;

speed.append(...SPEEDS.map(value => new Option(format(texts.turnsPerSecond, value), String(value), value === 30, value === 30)));

/** Opens a file the viewer has chosen. What is shown goes on until the file has been read, and stays if it cannot be played. */
async function openRecording(chosen: File) {
  if (!view) return;
  const attempt = ++filesChosen;
  isReadingFile = true;
  notify(format(texts.opening, chosen.name));
  const recording = await readRecording(chosen.name, async () => chosen);
  if (attempt !== filesChosen) return;
  isReadingFile = false;
  if (!(recording instanceof Recording)) return notify(recording.problem, 12000);
  tellReached(performance.now(), 0);
  desktop.rest();
  disconnect();
  stopPlayback();
  isResting = false;
  startPlayback(recording);
  playback!.play();
  updatePlayback();
}

/** Opens the recording the Swing client plays, which goes on there until it can be played here. */
async function openOffered(recording: OfferedRecording) {
  if (!view) return;
  stopPlayback();
  offered = recording;
  updateCover();
  const attempt = ++offersOpened;
  const content = await readRecording(recording.name, () => desktop.read(recording));
  if (attempt !== offersOpened) return;
  if (!(content instanceof Recording)) {
    // The recording is left to the Swing client.
    desktop.rest();
    rest();
    notify(content.problem, 12000);
    return;
  }
  startPlayback(content);
  await takeRecording(playback!, recording);
}

/** Reads a recording, or tells why it cannot be played. */
async function readRecording(name: string, content: () => Promise<Blob | undefined>): Promise<Recording | {problem: string}> {
  try {
    return await Recording.read(await content() ?? new Blob());
  } catch (error) {
    return {problem: format(texts[error instanceof UnreadableRecording ? error.reason : 'damaged'], name)};
  }
}

/** Goes on from the turn the Swing client has come to. */
async function takeRecording(taken: Playback, recording: OfferedRecording) {
  hasTaken = false;
  const position = await desktop.take(recording);
  if (!position || playback !== taken) return;
  hasTaken = true;
  taken.pause();
  goTo(position.turn);
  if (!position.paused) taken.play();
  told = undefined;
  updatePlayback();
}

/** The Swing client has left the recording to this page. */
let hasTaken = false;
let told: {turn: number; paused: boolean; at: number} | undefined;

/** Keeps the Swing client up to date about where to go on from. */
function tellReached(now: number, millisBetween: number) {
  if (!playback || !offered || !hasTaken) return;
  const turn = Math.floor(playback.position);
  const paused = !playback.isPlaying;
  if (told && (now - told.at < millisBetween || (told.turn === turn && told.paused === paused))) return;
  told = {turn, paused, at: now};
  desktop.tellReached(offered, told);
}
addEventListener('pagehide', () => tellReached(performance.now(), 0));

function startPlayback(recording: Recording) {
  forgetDragging();
  playback = new Playback(recording);
  playback.turnsPerSecond = Number(speed.value);
  view!.selected = undefined;
  timeline.max = String(recording.length - 1);
  drawMarks(recording);
  hasJumped();
  updatePlayback();
}

function stopPlayback() {
  offersOpened++; // one that is being opened is not wanted any more
  if (!isReadingFile) find('notice').hidden = true;
  forgetDragging();
  playback = undefined;
  offered = undefined;
  hasTaken = false;
  told = undefined;
  roundShown = -1;
  if (view) view.selected = undefined;
  updatePlayback();
  updateCover();
}

function returnToDesktop() {
  stopPlayback();
  showHere();
}

function forgetDragging() {
  isDragging = false;
  wantedIndex = undefined;
}

function drawMarks({length, rounds, losses}: Recording) {
  const mark = (index: number, kind: string, title = '') => {
    const element = document.createElement('i');
    element.className = kind;
    element.style.setProperty('--place', `${index / Math.max(1, length - 1) * 100}%`);
    element.title = title;
    element.dataset.index = String(index);
    return element;
  };
  find('marks').replaceChildren(
    ...rounds.slice(1).map(({first}) => mark(first, 'round')),
    ...losses.map(({index, names, endsRound}) => mark(index, endsRound ? 'skull last' : 'skull', names.join(', '))));
}

function goTo(index: number) {
  playback!.goTo(index);
  hasJumped();
}

/** What lies before the moment shown is not heard after a jump. */
function hasJumped() {
  hasClosedResults = false;
  turnHeard = Math.floor(playback!.turn);
  roundShown = playback!.recording.roundAt(Math.floor(playback!.position)).first;
  updateCover();
}

function step(turns: number) {
  playback!.step(turns);
  if (turns < 0) hasJumped();
  updateCover(); // the results are gone
  updatePlayback();
}

function playOrPause() {
  if (playback!.isPlaying) {
    playback!.pause();
  } else {
    const isAgain = playback!.hasFinished;
    playback!.play();
    if (isAgain) hasJumped();
  }
  updatePlayback();
}

function updatePlayback() {
  find('playback').hidden = !playback;
  find('to-desktop').hidden = !playback || offered !== undefined || !desktop.isKnown;
  const isPlaying = playback?.isPlaying || (isDragging && wasPlaying);
  find('play').setAttribute('aria-label', isPlaying ? texts.pause : texts.play);
  document.getElementById('play-icon')!.setAttribute('d', isPlaying ? PAUSE_ICON : PLAY_ICON);
}

/** Moves the recording on and tells whether a new round has begun. */
function followPlayback(playback: Playback, seconds: number) {
  if (wantedIndex !== undefined) {
    goTo(wantedIndex);
    wantedIndex = undefined;
  }
  const wasFinished = playback.hasFinished;
  playback.advance(seconds);
  const index = Math.floor(playback.position);
  const {first, number} = playback.recording.roundAt(index);
  if (first !== roundShown) {
    roundShown = first;
    turnHeard = playback.recording.turnNumber(first) - 1;
  }
  if (playback.hasFinished !== wasFinished) {
    hasClosedResults = false;
    updateCover();
    updatePlayback();
  }
  if (!isDragging) timeline.value = String(index);
  timeline.setAttribute('aria-valuetext',
    `${format(texts.round, number)}, ${format(texts.turn, playback.recording.turnNumber(index))}`);
}

function stopDragging() {
  if (!isDragging) return;
  isDragging = false;
  if (wantedIndex !== undefined) goTo(wantedIndex);
  wantedIndex = undefined;
  if (wasPlaying) playback?.play();
  updatePlayback();
}

find('open').addEventListener('click', () => file.click());
file.addEventListener('change', () => {
  const [chosen] = file.files ?? [];
  if (chosen) void openRecording(chosen);
  file.value = ''; // so that the same file can be chosen again
});
find('to-desktop').addEventListener('click', returnToDesktop);
find('play').addEventListener('click', playOrPause);
find('back').addEventListener('click', () => step(-1));
find('forward').addEventListener('click', () => step(1));
speed.addEventListener('change', () => {
  if (playback) playback.turnsPerSecond = Number(speed.value);
  if (usesPointer) speed.blur(); // the keys are for the recording again
});
timeline.addEventListener('input', () => {
  if (!playback) return;
  if (!isDragging) {
    isDragging = true;
    wasPlaying = playback.isPlaying;
    playback.pause();
  }
  wantedIndex = Number(timeline.value);
});
timeline.addEventListener('change', stopDragging);
addEventListener('pointerup', stopDragging); // `change` does not come when it is let go where it was taken
addEventListener('pointercancel', stopDragging);
find('marks').addEventListener('click', ({target}) => {
  const {index} = (target as HTMLElement).dataset;
  if (index) goTo(Number(index));
});

/** A button keeps the focus after a click, but only a viewer who goes to it with the keyboard means to press it with a key. */
let usesPointer = false;
document.addEventListener('pointerdown', () => {
  usesPointer = true;
}, {capture: true});

document.addEventListener('keydown', event => {
  if (event.key === 'Tab') usesPointer = false;
  if (!playback || event.ctrlKey || event.altKey || event.metaKey) return;
  const target = event.target as HTMLElement;
  const isOnTimeline = target === timeline;
  if (event.key === ' ') {
    if (!isOnTimeline && target.closest(usesPointer ? 'select' : 'button, select, summary, input')) return;
    playOrPause();
  } else if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') {
    if (!isOnTimeline && target.closest('select, input')) return;
    step(event.key === 'ArrowLeft' ? -1 : 1);
  } else {
    return;
  }
  event.preventDefault();
});

const hasFiles = (event: DragEvent) => event.dataTransfer?.types.includes('Files') ?? false;
document.addEventListener('dragover', event => {
  if (!hasFiles(event)) return;
  event.preventDefault();
  find('drop').hidden = false;
});
document.addEventListener('dragleave', event => {
  if (!event.relatedTarget) find('drop').hidden = true; // it has left the page and not only a part of it
});
document.addEventListener('drop', event => {
  if (!hasFiles(event)) return;
  event.preventDefault(); // or the browser would leave the page and open the file
  find('drop').hidden = true;
  const [dropped] = event.dataTransfer!.files;
  if (dropped) void openRecording(dropped);
});

// ---- Controls

let noticeTimer: ReturnType<typeof setTimeout> | undefined;

/** Shows a short message, until it is replaced or for some time. */
function notify(message: string, millis?: number) {
  clearTimeout(noticeTimer);
  find('notice').textContent = message;
  find('notice').hidden = false;
  if (millis) {
    noticeTimer = setTimeout(() => {
      find('notice').hidden = true;
    }, millis);
  }
}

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
// The page starts with the sound as in the Swing client, which has put it in the address. Changes here stay here.
const start = new URLSearchParams(location.search);
soundOn.checked = start.get('sound') !== 'off';
if (/^\d+$/.test(start.get('volume') ?? '')) volume.value = start.get('volume')!;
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
  updateSoundHelp();
}

/** Asks for a click only while there is a battle to hear, which is not the case behind the cover. */
function updateSoundHelp() {
  find('sound-help').hidden = !sound.isOn || sound.isReady || !sound.isSupported || !isBattleShown() || !find('cover').hidden;
}

// ---- Drawing

const labels = new Map<number, HTMLElement>();

function drawLabels(battle: Battle) {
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

function playSounds(battle: Battle, position: number) {
  const turnShown = Math.floor(position);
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
    notify(texts.shadowsOff, 9000);
  }
  Object.assign(pace, {since: now, pictures: 0, slow: 0});
}

let lastPicture = 0;
let lastStanding = 0;

function drawPicture(now: number) {
  requestAnimationFrame(drawPicture);
  const gap = now - lastPicture;
  lastPicture = now;
  if (!view || !isBattleShown() || !shownBattle().latest) {
    pace.since = 0;
    return;
  }
  const seconds = Math.min(0.1, gap / 1000);
  if (playback) followPlayback(playback, seconds);
  else playhead.advance(seconds);
  const position = playback?.turn ?? playhead.position;
  const shown = shownBattle();
  view.resize();
  view.draw(shown, position, seconds);
  drawLabels(shown);
  playSounds(shown, position);
  keepUp(now, gap);
  if (playback) consoles.show(playback.recording, Math.floor(playback.position), shown.colors, now);
  else consoles.show(live, liveMoment(Math.floor(position)), shown.colors, now);

  find('turn').textContent = format(texts.turn, Math.floor(position));
  if (now - lastStanding > 200) {
    lastStanding = now;
    const round = playback ? playback.recording.roundAt(Math.floor(playback.position)).number : shown.round;
    find('round').textContent = format(texts.round, round);
    find('left').textContent = format(texts.left, shown.latest?.bots.length ?? 0);
    standing.show(shown, view.selected);
    updateSound();
  }
  // Last, because it can remove the battle that has just been drawn.
  receiveWaiting();
  tellReached(now, 250);
}

updateSound();
updateCover();
requestAnimationFrame(drawPicture);
