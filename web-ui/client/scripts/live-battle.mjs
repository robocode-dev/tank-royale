// Runs a real battle to try the web client on: a server of its own, sample bots and a controller that starts the battle
// again when it ends. Build the server and the Java sample bots first. Stop it with Ctrl+C.
//
//   node scripts/live-battle.mjs [port] [seconds to run, 0 = until stopped] [rounds]
import {spawn, spawnSync} from 'node:child_process';
import {readdirSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import path from 'node:path';

const [port = '7699', seconds = '0', rounds = '3'] = process.argv.slice(2);
const root = fileURLToPath(new URL('../../../', import.meta.url));
const url = `ws://localhost:${port}`;
const botRoot = path.join(root, 'sample-bots/java/build/archive');
const bots = ['Corners', 'Crazy', 'Fire', 'PaintingBot', 'RamFire', 'SpinBot', 'TrackFire', 'VelociBot', 'Walls']
  .map(name => path.join(botRoot, name));
bots.push(fileURLToPath(new URL('Chatter', import.meta.url))); // it writes a lot

const serverLibs = path.join(root, 'server/build/libs');
const serverJar = readdirSync(serverLibs).find(name => /^robocode-tankroyale-server-[\d.]+\.jar$/.test(name));
const children = [spawn('java', ['-jar', path.join(serverLibs, serverJar), '-p', port], {stdio: 'ignore'})];

function stop() {
  if (process.platform === 'win32') {
    // The `java` on the path can be a small program that starts the real one, which would be left behind.
    spawnSync('taskkill', ['/T', '/F', ...children.flatMap(({pid}) => ['/PID', String(pid)])], {stdio: 'ignore'});
  } else {
    children.forEach(child => child.kill());
  }
  process.exit();
}
process.on('SIGINT', stop);
process.on('SIGTERM', stop);
process.on('disconnect', stop); // the script that started this one has ended
if (Number(seconds) > 0) setTimeout(stop, Number(seconds) * 1000);

const wait = ms => new Promise(resolve => setTimeout(resolve, ms));

async function connect() {
  for (let attempt = 0; attempt < 50; attempt++) {
    const socket = new WebSocket(url);
    const open = await new Promise(resolve => {
      socket.onopen = () => resolve(true);
      socket.onerror = () => resolve(false);
    });
    if (open) return socket;
    await wait(200);
  }
  throw new Error(`No server at ${url}`);
}

const setup = {
  gameType: 'melee', isGameTypeLocked: false, arenaWidth: 1000, isArenaWidthLocked: false, arenaHeight: 800,
  isArenaHeightLocked: false, minNumberOfParticipants: 2, isMinNumberOfParticipantsLocked: false,
  maxNumberOfParticipants: null, isMaxNumberOfParticipantsLocked: false, numberOfRounds: Number(rounds),
  isNumberOfRoundsLocked: false, gunCoolingRate: 0.1, isGunCoolingRateLocked: false, maxInactivityTurns: 450,
  isMaxInactivityTurnsLocked: false, turnTimeout: 30000, isTurnTimeoutLocked: false, readyTimeout: 1000000,
  isReadyTimeoutLocked: false, defaultTurnsPerSecond: 30,
};

const socket = await connect();
let running = false;
let connected = [];
const send = message => socket.send(JSON.stringify(message));

function startWhenReady() {
  if (running || connected.length < bots.length) return;
  running = true;
  send({type: 'StartGame', gameSetup: setup, botAddresses: connected.map(({host, port}) => ({host, port}))});
}

socket.onmessage = ({data}) => {
  const message = JSON.parse(data);
  if (message.type === 'ServerHandshake') {
    send({type: 'ControllerHandshake', sessionId: message.sessionId, name: 'Test battle', version: '1'});
    for (const folder of bots) {
      children.push(spawn('java', ['-cp', path.join(botRoot, 'lib', '*'), path.join(folder, `${path.basename(folder)}.java`)],
        {cwd: folder, env: {...process.env, SERVER_URL: url}, stdio: 'ignore'}));
    }
  } else if (message.type === 'BotListUpdate') {
    connected = message.bots;
    console.log(`${connected.length} of ${bots.length} bots connected`);
    startWhenReady();
  } else if (message.type === 'GameStartedEventForObserver') {
    console.log('Battle started');
  } else if (/^Game(Ended|Aborted)/.test(message.type)) {
    console.log(message.type);
    running = false;
    setTimeout(startWhenReady, 3000);
  }
};
socket.onclose = stop;
