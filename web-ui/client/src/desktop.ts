import type {ServerAddress} from './connection.js';

/** A recording that the Swing client plays. */
export interface OfferedRecording {
  /** Another number means another recording, or the same one played again. */
  number: number;
  name: string;
}

/** Where the Swing client is in the recording, counted in turns from its beginning. */
export interface ReplayPosition {
  turn: number;
  paused: boolean;
}

/** What the Swing client tells the page. */
type DesktopMessage =
  | {type: 'hello'; page: number; server: ServerAddress; recording?: OfferedRecording}
  /** The Swing client uses another server from now on. */
  | {type: 'server'; server: ServerAddress}
  /** The Swing client plays another recording, or none. */
  | {type: 'recording'; recording?: OfferedRecording}
  /** Another place shows the battle, or wants to. It is the last message. */
  | {type: 'rest'};

export interface DesktopListener {
  /** What there is to show: the recording if there is one, or else the battles on the server. It is told again after every change. */
  onChoice(server: ServerAddress, recording: OfferedRecording | undefined): void;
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
  private server?: ServerAddress;
  private recording?: OfferedRecording;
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

  /** Asks to show the live battle on this page and nowhere else. */
  async show() {
    if (this.page === undefined) return;
    await this.send(`show?page=${this.page}`, 'POST').catch(() => undefined); // `follow` finds out if it is gone
  }

  /** The content of a recording, or nothing if the Swing client no longer plays it. */
  async read({number}: OfferedRecording): Promise<Blob | undefined> {
    const response = await this.send(`recording?number=${number}`, 'GET').catch(() => undefined);
    return response?.ok ? response.blob() : undefined;
  }

  /** Asks to play a recording on this page and nowhere else, and gets the place to go on from unless it is too late. */
  async take({number}: OfferedRecording): Promise<ReplayPosition | undefined> {
    if (this.page === undefined) return undefined;
    const response = await this.send(`show?page=${this.page}&recording=${number}`, 'POST').catch(() => undefined);
    return response?.status === 200 ? await response.json() as ReplayPosition : undefined;
  }

  /** Tells how far the page has come, so that the Swing client can go on from there. It also arrives when the page is being closed. */
  tellReached({number}: OfferedRecording, {turn, paused}: ReplayPosition) {
    if (this.page === undefined) return;
    void fetch(`reached?page=${this.page}&recording=${number}&turn=${turn}&paused=${paused}`,
      {method: 'POST', headers: this.headers(), keepalive: true}).catch(() => undefined);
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
        await this.listen(visit, response.body, () => {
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
    return fetch(path, {method, signal, headers: this.headers(), cache: 'no-store'});
  }

  private headers() {
    return {Authorization: `Bearer ${this.key}`};
  }

  /** One message on each line. Empty lines show that the Swing client is still there. */
  private async listen(visit: number, body: ReadableStream<Uint8Array>, onMessage: () => void) {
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
        this.server = message.server;
        this.recording = message.recording;
        this.listener.onChoice(this.server, this.recording);
        break;
      case 'server':
        this.server = message.server;
        this.listener.onChoice(this.server, this.recording);
        break;
      case 'recording':
        this.recording = message.recording;
        if (this.server) this.listener.onChoice(this.server, this.recording);
        break;
      case 'rest':
        this.rest();
        this.listener.onRest();
        break;
    }
  }
}
