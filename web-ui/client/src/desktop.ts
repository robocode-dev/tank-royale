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
  private isResting = false;
  private readonly key: string | null;

  constructor(private readonly listener: DesktopListener) {
    const key = location.hash.slice(1);
    if (key) {
      sessionStorage.setItem(KEY, key); // so that the page can be loaded again
      history.replaceState(null, '', location.pathname + location.search);
    }
    this.key = key || sessionStorage.getItem(KEY);
    void this.follow();
  }

  /** Asks to show the battle on this page and nowhere else. */
  async show() {
    if (this.page === undefined) return;
    await this.send(`show?page=${this.page}`, 'POST').catch(() => undefined); // `follow` finds out if it is gone
  }

  /** Connects again after a rest. */
  resume() {
    if (!this.isResting) return;
    this.isResting = false;
    void this.follow();
  }

  private async follow() {
    for (let attempt = 0; attempt < MAX_ATTEMPTS && this.key; attempt++) {
      try {
        const response = await this.send('session', 'GET');
        if (!response.ok || !response.body) break;
        await this.read(response.body, () => {
          attempt = 0;
        });
      } catch {
        // Closed, or the computer has been asleep.
      }
      this.page = undefined;
      if (this.isResting) return;
      await new Promise(resolve => setTimeout(resolve, RETRY_MILLIS));
    }
    this.listener.onGone();
  }

  private send(path: string, method: string) {
    return fetch(path, {method, headers: {Authorization: `Bearer ${this.key}`}, cache: 'no-store'});
  }

  /** One message on each line. Empty lines show that the Swing client is still there. */
  private async read(body: ReadableStream<Uint8Array>, onMessage: () => void) {
    const reader = body.pipeThrough(new TextDecoderStream() as ReadableWritablePair<string, Uint8Array>).getReader();
    let unread = '';
    for (;;) {
      const {done, value} = await reader.read();
      if (done) return;
      const lines = (unread + value).split('\n');
      unread = lines.pop()!;
      for (const line of lines.filter(text => text.trim())) {
        onMessage();
        this.receive(JSON.parse(line) as DesktopMessage);
        if (this.isResting) return void reader.cancel().catch(() => undefined);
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
        this.isResting = true;
        this.listener.onRest();
        break;
    }
  }
}
