/** Tracks which event types have the interruptible flag set. */
export class EventInterruption {
  private readonly interruptible: Map<string, boolean> = new Map();

  isInterruptible(eventType: string): boolean {
    return this.interruptible.get(eventType) === true;
  }

  /** Clears the setting of every event type. */
  clear(): void {
    this.interruptible.clear();
  }

  setInterruptible(eventType: string, interruptible: boolean): void {
    this.interruptible.set(eventType, interruptible);
  }
}
