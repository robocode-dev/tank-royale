/**
 * Thrown to leave an interruptible event handler when a new event of the same priority occurs.
 * The event queue throws and catches it. It is not a BotStoppedException, because the bot keeps running.
 */
export class EventInterruptedException extends Error {
  constructor() {
    super("Event handler interrupted");
    this.name = "EventInterruptedException";
  }
}
