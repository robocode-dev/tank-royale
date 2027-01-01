// Starts a battle with the command line and opens the address from `battle status` in a real browser.
// Build the command line and the Java sample bots first: gradlew :cli:fatJar :sample-bots:java:build
//
//   node scripts/check-command-line.mjs [chrome | msedge]
import {execFileSync} from 'node:child_process';
import {mkdtempSync, mkdirSync, readdirSync, rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {fileURLToPath} from 'node:url';
import path from 'node:path';
import {chromium} from 'playwright-core';

const root = fileURLToPath(new URL('../../../', import.meta.url));
const libs = path.join(root, 'cli/build/libs');
const jar = path.join(libs, readdirSync(libs).filter(name => /^robocode-tankroyale-cli-[\d.]+\.jar$/.test(name)).sort().at(-1));
const bots = ['Corners', 'Fire'].map(name => path.join(root, 'sample-bots/java/build/archive', name));
const home = mkdtempSync(path.join(tmpdir(), 'cli-check-'));
const env = {...process.env, TANK_ROYALE_CLI_HOME: home, TANK_ROYALE_CLI_IDLE_SECONDS: '5'};

/** Runs one command. A command that did not go well ends with another exit code, and its answer is as good. */
function cli(...args) {
  try {
    return JSON.parse(execFileSync('java', ['-jar', jar, ...args], {env, encoding: 'utf8'}));
  } catch (error) {
    return JSON.parse(error.stdout);
  }
}

let failures = 0;
function check(what, isRight) {
  if (!isRight) failures++;
  console.log(`  ${isRight ? 'ok    ' : 'FAILED'} ${what}`);
}

mkdirSync('out', {recursive: true});
const browser = await chromium.launch({channel: process.argv[2] ?? 'msedge', args: ['--enable-gpu', '--ignore-gpu-blocklist']});
try {
  check('the battle starts', cli('battle', 'start', '--tps', '30', ...bots).outcome === 'started');
  const {battle} = cli('battle', 'status');
  check('the status gives an address to watch the battle at', Boolean(battle.watch?.url));
  check('the answer does not carry the secret of the server', !JSON.stringify(battle).includes('secret'));

  const page = await (await browser.newContext({viewport: {width: 1440, height: 900}, locale: 'en-US'})).newPage();
  const problems = [];
  page.on('pageerror', error => problems.push(error.message));
  await page.goto(battle.watch.url);
  await page.waitForFunction(() => document.querySelectorAll('.bot').length > 1, null, {timeout: 15000}).catch(() => {});
  check('the page shows the bots of the battle', await page.locator('.bot').count() === 2);
  const turn = async () => Number((await page.textContent('#turn')).replace(/\D/g, ''));
  const before = await turn();
  await page.waitForTimeout(1500);
  check('the turns go on', await turn() > before);
  check('the key is gone from the address bar', !page.url().includes('#'));
  check('the page has no errors', problems.length === 0);
  if (problems.length) console.log(problems.join('\n'));
  await page.screenshot({path: 'out/command-line.png'});

  // A page without the key gets the files, but not the battle.
  const stranger = await (await browser.newContext()).newPage();
  await stranger.goto(battle.watch.url.split('#')[0]);
  await stranger.waitForTimeout(2500);
  check('a page without the key shows no bots', await stranger.locator('.bot').count() === 0);

  check('the battle stops', cli('battle', 'stop').outcome === 'stopped');
} finally {
  await browser.close();
  cli('battle', 'stop');
  rmSync(home, {recursive: true, force: true, maxRetries: 20, retryDelay: 500});
}
console.log(failures ? `${failures} failed` : 'All passed');
process.exit(failures ? 1 : 0);
