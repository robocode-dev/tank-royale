import { BotEvent } from "./BotEvent.js";

/** Event occurring when a team message has been received from a teammate. */
export class TeamMessageEvent extends BotEvent {
  /**
   * The message as the teammate sent it: a text is the same text, and an object is a plain object with the same content.
   * A {@link TeamMessageBatch} holds the messages of a batch. It is not JSON text, so do not call `JSON.parse` on it,
   * unless the teammate sent the text made by `JSON.stringify`.
   */
  readonly message: unknown;
  /** The ID of the teammate that sent the message. */
  readonly senderId: number;

  constructor(turnNumber: number, message: unknown, senderId: number) {
    super(turnNumber);
    if (message === null || message === undefined) {
      throw new Error("message cannot be null");
    }
    this.message = message;
    this.senderId = senderId;
  }
}
