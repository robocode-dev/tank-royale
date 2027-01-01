// Runs the same launches and cancellations on both ways to own a battle and prints what happened as JSON. Windows only.
// Build first: gradlew :server:jar :booter:jar :sample-bots:java:build, and `npm ci` in web-ui/client. Needs Java 17 and Edge.
//
//   node run-trial.mjs <JDK 17 home> [name of a WSL 2 distribution with curl, which is asked to call as another machine]
import {spawn, execFile} from 'node:child_process';
import {mkdtempSync, mkdirSync, readFileSync, writeFileSync, readdirSync, copyFileSync, rmSync} from 'node:fs';
import {createServer, request} from 'node:http';
import {createRequire} from 'node:module';
import {networkInterfaces, tmpdir} from 'node:os';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {promisify} from 'node:util';

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, '../../..');
const {chromium} = createRequire(path.join(root, 'web-ui/client/package.json'))('playwright-core');
const javaHome = process.argv[2];
const java = path.join(javaHome, 'bin/java.exe');
const temp = mkdtempSync(path.join(tmpdir(), 'who-owns-'));
const jar = (dir, name) => path.join(root, dir, readdirSync(path.join(root, dir)).filter(f => f.startsWith(name) && /-\d+\.\d+\.\d+-all\.jar$/.test(f)).sort().at(-1));
const serverJar = jar('server/build/libs', 'robocode-tankroyale-server'), booterJar = jar('booter/build/libs', 'robocode-tankroyale-booter');
const archive = path.join(root, 'sample-bots/java/build/archive');
const env = {...process.env, PATH: `${path.join(javaHome, 'bin')};${process.env.PATH}`};
const run = promisify(execFile);
const wait = ms => new Promise(resolve => setTimeout(resolve, ms));
async function until(what, test, limit = 20000) {
  const end = Date.now() + limit;
  for (;;) {
    const value = await test();
    if (value) return value;
    if (Date.now() > end) throw new Error(`Timed out: ${what}`);
    await wait(40);
  }
}
/** Changes the speed on the server itself, as a client beside the service does. */
const speed = (url, tps) => new Promise((resolve, reject) => {
  const socket = new WebSocket(url);
  socket.onerror = reject;
  socket.onmessage = ({data}) => {
    const {type, sessionId} = JSON.parse(data);
    if (type === 'ServerHandshake') {
      socket.send(JSON.stringify({type: 'ControllerHandshake', sessionId, name: 'Speed', version: '1', secret: 'control'}));
    } else if (type === 'BotListUpdate') {
      socket.send(JSON.stringify({type: 'ChangeTps', tps}));
      setTimeout(() => { socket.close(); resolve(); }, 200);
    }
  };
});
const alive = pid => { try { process.kill(pid, 0); return true; } catch { return false; } };

mkdirSync(path.join(temp, 'lib'));
const api = readdirSync(path.join(archive, 'lib')).filter(f => f.endsWith('.jar')).sort().at(-1);
copyFileSync(path.join(archive, 'lib', api), path.join(temp, 'lib', api));

/** A copy of a sample bot under a name of its own, so its processes can be told apart in the process list. */
function bot(sample, name) {
  const dir = path.join(temp, name);
  mkdirSync(dir);
  for (const type of ['java', 'json']) {
    writeFileSync(path.join(dir, `${name}.${type}`), readFileSync(path.join(archive, sample, `${sample}.${type}`), 'utf8').replace(new RegExp(`\\b${sample}\\b`, 'g'), name));
  }
  return dir;
}

/** Every process that runs one of these bots, as Windows lists them. */
async function processes(...names) {
  const {stdout} = await run('powershell', ['-NoProfile', '-Command',
    `@(Get-CimInstance Win32_Process -Filter "Name='java.exe' or Name='cmd.exe'" | Select-Object ProcessId,ParentProcessId,Name,CommandLine) | ConvertTo-Json -Compress`]);
  return JSON.parse(stdout).filter(p => names.some(n => p.CommandLine?.includes(`${n}.java`))).map(p => ({pid: p.ProcessId, parent: p.ParentProcessId, name: p.Name, bot: names.find(n => p.CommandLine.includes(`${n}.java`))}));
}

const gameSetup = (rounds, tps) => ({
  gameType: 'custom', isGameTypeLocked: false, arenaWidth: 800, isArenaWidthLocked: false, arenaHeight: 600, isArenaHeightLocked: false,
  minNumberOfParticipants: 2, isMinNumberOfParticipantsLocked: false, maxNumberOfParticipants: null, isMaxNumberOfParticipantsLocked: false,
  numberOfRounds: rounds, isNumberOfRoundsLocked: false, gunCoolingRate: 0.1, isGunCoolingRateLocked: false, maxInactivityTurns: 450,
  isMaxInactivityTurnsLocked: false, turnTimeout: 30000, isTurnTimeoutLocked: false, readyTimeout: 1000000, isReadyTimeoutLocked: false, defaultTurnsPerSecond: tps,
});

async function trial(mode, offset, browser) {
  const serverPort = 7810 + offset, port = 7820 + offset, foreignPort = 7830 + offset;
  const url = `ws://127.0.0.1:${serverPort}`, base = `http://127.0.0.1:${port}`;
  const suffix = mode === 'extended' ? 'Ext' : 'Sep';
  const A = `Corners${suffix}`, B = `Fire${suffix}`;
  const dirA = bot('Corners', A), dirB = bot('Fire', B);
  const children = [];
  const start = (args, options = {}) => { const c = spawn(java, args, {env, stdio: 'ignore', ...options}); children.push(c); return c; };
  /** A bot somebody else started: the trial, never the service. */
  const independent = (name, dir) => start(['-cp', '../lib/*', `${name}.java`], {cwd: dir, env: {...env, SERVER_URL: url, SERVER_SECRET: 'bots',
    BOT_NAME: name, BOT_VERSION: '1.0', BOT_AUTHORS: 'Trial'}});
  const service = () => start(['-cp', `${booterJar};${serverJar}`, path.join(here, 'SessionTrial.java'), mode, String(port), url, 'control', 'bots', booterJar]);
  const post = (what, body = {}) => fetch(`${base}/${what}`, {method: 'POST', body: JSON.stringify(body)}).then(r => r.status);
  const status = () => fetch(`${base}/status`).then(r => r.json(), () => null);
  const reach = (...states) => until(`${mode} ${states}`, async () => { const s = await status(); return s && states.includes(s.state) && s; });
  const named = (s, name) => s.connected.filter(c => c.startsWith(`${name}@`)).map(c => c.split('@')[1]);
  const found = {};
  try {
    start(['-jar', serverJar, '-p', String(serverPort), '-c', 'control', '-b', 'bots']);
    await until('server', () => new Promise(resolve => { const s = new WebSocket(url); s.onopen = () => { s.close(); resolve(true); }; s.onerror = () => resolve(false); }));
    const ownA = independent(A, dirA);
    let owner = service();
    const first = await until('service and independent bot', async () => { const s = await status(); return s && named(s, A).length && s; });
    const addressA = named(first, A)[0];
    const page = await (await browser.newContext()).newPage();
    await page.goto(base);
    const mixed = {participants: [{address: addressA}, {folder: dirB}]};
    const independentKept = async () => ({processAlive: alive(ownA.pid), sameConnection: named(await status(), A).includes(addressA)});
    const settled = async () => { await until('owned bots gone', async () => !Object.keys((await status()).owned).length, 8000).catch(() => 0); await wait(300); return status(); };

    // 1. The agent starts, the page cancels before the launched bot has connected.
    await post('start', {...mixed, gameSetup: gameSetup(5, 30)});
    let s = await until('launch', async () => { const t = await status(); return Object.keys(t.owned).length && t; });
    const connectedAtCancel = named(s, B).length;
    await page.click('#stop');
    await reach('cancelled');
    s = await settled();
    await wait(1500); // a bot that was missed would connect by now
    found.cancelDuringStartup = {state: s.state, launchedHadConnected: connectedAtCancel > 0, independent: await independentKept(),
      launchedLeft: (await processes(B)).length, launchedConnectedAfter: named(await status(), B).length};

    // 2. The page starts, the agent cancels during play. Before that, somebody asks to stop the independent bot.
    found.pageStart = await page.evaluate(body => call('start', body), {...mixed, gameSetup: gameSetup(5, 30)});
    s = await reach('running');
    const second = await post('start', mixed);
    const tree = await processes(A, B);
    const copies = {independentConnections: named(s, A).length, launchedConnections: named(s, B).length};
    const refusal = await post('stop-bot', {pid: ownA.pid});
    await post('stop-bot-unchecked', {pid: ownA.pid});
    await wait(200);
    const booterSaid = (await status()).launcherLines.at(-1);
    await post('stop');
    await reach('cancelled');
    s = await settled();
    found.cancelDuringPlay = {state: s.state, secondStartRefused: second, ...copies, processesOfLaunchedBot: tree.filter(p => p.bot === B).map(p => p.name),
      stopIndependentThroughService: refusal, stopIndependentThroughBooter: booterSaid.replace(/\d+/, '<pid>'), independent: await independentKept(), launchedLeft: (await processes(B)).length};

    // 3. The same bot twice, once as the connected one and once launched, played to the end.
    await post('start', {participants: [{address: addressA}, {folder: dirA}], gameSetup: gameSetup(1, 30)});
    s = await reach('running');
    const both = named(s, A).length;
    await speed(url, -1);
    s = await reach('ended', 'failed', 'aborted');
    const end = await settled();
    await speed(url, 30);
    found.sameBotTwice = {state: s.state, copiesDuringBattle: both, resultRows: s.results?.length, independent: await independentKept(), copiesAfter: named(end, A).length};

    // 4. A stranger with the same name connects while the service waits for the bot it launched.
    const stranger = independent(B, dirB);
    await post('start', {...mixed, gameSetup: gameSetup(5, 30)});
    s = await reach('running', 'failed');
    const pick = {namedAlike: named(s, B).length, arrivalPicksAnotherBot: s.arrivalWouldPick !== s.processPicked};
    await post('stop');
    await reach('cancelled', 'failed');
    await settled();
    found.strangerDuringStartup = {...pick, strangerAlive: alive(stranger.pid), strangerConnected: named(await status(), B).length, launchedLeft: (await processes(B)).filter(p => p.pid !== stranger.pid).length};
    stranger.kill();

    // 5. Requests from elsewhere. None may start or stop anything.
    await until('stranger gone', async () => !named(await status(), B).length);
    const foreign = createServer((_, response) => response.setHeader('Content-Type', 'text/html').end('<title>Foreign</title>'));
    await new Promise(resolve => foreign.listen(foreignPort, '127.0.0.1', resolve));
    const other = await (await browser.newContext()).newPage();
    const answers = [];
    other.on('response', r => r.url().startsWith(`${base}/start`) && answers.push(r.status()));
    await other.goto(`http://localhost:${foreignPort}`);
    const body = {...mixed, gameSetup: gameSetup(5, 30)};
    const fetchRefused = await other.evaluate(([to, b]) => fetch(`${to}/start`, {method: 'POST', mode: 'no-cors', body: JSON.stringify(b)}).then(r => r.type, e => e.message), [base, body]);
    await other.evaluate(([to, b]) => { const f = document.createElement('form'); f.method = 'post'; f.enctype = 'text/plain'; f.action = `${to}/start`; f.append(Object.assign(document.createElement('input'), {name: JSON.stringify(b)})); document.body.append(f); f.submit(); }, [base, body]);
    await wait(700);
    const rebound = await new Promise(resolve => { const r = request({host: '127.0.0.1', port, path: '/start', method: 'POST', headers: {Host: `evil.example:${port}`}}, a => resolve(a.statusCode)); r.on('error', e => resolve(e.code)); r.end(JSON.stringify(body)); });
    // A page can open a web socket to any server. Without the secret it must get no control.
    const direct = await other.evaluate(to => new Promise(resolve => { const w = new WebSocket(to); let hello = false; w.onmessage = e => { const m = JSON.parse(e.data);
      if (m.type === 'ServerHandshake') { hello = true; w.send(JSON.stringify({type: 'ControllerHandshake', sessionId: m.sessionId, name: 'x', version: '1'})); } else resolve(`got ${m.type}`); };
      w.onclose = e => resolve(`${hello ? 'handshake seen, then ' : ''}closed: ${e.reason || e.code}`); setTimeout(() => resolve('open, nothing received'), 1500); }), url).catch(e => e.message);
    // The address other machines use. A server on all addresses is the control: it shows that the call itself gets through.
    const open = createServer((_, response) => response.end('open'));
    await new Promise(resolve => open.listen(foreignPort + 10, '0.0.0.0', resolve));
    const addresses = Object.entries(networkInterfaces()).flatMap(([name, all]) => all.filter(a => a.family === 'IPv4' && !a.internal).map(a => ({name, address: a.address})));
    const ask = async (at, to) => fetch(`http://${at}:${to}/status`, {signal: AbortSignal.timeout(2000)}).then(r => r.status, e => e.cause?.code ?? e.name);
    const outside = {ownNetworkAddress: {service: await ask(addresses[0].address, port), control: await ask(addresses[0].address, foreignPort + 10)}};
    const guest = process.argv[3], host = addresses.find(a => a.name.includes('WSL'))?.address;
    if (guest && host) {
      const curl = to => run('wsl', ['-d', guest, '--', 'curl', '-s', '-m', '3', '-o', '/dev/null', '-w', '%{http_code} %{errormsg}', `http://${host}:${to}/status`]).then(r => r.stdout, e => e.stdout);
      [outside.otherMachine] = await Promise.all([Promise.all([curl(port), curl(foreignPort + 10)]).then(([service, control]) => ({service, control}))]);
    }
    open.close();
    open.closeAllConnections();
    found.fromElsewhere = {...outside, foreignFetchSeesOnly: fetchRefused, serviceAnsweredForeignPage: answers, foreignHostName: rebound, foreignPageToGameServerWithoutSecret: direct, stateAfter: (await status()).state, launched: Object.keys((await status()).owned).length};
    foreign.close();

    // 6. The owner is killed during play, as by the task manager. Nothing in it gets to clean up.
    await post('start', {...mixed, gameSetup: gameSetup(5, 30)});
    await reach('running');
    owner.kill('SIGKILL');
    await until('owner gone', () => !alive(owner.pid));
    await wait(2500);
    const left = (await processes(B));
    found.ownerKilled = {launchedLeft: left.map(p => p.name), independentAlive: alive(ownA.pid)};
    for (const p of left) await run('taskkill', ['/PID', String(p.pid), '/T', '/F']).catch(() => 0);

    // 7. Only with a booter of its own: the booter is killed, the owner lives.
    if (mode === 'separate') {
      owner = service();
      const t = await until('new service', async () => { const u = await status(); return u && named(u, A).length && u; });
      await post('start', {...mixed, gameSetup: gameSetup(5, 30)});
      await reach('running');
      process.kill(t.booterPid, 'SIGKILL');
      await wait(2500);
      const rest = await processes(B);
      found.booterKilled = {launchedLeft: rest.map(p => p.name), independentAlive: alive(ownA.pid), serviceSays: (await status()).state};
      for (const p of rest) await run('taskkill', ['/PID', String(p.pid), '/T', '/F']).catch(() => 0);
    }
  } catch (error) {
    found.error = `${error.stack}\n${JSON.stringify(await status())}`;
  } finally {
    for (const child of children.reverse()) child.kill();
    await wait(1500);
    found.leftAtTheEnd = (await processes(A, B)).length;
  }
  return found;
}

const browser = await chromium.launch({channel: 'msedge'});
const began = Date.now();
const [extended, separate] = await Promise.all([trial('extended', 0, browser), trial('separate', 1, browser)]);
console.log(JSON.stringify({edge: browser.version(), seconds: Math.round((Date.now() - began) / 1000), extended, separate}, null, 2));
await browser.close();
rmSync(temp, {recursive: true, force: true});
