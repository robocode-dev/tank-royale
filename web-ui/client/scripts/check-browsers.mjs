// Tries the built web client in real browsers on a real battle, and leaves pictures in `out`.
// Build the web client, the server and the Java sample bots first.
//
//   node scripts/check-browsers.mjs [chrome | msedge | path of a Chrome or Firefox made for Playwright ...]
import {gzipSync} from 'node:zlib';
import {fork} from 'node:child_process';
import {mkdirSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {chromium, firefox} from 'playwright-core';
import {standIn} from './stand-in.mjs';

const browsers = process.argv.length > 2 ? process.argv.slice(2) : ['msedge'];
const PORT = 7698;
mkdirSync('out', {recursive: true});

const battle = fork(fileURLToPath(new URL('live-battle.mjs', import.meta.url)), [String(PORT), '0', '2'], {silent: true});
const recorded = record();
await new Promise(resolve => battle.stdout.on('data', text => String(text).includes('Battle started') && resolve()));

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

let failures = 0;
function check(what, isRight) {
  if (!isRight) failures++;
  console.log(`  ${isRight ? 'ok    ' : 'FAILED'} ${what}`);
}

async function tryBrowser(name) {
  const isFirefox = /firefox/i.test(name);
  const which = /[\\/]/.test(name) ? {executablePath: name} : {channel: name};
  const browser = isFirefox ? await firefox.launch(which)
    : await chromium.launch({...which, args: ['--enable-gpu', '--ignore-gpu-blocklist']});
  const label = isFirefox ? 'firefox' : which.channel ?? 'chrome';
  console.log(`${label} ${browser.version()}`);
  const desktop = await standIn({url: `ws://localhost:${PORT}`});
  const page = await (await browser.newContext({viewport: {width: 1440, height: 900}, locale: 'en-US'})).newPage();
  const problems = [];
  page.on('pageerror', error => problems.push(error.message));
  page.on('console', message => message.type() === 'error' && problems.push(message.text()));
  const picture = what => page.screenshot({path: `out/${label}-${what}.png`});
  const turn = async () => Number((await page.textContent('#turn')).replace(/\D/g, ''));
  try {
    await page.goto(desktop.address);
    await page.waitForFunction(() => document.querySelectorAll('.bot').length > 1, null, {timeout: 15000});
    check('the page takes over the battle', desktop.isPageShowing());
    check('the names are right', /Corners|Crazy|Fire|Bot|Walls/.test(await page.textContent('.bot b')));
    const before = await turn();
    await page.waitForTimeout(2000);
    check('the battle moves on', await turn() !== before);
    await picture('top');
    await page.click('[data-camera=side]');
    await page.waitForTimeout(1500);
    await picture('side');
    await page.click('.bot >> nth=0');
    await page.click('[data-camera=follow]');
    await page.waitForTimeout(1500);
    await picture('follow');
    check('a click starts the sound', await page.isHidden('#sound-help'));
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

    const turns = recorded.filter(line => line.includes('"TickEventForObserver"')).length;
    await page.setInputFiles('#file', {name: 'check.battle.gz', mimeType: 'application/gzip', buffer: gzipSync(recorded.join(''))});
    await page.waitForSelector('#playback:visible');
    check('a recording is played', await page.textContent('#mode') === 'REPLAY' && Number(await page.getAttribute('#timeline', 'max')) === turns - 1);
    await page.waitForFunction(() => document.querySelectorAll('.bot').length > 1);
    await page.waitForTimeout(1500);
    check('the recording moves on', await turn() > 20);
    check('the Swing client shows the live battle again', !desktop.isPageShowing());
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
    await page.waitForTimeout(100);
    check('an arrow key steps', await turn() === stopped + 1);
    await picture('recording');
    await page.click('#to-desktop');
    await page.waitForSelector('#cover', {state: 'hidden'});
    check('the page shows the live battle again', desktop.isPageShowing() && await page.textContent('#mode') === 'LIVE');
    await page.setViewportSize({width: 420, height: 800});
    await page.waitForTimeout(500);
    await picture('narrow');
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

for (const browser of browsers) await tryBrowser(browser);
process.exit(failures ? 1 : 0);
