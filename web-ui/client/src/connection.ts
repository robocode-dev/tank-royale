import type {ServerMessage} from './protocol.js';

export interface ServerAddress {
  url: string;
  secret?: string;
}

/** `refused` means that the server did not accept the secret, so trying again has no use. */
export type ConnectionState = 'connecting' | 'connected' | 'lost' | 'refused';

export interface ConnectionListener {
  onState(state: ConnectionState): void;
  onMessage(message: ServerMessage): void;
}

const RETRY_MILLIS = 2000;
const POLICY_VIOLATION = 1008;

/** Follows the battles on a server as an observer. It connects again by itself until it is closed. */
export class Connection {
  private socket?: WebSocket;
  private retry?: ReturnType<typeof setTimeout>;
  private isClosed = false;

  constructor(private readonly address: ServerAddress, private readonly listener: ConnectionListener) {
    this.connect();
  }

  close() {
    this.isClosed = true;
    clearTimeout(this.retry);
    this.socket?.close();
  }

  private connect() {
    this.listener.onState('connecting');
    const socket = new WebSocket(this.address.url);
    this.socket = socket;
    let isAccepted = false;
    socket.onmessage = ({data}) => {
      if (this.isClosed || typeof data !== 'string') return;
      const message = JSON.parse(data) as ServerMessage;
      if (message.type === 'ServerHandshake') {
        socket.send(JSON.stringify({
          type: 'ObserverHandshake',
          sessionId: message.sessionId,
          name: 'Robocode Tank Royale web client',
          version: '1',
          secret: this.address.secret,
        }));
      } else if (!isAccepted) {
        // The server answers with its list of bots when it accepts the secret, and closes the connection if not.
        isAccepted = true;
        this.listener.onState('connected');
      }
      this.listener.onMessage(message);
    };
    socket.onclose = ({code}) => {
      if (this.isClosed) return;
      if (code === POLICY_VIOLATION) {
        this.listener.onState('refused');
        return;
      }
      this.listener.onState('lost');
      this.retry = setTimeout(() => this.connect(), RETRY_MILLIS);
    };
  }
}
