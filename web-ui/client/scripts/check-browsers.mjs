// Tries the built web client in real browsers on a real battle, and leaves pictures in `out`.
// Build the web client, the server and the Java sample bots first.
//
//   node scripts/check-browsers.mjs [chrome | msedge | firefox | webkit | path of a Chrome or Firefox made for Playwright ...]
//
// `firefox` and `webkit` are the ones Playwright has installed (`npx playwright-core install firefox webkit`). WebKit is
// the engine of Safari, so it is the nearest to Safari that runs without a person, also on Windows and Linux.
import {gzipSync} from 'node:zlib';
import {fork} from 'node:child_process';
import {mkdirSync} from 'node:fs';
import {connect} from 'node:net';
import {createServer} from 'node:tls';
import {fileURLToPath} from 'node:url';
import {chromium, firefox, webkit} from 'playwright-core';
import {makeCertificate} from './certificate.mjs';
import {standIn} from './stand-in.mjs';

const browsers = process.argv.length > 2 ? process.argv.slice(2) : ['msedge'];
const PORT = 7698;
mkdirSync('out', {recursive: true});

const battle = fork(fileURLToPath(new URL('live-battle.mjs', import.meta.url)), [String(PORT), '0', '2'], {silent: true});
const recorded = record();
await new Promise((resolve, reject) => {
  battle.stdout.on('data', text => String(text).includes('Battle started') && resolve());
  // Without this the check waits for ever, for example when the server of an earlier run still had the port.
  battle.on('exit', () => reject(new Error('The battle ended before it had started.')));
});

/** Follows the battle as an observer and keeps the messages, as the recorder does. */
function record() {
  const lines = [];
  const connect = () => {
    const socket = new WebSocket(`ws://localhost:${PORT}`);
    socket.onerror = () => setTimeout(connect, 200);
    socket.onmessage = ({data}) => {
      const {type, sessionId} = JSON.parse(data);
      if (type === 'ServerHandshake') {
        socket.send(JSON.stringify({type: 'ObserverHandshake', sessionId, name: 'Check', version: '1'}));
      } else if (/^(Game(Started|Ended)|Round(Started|Ended)|Tick)Event/.test(type)) {
        lines.push(`${data}\n`);
      }
    };
  };
  connect();
  return lines;
}

/** Lets every bot write ten lines in every turn, which is more than most do. */
function talk(line) {
  if (!line.includes('"TickEventForObserver"')) return line;
  const tick = JSON.parse(line);
  for (const bot of tick.botStates) {
    bot.stdOut = Array.from({length: 10}, (_, index) => `\x1b[3${index % 8}mturn ${tick.turnNumber} line ${index}\x1b[0m of ${bot.name}\n`).join('');
  }
  return `${JSON.stringify(tick)}\n`;
}

// A proxy provides the encryption for the server, which knows nothing about it.
const encrypting = createServer(makeCertificate(), client => {
  const server = connect(PORT, 'localhost');
  client.pipe(server).pipe(client);
  for (const socket of [client, server]) socket.on('error', () => [client, server].forEach(one => one.destroy()));
});
encrypting.on('tlsClientError', () => {}); // a browser that does not trust the certificate
await new Promise(resolve => encrypting.listen(0, resolve));

let failures = 0;
function check(what, isRight) {
  if (!isRight) failures++;
  console.log(`  ${isRight ? 'ok    ' : 'FAILED'} ${what}`);
}

async function tryBrowser(name) {
  const isFirefox = /firefox/i.test(name);
  const isWebKit = /webkit/i.test(name);
  const hasPath = /[\\/]/.test(name);
  // A bare `firefox` or `webkit` is the one Playwright has installed. Other bare names are browsers of the computer.
  const which = hasPath ? {executablePath: name} : isFirefox || isWebKit ? {} : {channel: name};
  const browser = isWebKit ? await webkit.launch(which) : isFirefox ? await firefox.launch(which)
    : await chromium.launch({...which, args: ['--enable-gpu', '--ignore-gpu-blocklist']});
  const label = isWebKit ? 'webkit' : isFirefox ? 'firefox' : which.channel ?? 'chrome';
  console.log(`${label} ${browser.version()}`);
  const desktop = await standIn({url: `ws://localhost:${PORT}`});
  const page = await (await browser.newContext({viewport: {width: 1440, height: 900}, locale: 'en-US'})).newPage();
  const problems = [];
  page.on('pageerror', error => problems.push(error.message));
  page.on('console', message => message.type() === 'error' && problems.push(message.text()));
  const picture = what => page.screenshot({path: `out/${label}-${what}.png`});
  const turn = async () => Number((await page.textContent('#turn')).replace(/\D/g, ''));
  try {
    const encrypted = Promise.all([tryEncrypted(browser, true), tryEncrypted(browser, false)]);
    await page.goto(desktop.address);
    // Playwright counts as a player who clicks as soon as it runs something on the page, so it only waits here.
    await page.waitForTimeout(3000);
    const asksForClick = await page.isVisible('#sound-help');
    // Playwright's WebKit for Windows and Linux has no sound for pages. Safari and Playwright's WebKit for macOS have.
    // It is asked after the look at the button, because asking counts as the player's first touch of the page.
    const hasSound = await page.evaluate(() => typeof AudioContext !== 'undefined');
    if (hasSound) check('a button asks for a click to hear the battle', asksForClick);
    else console.log('         this browser has no sound for pages, so the sound is not checked');
    await picture('silent');
    await page.waitForFunction(() => document.querySelectorAll('.bot').length > 1, null, {timeout: 15000});
    await encrypted;
    check('the page takes over the battle', desktop.isPageShowing());
    check('the names are right', /Corners|Crazy|Chatter|Fire|Bot|Walls/.test(await page.textContent('.bot b')));
    const before = await turn();
    await page.waitForTimeout(2000);
    check('the battle moves on', await turn() !== before);
    await picture('top');
    await page.click('[data-camera=side]');
    await page.waitForTimeout(1500);
    await picture('side');
    const chatter = page.locator('li', {hasText: 'Chatter'});
    await chatter.locator('.open-console').click();
    await page.waitForFunction(() => document.querySelectorAll('.lines .output').length > 20);
    const newest = () => page.textContent('.lines > div:last-child');
    const written = await newest();
    await page.waitForTimeout(500);
    const isAtEnd = () => page.evaluate(() => {
      const {scrollHeight, scrollTop, clientHeight} = document.querySelector('.lines');
      return scrollHeight - scrollTop - clientHeight < 2;
    });
    check('the console follows what the bot writes', await newest() !== written && await isAtEnd());
    await page.hover('.lines');
    await page.mouse.wheel(0, -400);
    await page.waitForTimeout(300);
    const topLine = () => page.evaluate(() => {
      const {x, y} = document.querySelector('.lines').getBoundingClientRect();
      return document.elementFromPoint(x + 80, y + 15).closest('.lines > div')?.textContent;
    });
    const read = await topLine();
    await page.waitForTimeout(700);
    check('what is being read does not move', read && await topLine() === read && !await isAtEnd());
    await picture('console');
    await page.focus('.lines');
    await page.keyboard.press('End');
    await page.waitForTimeout(400);
    check('the End key leads to the newest line', await isAtEnd() && await newest() !== read);
    const choose = (name, nth = 0) => page.locator('.console').nth(nth).locator('.tabs button', {hasText: name}).click();
    await choose('Events');
    await page.waitForFunction(() => document.querySelectorAll('details.event').length > 5);
    const events = page.locator('.listing:not([hidden]) .lines');
    await events.locator('details').last().locator('summary').click();
    await page.waitForTimeout(200);
    const place = () => events.evaluate(list => {
      const opened = list.querySelector('details[open]');
      return opened?.querySelector('dl') && opened.getBoundingClientRect().top;
    });
    const openedAt = await place();
    await page.waitForTimeout(1200);
    check('an event that is opened stays open and in place', openedAt && await place() === openedAt);
    await picture('events');
    await page.keyboard.press('End');
    const turnOf = () => events.locator('details').last().locator('.at').textContent();
    const last = await turnOf();
    await page.waitForFunction(before => [...document.querySelectorAll('details.event .at')].at(-1).textContent !== before, last);
    check('the End key leads to the newest event', true);
    await choose('Properties');
    const turnShown = () => page.textContent('.properties tr:nth-child(4) td');
    const turnThen = await turnShown();
    await page.waitForTimeout(400);
    check('the properties follow the battle', Number(await turnShown()) !== Number(turnThen));
    await picture('properties');
    await choose('Console');
    await page.click('.bot >> nth=0');
    await page.click('[data-camera=follow]');
    await page.waitForTimeout(1500);
    await picture('follow');
    if (hasSound) check('a click starts the sound', await page.isHidden('#sound-help'));
    const pace = await page.evaluate(() => new Promise(resolve => {
      const start = performance.now();
      let pictures = 0;
      const count = now => ++pictures && now - start > 2000 ? resolve(pictures / (now - start) * 1000) : requestAnimationFrame(count);
      requestAnimationFrame(count);
    }));
    console.log(`         ${pace.toFixed(0)} pictures per second`);
    await page.selectOption('#theme', 'light');
    await page.click('[data-camera=top]');
    await page.waitForTimeout(1200);
    await picture('light');
    desktop.showInSwing();
    await page.waitForSelector('#cover-button:visible');
    await picture('elsewhere');
    check('the page rests when the battle is shown in Swing', !desktop.isPageShowing());
    await page.click('#cover-button');
    await page.waitForSelector('#cover', {state: 'hidden'});
    check('the page shows the battle again', desktop.isPageShowing());

    const talkative = recorded.map(talk);
    const turns = recorded.filter(line => line.includes('"TickEventForObserver"')).length;
    await page.setInputFiles('#file', {name: 'check.battle.gz', mimeType: 'application/gzip', buffer: gzipSync(talkative.join(''))});
    await page.waitForSelector('#playback:visible');
    check('a recording is played', await page.textContent('#mode') === 'REPLAY' && Number(await page.getAttribute('#timeline', 'max')) === turns - 1);
    await page.waitForFunction(() => document.querySelectorAll('.bot').length > 1);
    await page.waitForTimeout(1500);
    check('the recording moves on', await turn() > 20);
    check('the Swing client shows the live battle again', !desktop.isPageShowing());
    for (const place of [0, 1, 2]) {
      const button = page.locator('.open-console').nth(place);
      if (await button.getAttribute('aria-pressed') === 'false') await button.click();
    }
    await page.waitForFunction(() => document.querySelectorAll('.console').length === 3);
    const {x, y, width, height} = await page.locator('#timeline').boundingBox();
    await page.mouse.move(x + width * 0.2, y + height / 2);
    await page.mouse.down();
    await page.evaluate(() => {
      window.pictureGaps = [];
      let last = performance.now();
      const note = now => { window.pictureGaps.push(now - last); last = now; requestAnimationFrame(note); };
      requestAnimationFrame(note);
    });
    await page.mouse.move(x + width * 0.75, y + height / 2, {steps: 60});
    const dragged = Number(await page.inputValue('#timeline'));
    // The picture comes a little after the timeline on a slow computer.
    for (let waited = 0; Math.abs(await turn() - dragged) >= 25 && waited < 2000; waited += 200) await page.waitForTimeout(200);
    check('the timeline follows the pointer', Math.abs(dragged / turns - 0.75) < 0.03 && Math.abs(await turn() - dragged) < 25);
    const slowest = await page.evaluate(() => Math.max(...window.pictureGaps.slice(1)));
    console.log(`         at most ${slowest.toFixed(0)} ms between two pictures while the timeline is dragged`);
    await page.mouse.up();
    await page.click('[data-camera=side]'); // the button has the focus now
    await page.keyboard.press('Space');
    await page.waitForTimeout(100); // it stops at the next whole turn
    const stopped = await turn();
    await page.waitForTimeout(300);
    check('the space bar pauses', await turn() === stopped);
    await page.keyboard.press('ArrowRight');
    await page.waitForTimeout(200);
    check('an arrow key steps', await turn() === stopped + 1);
    const consoleEnds = () => page.evaluate(() => [...document.querySelectorAll('.listing:not([hidden]) .lines')].map(({lastElementChild}) => lastElementChild.textContent));
    const areAtTurn = ends => ends.length === 3 && ends.some(end => end.includes('line 9'))
      && ends.every(end => end.includes(`turn ${stopped + 1} line 9`) || end.endsWith('destroyed'));
    // The consoles are filled in with the next picture, which a slow computer draws a little later.
    let ends = await consoleEnds();
    for (let waited = 0; !areAtTurn(ends) && waited < 3000; waited += 200) {
      await page.waitForTimeout(200);
      ends = await consoleEnds();
    }
    check('the consoles are at the turn that is shown', areAtTurn(ends));
    if (!areAtTurn(ends)) console.log(`         shown turn ${stopped + 1}, and the consoles end with: ${ends.map(end => JSON.stringify(end.slice(-60))).join(' | ')}`);
    for (const nth of [0, 1, 2]) {
      await choose('Events', nth);
      await page.locator('.console').nth(nth).locator('.kinds button').last().click(); // every turn, which is the most there can be
    }
    await page.waitForTimeout(300);
    check('the events are those until the turn that is shown', await page.evaluate(turn =>
      [...document.querySelectorAll('details.event:last-child .at')].every(({textContent}) => Number(textContent) <= turn), stopped + 1));
    await picture('recording');
    await page.mouse.move(x + width * (stopped / turns), y + height / 2);
    await page.mouse.down();
    await page.evaluate(() => { window.pictureGaps = []; });
    await page.mouse.move(x + width * 0.1, y + height / 2, {steps: 60});
    await page.mouse.move(x + width * 0.9, y + height / 2, {steps: 60});
    const gaps = await page.evaluate(() => window.pictureGaps.slice(1));
    await page.mouse.up();
    console.log(`         at most ${Math.max(...gaps).toFixed(0)} ms with three lists of events, and ${(1000 * gaps.length / gaps.reduce((sum, gap) => sum + gap, 0)).toFixed(0)} pictures per second`);
    await page.click('#to-desktop');
    await page.waitForSelector('#cover', {state: 'hidden'});
    check('the page shows the live battle again', desktop.isPageShowing() && await page.textContent('#mode') === 'LIVE');
    // Another battle may have begun in the meantime, and then the consoles are closed.
    await page.waitForTimeout(500);
    if (await page.isHidden('#consoles')) await page.click('.open-console >> nth=0');
    await page.setViewportSize({width: 420, height: 800});
    await page.waitForTimeout(500);
    await picture('narrow');
    const inside = await page.evaluate(() => ['standing', 'consoles', 'canvas'].every(id => {
      const {left, right} = document.getElementById(id).getBoundingClientRect();
      return left >= 0 && right <= innerWidth && right - left > innerWidth * 0.9;
    }));
    check('everything fits in a narrow window', inside);
    desktop.close();
    check(`no errors${problems.map(problem => `\n         ${problem}`).join('')}`, !problems.length);
  } catch (error) {
    check(error.message, false);
    await picture('failed');
  } finally {
    desktop.close();
    await browser.close();
  }
}

/** Opens the page with a server behind the encrypting proxy. */
async function tryEncrypted(browser, isTrusted) {
  const desktop = await standIn({url: `wss://localhost:${encrypting.address().port}/tankroyale`});
  const context = await browser.newContext({locale: 'en-US', ignoreHTTPSErrors: isTrusted});
  try {
    const page = await context.newPage();
    await page.goto(desktop.address);
    if (isTrusted) {
      await page.waitForFunction(() => document.querySelectorAll('.bot').length > 1, null, {timeout: 15000});
      check('a battle over an encrypted connection is shown', true);
    } else {
      await page.waitForFunction(() => /certificate/.test(document.getElementById('cover-help').textContent), null, {timeout: 15000});
      check('a certificate that is not trusted is named as a possible reason, and there is no battle', await page.locator('.bot').count() === 0);
    }
  } catch (error) {
    check(`${isTrusted ? 'trusted' : 'untrusted'} encrypted connection: ${error.message}`, false);
  } finally {
    desktop.close();
    await context.close();
  }
}

for (const browser of browsers) await tryBrowser(browser);
// On Windows the battle gets no chance to stop its server and bots when this script just ends.
await new Promise(resolve => {
  battle.on('exit', resolve);
  battle.disconnect();
});
process.exit(failures ? 1 : 0);
