import { BotEvent } from "./BotEvent.js";
import { TickEvent } from "./TickEvent.js";
import { CustomEvent } from "./CustomEvent.js";
import { Condition } from "./Condition.js";
import { EventPriorities } from "./EventPriorities.js";
import { EventInterruption } from "./EventInterruption.js";
import { EventInterruptedException } from "./EventInterruptedException.js";
import { BotStoppedException } from "../internal/BotStoppedException.js";
import { BotEventHandlers } from "./BotEventHandlers.js";
import { TeamMessageEvent } from "./TeamMessageEvent.js";

const MAX_QUEUE_SIZE = 256;
const MAX_EVENT_AGE = 2;

/** Manages the queue of bot events, including sorting, dispatching, and interruption. */
export class EventQueue {
  private events: BotEvent[] = [];
  private conditions: Condition[] = [];
  private readonly priorities: EventPriorities;
  private readonly interruption: EventInterruption;
  private currentTopEvent: BotEvent | null = null;
  private currentTopEventPriority = Number.NEGATIVE_INFINITY;
  private dispatchingLastEvents = false; // the last events of a round are dispatched when the bot has been stopped
  private dispatchedTurnNumber = 0; // the newest turn whose events are dispatched, also by a handler that waited for it

  constructor(priorities: EventPriorities, interruption: EventInterruption) {
    this.priorities = priorities;
    this.interruption = interruption;
  }

  addEvent(event: BotEvent): void {
    // Team messages are bounded per sender by the protocol, so they do not count toward the ordinary
    // queue limit. Old events are otherwise only removed on dispatch, so drop stale team messages here
    // to keep the queue bounded when the bot does not call go().
    if (!(event instanceof TeamMessageEvent)) {
      this.events = this.events.filter(
        (e) => !(e instanceof TeamMessageEvent) || e.isCritical || event.turnNumber - e.turnNumber <= MAX_EVENT_AGE,
      );
    }
    if (!(event instanceof TeamMessageEvent) &&
        this.events.filter(e => !(e instanceof TeamMessageEvent)).length >= MAX_QUEUE_SIZE) {
      return;
    }
    this.events.push(event);
  }

  addEventsFromTick(tickEvent: TickEvent): void {
    this.addEvent(tickEvent);
    for (const e of tickEvent.events) {
      this.addEvent(e);
    }
  }

  removeOldEvents(turnNumber: number): void {
    this.events = this.events.filter(
      (e) => e.isCritical || turnNumber - e.turnNumber <= MAX_EVENT_AGE,
    );
  }

  sortEvents(): void {
    this.events.sort((a, b) => {
      // Critical events first
      if (a.isCritical !== b.isCritical) return a.isCritical ? -1 : 1;
      // Older turn first (lower turnNumber first)
      if (a.turnNumber !== b.turnNumber) return a.turnNumber - b.turnNumber;
      // Higher priority first
      return this.getPriority(b) - this.getPriority(a);
    });
  }

  dispatchEvents(turnNumber: number, handlers: BotEventHandlers, evaluateCustomEvents = true): void {
    this.dispatchedTurnNumber = turnNumber;

    this.removeOldEvents(turnNumber);
    if (evaluateCustomEvents) {
      this.addCustomEvents(turnNumber);
    } else {
      this.events = this.events.filter((event) => !(event instanceof CustomEvent));
    }
    this.sortEvents();

    let currentEvent: BotEvent | undefined;
    while (
      (currentEvent = this.events[0]) !== undefined &&
      currentEvent.turnNumber <= this.dispatchedTurnNumber &&
      this.getPriority(currentEvent) >= this.currentTopEventPriority
    ) {
      if (this.getPriority(currentEvent) === this.currentTopEventPriority) {
        if (this.isCurrentEventInterruptible()) {
          this.setCurrentEventInterruptible(false);

          // We are already in an event handler, took action, and a new event was generated.
          // So we want to break out of the old handler to process the new event.
          throw new EventInterruptedException();
        }
        break;
      }

      // This may run inside the handler of another event, which is the current one again afterwards
      const oldTopEvent = this.currentTopEvent;
      const oldTopEventPriority = this.currentTopEventPriority;

      this.currentTopEvent = currentEvent;
      this.currentTopEventPriority = this.getPriority(currentEvent);

      this.events.shift();

      try {
        handlers.fireEvent(currentEvent);
      } catch (e) {
        // When interrupted, the event that interrupted the handler is still in the queue. A handler of a round's last
        // events that makes a blocking call ends there, and the other last events are still handled.
        const ended = e instanceof EventInterruptedException ||
          (this.dispatchingLastEvents && e instanceof BotStoppedException);
        if (!ended) throw e;
      } finally {
        this.interruption.setInterruptible(currentEvent.constructor.name, false);
        this.currentTopEvent = oldTopEvent;
        this.currentTopEventPriority = oldTopEventPriority;
      }
    }
  }

  /**
   * Runs an action as if no event handler were running. The last events of a round are handled when the bot has lost
   * the round, possibly while a handler is still running. That handler must neither hold them back nor be interrupted.
   * The bot has then been stopped, so a blocking call ends the handler that makes it, and only that handler.
   */
  runOutsideHandler(action: () => void): void {
    const oldTopEvent = this.currentTopEvent;
    const oldTopEventPriority = this.currentTopEventPriority;
    const wasDispatchingLastEvents = this.dispatchingLastEvents;
    this.currentTopEvent = null;
    this.currentTopEventPriority = Number.NEGATIVE_INFINITY;
    this.dispatchingLastEvents = true;
    try {
      action();
    } finally {
      this.dispatchingLastEvents = wasDispatchingLastEvents;
      this.currentTopEvent = oldTopEvent;
      this.currentTopEventPriority = oldTopEventPriority;
    }
  }

  private getPriority(event: BotEvent): number {
    return this.priorities.getPriority(event.constructor.name);
  }

  addCustomEvents(turnNumber: number): void {
    for (const condition of this.conditions) {
      if (condition.test()) {
        this.addEvent(new CustomEvent(turnNumber, condition));
      }
    }
  }

  addCondition(condition: Condition): void {
    this.conditions.push(condition);
  }

  removeCondition(condition: Condition): void {
    this.conditions = this.conditions.filter((c) => c !== condition);
  }

  /** Clears the events and conditions, and forgets which handler is running, for the start of a round. */
  clear(): void {
    this.clearEvents();
    this.conditions = [];
    this.interruption.clear(); // a handler from the previous round may still be running
    this.dispatchingLastEvents = false;
    this.currentTopEvent = null;
    this.currentTopEventPriority = Number.NEGATIVE_INFINITY;
  }

  clearEvents(): void {
    this.events = [];
  }

  setCurrentEventInterruptible(interruptible: boolean): void {
    if (this.currentTopEvent == null) {
      return; // not inside an event handler; there is no current event to mark as interruptible
    }
    this.interruption.setInterruptible(this.currentTopEvent.constructor.name, interruptible);
  }

  private isCurrentEventInterruptible(): boolean {
    return this.currentTopEvent != null && this.interruption.isInterruptible(this.currentTopEvent.constructor.name);
  }

  /**
   * Runs an action during which the current event handler is interruptible, provided that it handles an event with
   * the priority of the specified event type. Otherwise, the action runs without marking any handler. Afterwards,
   * the handler is as interruptible as it was before. An interruption leaves through this method.
   */
  runInterruptibleBy(eventType: string, action: () => void): void {
    if (this.currentTopEvent == null || this.currentTopEventPriority !== this.priorities.getPriority(eventType)) {
      action();
      return;
    }
    const wasInterruptible = this.isCurrentEventInterruptible();
    this.setCurrentEventInterruptible(true);
    try {
      action();
    } finally {
      this.setCurrentEventInterruptible(wasInterruptible);
    }
  }

  /** Returns a copy of the queued events after removing old events. */
  getEvents(turnNumber: number): readonly BotEvent[] {
    this.removeOldEvents(turnNumber);
    return [...this.events];
  }
}
