import { RuntimeAdapter } from "./RuntimeAdapter.js";
import { WebSocketLike } from "./WebSocketLike.js";
import type WsWebSocket from "ws";

type WebSocketConstructor = new (url: string) => WsWebSocket;

// Not written in the import itself, as tools that build for the browser would then look for a library they do not need.
const WEB_SOCKET_LIBRARY: string = "ws";

let webSocketConstructor: WebSocketConstructor | null = null;

/**
 * Loads the `ws` library. It is not one of Node's own modules, so it is loaded with `import`, which finds it from this
 * package in both forms of the package. Must be awaited before `createWebSocket()`.
 */
export async function initNodeRuntime(): Promise<void> {
  if (webSocketConstructor || typeof process === "undefined" || process.env === undefined) return;
  let ws: unknown;
  try {
    ws = await import(/* @vite-ignore */ /* webpackIgnore: true */ WEB_SOCKET_LIBRARY);
  } catch (err) {
    throw new Error(`The "ws" library could not be loaded. Install it with: npm install ws. ${String(err)}`);
  }
  webSocketConstructor = (ws as { default: WebSocketConstructor }).default;
}

/**
 * Gives one of Node's own modules at once. The constructor of a bot needs that, as it cannot wait for an `import`.
 * `import.meta` must not be used to get it, because it is a syntax error in the CommonJS form of the package.
 */
function nodeModule(id: "node:fs"): typeof import("node:fs") {
  if (typeof process.getBuiltinModule === "function") return process.getBuiltinModule(id);
  return require(id); // before Node.js 22.3, where only CommonJS can do it
}

/**
 * RuntimeAdapter implementation for Node.js.
 * Uses the `ws` library for WebSocket, `process.env` for environment variables,
 * and `process.exit()` for termination.
 */
export class NodeRuntimeAdapter implements RuntimeAdapter {
  createWebSocket(url: string): WebSocketLike {
    if (!webSocketConstructor) {
      throw new Error("[BOT-API] Node runtime not initialized. Ensure start() was called.");
    }
    const ws = new webSocketConstructor(url);
    // The `ws` library emits events via EventEmitter; wrap it to match WebSocketLike.
    const wrapper: WebSocketLike = {
      onopen: null,
      onclose: null,
      onerror: null,
      onmessage: null,
      get readyState() {
        return ws.readyState;
      },
      send(data: string) {
        ws.send(data);
      },
      close() {
        ws.close();
      },
    };
    ws.on("open", (event: unknown) => wrapper.onopen?.(event));
    ws.on("close", (code: number, reason: Buffer) => wrapper.onclose?.({ code, reason: reason.toString() }));
    ws.on("error", (event: unknown) => wrapper.onerror?.(event));
    ws.on("message", (data: Buffer | string) => {
      try {
        wrapper.onmessage?.({ data: data.toString() });
      } catch (err) {
        console.error("[BOT-API] Error handling WebSocket message:", err);
      }
    });
    return wrapper;
  }

  getEnvVar(name: string): string | undefined {
    return process.env[name];
  }

  exit(code: number): void {
    process.exit(code);
  }

  setExitCode(code: number): void {
    process.exitCode = code;
  }

  readFile(path: string): string | undefined {
    try {
      return nodeModule("node:fs").readFileSync(path, "utf8");
    } catch {
      return undefined;
    }
  }
}
