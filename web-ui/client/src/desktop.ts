import type {ServerAddress} from './connection.js';

/** What the Swing client tells the page. */
type DesktopMessage =
  | {type: 'hello'; page: number; server: ServerAddress}
  /** The Swing client uses another server from now on. */
  | {type: 'server'; server: ServerAddress}
  /** Another place shows the battle, or wants to. It is the last message. */
  | {type: 'rest'};

export interface DesktopListener {
  onServer(server: ServerAddress): void;
  onRest(): void;
  /** The Swing client has been closed. */
  onGone(): void;
}

const KEY = 'tank-royale-key';
const RETRY_MILLIS = 1000;
const MAX_ATTEMPTS = 5;

/**
 * The connection to the Swing client that opened the page. It gives the address of the server, and as long as it is open
 * the Swing client knows that the page is there. A page that rests has no connection until it is resumed. The key in the address of the page proves that the page may ask.
 */
export class Desktop {
  private page?: number;
  /** Changes when the page begins to rest or stops resting, so that what was under way before it ends. */
  private visit = 0;
  private session?: AbortController;
  private readonly key: string | null;

  constructor(private readonly listener: DesktopListener) {
    const key = location.hash.slice(1);
    if (key) {
      sessionStorage.setItem(KEY, key); // so that the page can be loaded again
      history.replaceState(null, '', location.pathname + location.search);
    }
    this.key = key || sessionStorage.getItem(KEY);
    void this.follow(this.visit);
  }

  /** The page was opened from the Swing client. */
  get isKnown() {
    return this.key !== null;
  }

  /** Asks to show the battle on this page and nowhere else. */
  async show() {
    if (this.page === undefined) return;
    await this.send(`show?page=${this.page}`, 'POST').catch(() => undefined); // `follow` finds out if it is gone
  }

  /** Leaves the Swing client, which then shows the battle itself. */
  rest() {
    this.visit++;
    this.page = undefined;
    this.session?.abort();
  }

  /** Connects again after a rest. */
  resume() {
    this.rest();
    void this.follow(this.visit);
  }

  private async follow(visit: number) {
    for (let attempt = 0; attempt < MAX_ATTEMPTS && this.key; attempt++) {
      try {
        this.session = new AbortController();
        const response = await this.send('session', 'GET', this.session.signal);
        if (visit !== this.visit) return void response.body?.cancel().catch(() => undefined);
        if (!response.ok || !response.body) break;
        await this.read(visit, response.body, () => {
          attempt = 0;
        });
      } catch {
        // Closed, or the computer has been asleep.
      }
      if (visit !== this.visit) return;
      this.page = undefined;
      await new Promise(resolve => setTimeout(resolve, RETRY_MILLIS));
      if (visit !== this.visit) return;
    }
    this.listener.onGone();
  }

  private send(path: string, method: string, signal?: AbortSignal) {
    return fetch(path, {method, signal, headers: {Authorization: `Bearer ${this.key}`}, cache: 'no-store'});
  }

  /** One message on each line. Empty lines show that the Swing client is still there. */
  private async read(visit: number, body: ReadableStream<Uint8Array>, onMessage: () => void) {
    const reader = body.pipeThrough(new TextDecoderStream() as ReadableWritablePair<string, Uint8Array>).getReader();
    let unread = '';
    for (;;) {
      const {done, value} = await reader.read();
      if (done) return;
      const lines = (unread + value).split('\n');
      unread = lines.pop()!;
      for (const line of lines.filter(text => text.trim())) {
        if (visit === this.visit) {
          onMessage();
          this.receive(JSON.parse(line) as DesktopMessage);
        }
        if (visit !== this.visit) return void reader.cancel().catch(() => undefined);
      }
    }
  }

  private receive(message: DesktopMessage) {
    switch (message.type) {
      case 'hello':
        this.page = message.page;
        this.listener.onServer(message.server);
        break;
      case 'server':
        this.listener.onServer(message.server);
        break;
      case 'rest':
        this.rest();
        this.listener.onRest();
        break;
    }
  }
}
