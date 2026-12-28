/**
 * Starts bots from the command line with the package as it is published, because the other tests run the source and cannot
 * see a fault in what is built from it. `npm test` builds the package first.
 */
import { afterAll, afterEach, beforeAll, describe, expect, it } from "vitest";
import { execFileSync, execSync, spawn, type ChildProcess } from "node:child_process";
import { cpSync, mkdirSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync } from "node:fs";
import { createServer } from "node:net";
import { createServer as createTlsServer } from "node:tls";
import type { AddressInfo, Server } from "node:net";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { WebSocketServer } from "ws";
import { MockedServer } from "./test_utils/MockedServer.js";

const PROJECT = dirname(dirname(fileURLToPath(import.meta.url)));
const WAIT_MS = 15_000;
const NEVER_TELL = "the-secret-of-the-server";

type Form = "import" | "require";
const LOAD: Record<Form, string> = {
  import: 'import { Bot } from "@robocode.dev/tank-royale-bot-api";',
  require: 'const { Bot } = require("@robocode.dev/tank-royale-bot-api");',
};

let home: string;
let running: ChildProcess[] = [];
let servers: { stop(): unknown }[] = [];

/** Makes a folder with a bot, and a JSON file with its details if it is to have one. */
function makeBot(folder: string, form: Form, details?: object): string {
  const directory = join(home, folder);
  mkdirSync(directory, { recursive: true });
  const file = join(directory, form === "import" ? "TestBot.mjs" : "TestBot.cjs");
  writeFileSync(file, `${LOAD[form]}\nclass TestBot extends Bot {}\nnew TestBot().start();\n`);
  if (details) writeFileSync(join(directory, "TestBot.json"), JSON.stringify(details));
  return file;
}

/** Starts a bot in its own folder, with no other details about it than the given ones. */
function start(file: string, serverUrl: string, env: Record<string, string> = {}) {
  const others = Object.fromEntries(Object.entries(process.env).filter(([name]) => !/^(BOT|TEAM|SERVER|NODE)_/.test(name)));
  const child = spawn(process.execPath, [file], {
    cwd: dirname(file),
    env: { ...others, SERVER_URL: serverUrl, SERVER_SECRET: NEVER_TELL, ...env },
  });
  running.push(child);
  const bot = { out: "", err: "", exit: new Promise<number | null>(resolve => child.on("close", resolve)) };
  child.stdout.on("data", text => { bot.out += text; });
  child.stderr.on("data", text => { bot.err += text; });
  return bot;
}

async function startServer(): Promise<MockedServer> {
  const server = new MockedServer();
  await server.start();
  servers.push(server);
  return server;
}

/** Gives a port that nothing listens on. */
async function freePort(): Promise<number> {
  const server = createServer();
  await new Promise<void>(resolve => server.listen(0, resolve));
  const { port } = server.address() as AddressInfo;
  await new Promise(resolve => server.close(resolve));
  return port;
}

/** Makes a certificate for `localhost` that nobody trusts. The JDK that builds this project makes it. */
function makeCertificate() {
  const file = join(home, "key.p12");
  const passphrase = "for-the-test";
  const keytool = process.env.JAVA_HOME ? join(process.env.JAVA_HOME, "bin", "keytool") : "keytool";
  execFileSync(keytool, ["-genkeypair", "-keyalg", "EC", "-dname", "CN=localhost", "-ext", "san=dns:localhost",
    "-storetype", "PKCS12", "-alias", "server", "-keystore", file, "-storepass", passphrase], { stdio: "pipe" });
  return { pfx: readFileSync(file), passphrase };
}

beforeAll(() => {
  home = mkdtempSync(join(tmpdir(), "published-package-"));
  execSync(`npm pack --silent --pack-destination "${home}"`, { cwd: PROJECT, stdio: "pipe" });
  const archive = readdirSync(home).find(name => name.endsWith(".tgz"))!;
  execFileSync("tar", ["-xzf", archive], { cwd: home });
  const modules = join(home, "node_modules");
  cpSync(join(home, "package"), join(modules, "@robocode.dev", "tank-royale-bot-api"), { recursive: true });
  cpSync(join(PROJECT, "node_modules", "ws"), join(modules, "ws"), { recursive: true });
}, 60_000);

afterEach(async () => {
  for (const child of running) child.kill();
  running = [];
  for (const server of servers) await server.stop();
  servers = [];
});

afterAll(() => rmSync(home, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 }));

describe("TBA-137: a bot started from the command line joins with its own details", () => {
  for (const form of ["import", "require"] as const) {
    it(`Integration: Positive: reads the JSON file when the package is loaded with ${form}`, async () => {
      const server = await startServer();
      const file = makeBot(`json-${form}`, form, { name: "From the file", version: "1.2", authors: ["Somebody"] });
      start(file, server.serverUrl, { BOT_NAME: "From the environment" });

      expect(await server.awaitBotHandshake(WAIT_MS)).toBe(true);
      expect(server.getBotHandshake()).toMatchObject({ name: "From the file", version: "1.2", authors: ["Somebody"] });
    }, WAIT_MS * 2);

    it(`Integration: Positive: uses the environment when there is no file, with ${form}`, async () => {
      const server = await startServer();
      start(makeBot(`environment-${form}`, form), server.serverUrl,
        { BOT_NAME: "From the environment", BOT_VERSION: "1.0", BOT_AUTHORS: "Somebody" });

      expect(await server.awaitBotHandshake(WAIT_MS)).toBe(true);
      expect(server.getBotHandshake()).toMatchObject({ name: "From the environment" });
    }, WAIT_MS * 2);
  }
});

describe("TBA-138: a bot tells about its connection", () => {
  it("Integration: Positive: writes when it is connected and disconnected, and then ends", async () => {
    const server = await startServer();
    const bot = start(makeBot("connected", "import", { name: "A", version: "1", authors: ["B"] }), server.serverUrl);
    expect(await server.awaitBotHandshake(WAIT_MS)).toBe(true);
    await server.stop();

    expect(await bot.exit).toBe(0);
    expect(bot.out).toContain(`Connected to: ${server.serverUrl}`);
    expect(bot.out).toContain(`Disconnected from: ${server.serverUrl}`);
    expect(bot.err).toBe("");
  }, WAIT_MS * 2);

  it("Integration: Positive: writes when it is disconnected during a game", async () => {
    const server = await startServer();
    const bot = start(makeBot("during", "import", { name: "A", version: "1", authors: ["B"] }), server.serverUrl);
    expect(await server.awaitBotReady(WAIT_MS)).toBe(true);
    await server.stop();

    expect(await bot.exit).toBe(0);
    expect(bot.out).toContain(`Disconnected from: ${server.serverUrl}`);
  }, WAIT_MS * 2);

  for (const type of ["GameAbortedEvent", "GameEndedEventForBot"]) {
    it(`Integration: Positive: writes when it is disconnected after a game, with ${type}`, async () => {
      const server = new WebSocketServer({ port: 0 });
      servers.push({ stop: () => new Promise(resolve => server.close(resolve)) });
      server.on("connection", socket => {
        socket.send(JSON.stringify({ type: "ServerHandshake", sessionId: "1", name: "Test", variant: "Tank Royale", version: "1.7.0", gameTypes: [] }));
        socket.on("message", () => {
          socket.send(JSON.stringify({ type, numberOfRounds: 1, results: {
            rank: 1, survival: 0, lastSurvivorBonus: 0, bulletDamage: 0, bulletKillBonus: 0, ramDamage: 0, ramKillBonus: 0,
            totalScore: 0, firstPlaces: 1, secondPlaces: 0, thirdPlaces: 0,
          } }));
          setTimeout(() => socket.close(1001, "The server stops"), 500); // so that the game has ended for the bot
        });
      });
      const url = `ws://localhost:${(server.address() as AddressInfo).port}`;
      const bot = start(makeBot(`after-${type}`, "import", { name: "A", version: "1", authors: ["B"] }), url);

      expect(await bot.exit).toBe(0);
      expect(bot.out).toContain(`Disconnected from: ${url}, status code: 1001, reason: The server stops`);
      expect(bot.err).toBe("");
    }, WAIT_MS * 2);
  }

  it("Integration: Negative: writes why the server closed the connection", async () => {
    const server = new WebSocketServer({ port: 0 });
    servers.push({ stop: () => new Promise(resolve => server.close(resolve)) });
    server.on("connection", socket => {
      socket.send(JSON.stringify({ type: "ServerHandshake", sessionId: "1", name: "Test", variant: "Tank Royale", version: "1.7.0", gameTypes: [] }));
      socket.on("message", () => socket.close(1008, "Invalid secret")); // the bot's handshake
    });
    const url = `ws://localhost:${(server.address() as AddressInfo).port}`;
    const bot = start(makeBot("refused-by-server", "import", { name: "A", version: "1", authors: ["B"] }), url);

    await bot.exit;
    expect(bot.out).toContain(`Disconnected from: ${url}, status code: 1008, reason: Invalid secret`);
    expect(bot.out + bot.err).not.toContain(NEVER_TELL);
  }, WAIT_MS * 2);

  it("Integration: Negative: writes which detail is missing, and does not stay connected", async () => {
    const server = await startServer();
    const bot = start(makeBot("nameless", "import"), server.serverUrl);

    expect(await bot.exit).toBe(1);
    expect(bot.err).toContain("'name' is missing");
    expect(server.getBotHandshake()).toBeNull();
  }, WAIT_MS * 2);
});

describe("TBA-139: the process of a bot that cannot connect ends by itself", () => {
  for (const form of ["import", "require"] as const) {
    it(`Integration: Negative: ends with an error code when no server answers, with ${form}`, async () => {
      const bot = start(makeBot(`alone-${form}`, form), `ws://localhost:${await freePort()}`);
      expect(await bot.exit).toBe(1);
    }, WAIT_MS * 2);
  }

  it("Integration: Negative: ends with an error code when its details cannot be used", async () => {
    const tooLong = "x".repeat(200);
    const server = await startServer();
    const environment = start(makeBot("long-environment", "import"), server.serverUrl,
      { BOT_NAME: tooLong, BOT_VERSION: "1", BOT_AUTHORS: "A" });
    const file = start(makeBot("long-file", "import", { name: tooLong, version: "1", authors: ["A"] }), server.serverUrl);

    expect(await Promise.all([environment.exit, file.exit])).toEqual([1, 1]);
    expect(environment.err).toContain("'name' length exceeds");
    expect(file.err).toMatch(/Could not use TestBot\.json: .*'name' length exceeds/);
  }, WAIT_MS * 2);

  it("Integration: Negative: ends with an error code when the address cannot be used", async () => {
    const bot = start(makeBot("nowhere", "import"), "nonsense");
    expect(await bot.exit).toBe(1);
    expect(bot.err).toContain("nonsense");
  }, WAIT_MS * 2);
});

describe("RCV-003: a failed connection tells the address and the reason", () => {
  it("Integration: Negative: a server that does not answer", async () => {
    const url = `ws://localhost:${await freePort()}`;
    const bot = start(makeBot("refused", "import"), url);
    await bot.exit;
    expect(bot.err).toContain(`Connection error with ${url}: `);
    expect(bot.err).toContain("ECONNREFUSED");
    expect(bot.out + bot.err).not.toContain(NEVER_TELL);
  }, WAIT_MS * 2);

  it("Integration: Negative: a certificate that is not trusted", async () => {
    const server: Server = createTlsServer(makeCertificate()).on("tlsClientError", () => {});
    await new Promise<void>(resolve => server.listen(0, resolve));
    servers.push({ stop: () => new Promise(resolve => server.close(resolve)) });
    const url = `wss://localhost:${(server.address() as AddressInfo).port}`;
    const bot = start(makeBot("untrusted", "import"), url);

    expect(await bot.exit).toBe(1);
    expect(bot.err).toContain(`Connection error with ${url}: `);
    expect(bot.err).toContain("self-signed certificate");
    expect(bot.out + bot.err).not.toContain(NEVER_TELL);
  }, WAIT_MS * 2);
});
