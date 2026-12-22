from typing import TYPE_CHECKING, Callable, List, Sequence, Optional, Type
from collections import deque
from threading import Lock

if TYPE_CHECKING:
    from .base_bot_internals import BaseBotInternals

from ..events import CustomEvent, BotEvent, TickEvent, TeamMessageEvent
from .bot_event_handlers import BotEventHandlers
from .event_interruption import EventInterruption
from .event_priorities import EventPriorities
from .thread_interrupted_exception import ThreadInterruptedException


class EventQueue:
    """Queue containing bot events that are being prioritized and dispatched to event handlers.

    The event queue makes sure that the events are being processed in the right order based on event
    priority and age of the events. Old events that are no longer relevant will be removed from the
    queue.
    """
    MAX_QUEUE_SIZE = 256
    MAX_EVENT_AGE = 2

    def __init__(self, base_bot_internals: "BaseBotInternals", bot_event_handlers: BotEventHandlers):
        self.base_bot_internals = base_bot_internals
        self.bot_event_handlers = bot_event_handlers
        self.events: deque[BotEvent] = deque()
        self.events_lock = Lock()
        self.current_top_event: None | BotEvent= None
        self.current_top_event_priority = float('-inf')
        # The newest turn whose events are dispatched, also by a handler that waited for it
        self.dispatched_turn_number = 0

    def clear(self) -> None:
        """Clears all events in the queue and custom event conditions."""
        self.clear_events()
        self.base_bot_internals.conditions.clear()  # conditions might be added in the bots run() method each round
        EventInterruption.clear()  # a handler from the previous round may still be running
        self.current_top_event = None
        self.current_top_event_priority = float('-inf')

    def get_events(self, turn_number: int) -> list[BotEvent]:
        """Returns a list containing all events in the queue.

        Args:
            turn_number: Current turn number used for removing old events.
        Returns:
            List of all events in the queue.
        """
        self.remove_old_events(turn_number)
        with self.events_lock:
            return list(self.events)

    def clear_events(self):
        """Removes all events in the queue."""
        with self.events_lock:
            self.events.clear()

    def set_current_event_interruptible(self, interruptible: bool) -> None:
        """Sets if the handler of the current event can be interrupted by a new event with the same priority.

        Args:
            interruptible: True if the current event can be interrupted; false otherwise.
        """
        current_event = self.current_top_event
        if current_event is None:
            return  # not inside an event handler; there is no current event to mark as interruptible
        EventInterruption.set_interruptible(type(current_event), interruptible)

    def run_interruptible_by(self, event_class: Type[BotEvent], action: Callable[[], None]) -> None:
        """Runs an action during which the current event handler is interruptible, provided that it handles an event
        with the priority of the specified event class.

        Otherwise, the action runs without marking any handler. Afterwards, the handler is as interruptible as it was
        before. An interruption leaves through this method.

        Args:
            event_class: The class of the events that may interrupt the current handler.
            action: The action to run, which typically blocks until the next turn.
        """
        if (self.current_top_event is None
                or self.current_top_event_priority != EventPriorities.get_priority(event_class)):
            action()
            return
        was_interruptible = self.is_current_event_interruptible()
        self.set_current_event_interruptible(True)
        try:
            action()
        finally:
            self.set_current_event_interruptible(was_interruptible)

    def run_outside_handler(self, action: Callable[[], None]) -> None:
        """Runs an action as if no event handler were running.

        The last events of a round are handled when the bot has lost the round, possibly while a handler is still
        running. That handler must neither hold them back nor be interrupted.

        Args:
            action: The action to run.
        """
        old_top_event = self.current_top_event
        old_top_event_priority = self.current_top_event_priority
        self.current_top_event = None
        self.current_top_event_priority = float('-inf')
        try:
            action()
        finally:
            self.current_top_event = old_top_event
            self.current_top_event_priority = old_top_event_priority

    def is_current_event_interruptible(self) -> bool:
        """Checks if the handler of the current event can be interrupted by a new event with the same priority.

        Returns:
            True if the current event can be interrupted; false otherwise.
        """
        return self.current_top_event is not None and EventInterruption.is_interruptible(type(self.current_top_event))

    def add_events_from_tick(self, event: TickEvent) -> None:
        """Adds standard events from a tick event, and custom events from conditions.

        Args:
            event: The tick event containing the standard events to add.
        """
        self.add_event(event)
        for e in event.events:
            self.add_event(e)

    def dispatch_events(self, turn_number: int, evaluate_custom_events: bool = True) -> None:
        """Dispatches events in prioritized order to event handlers.

        Args:
            turn_number: Current turn number used for removing old events.
        """
        #        dumpEvents(turn_number); // for debugging purposes

        self.dispatched_turn_number = turn_number

        self.remove_old_events(turn_number)
        if evaluate_custom_events:
            self.add_custom_events()
        else:
            with self.events_lock:
                self.events = deque(event for event in self.events if not isinstance(event, CustomEvent))
        self.sort_events()

        while True:
            current_event = self.peek_next_event()
            if current_event is None:
                break
            if current_event.turn_number > self.dispatched_turn_number:
                break
            if self.get_priority(current_event) < self.current_top_event_priority:
                break

            if self.get_priority(current_event) == self.current_top_event_priority:
                if self.is_current_event_interruptible():
                    self.set_current_event_interruptible(False)

                    # Mark that the current handler was interrupted so API methods can react accordingly
                    self.base_bot_internals.was_current_event_interrupted = True

                    # We are already in an event handler, took action, and a new event was generated.
                    # So we want to break out of the old handler to process the new event here.
                    raise ThreadInterruptedException()
                break  # Same priority but not interruptible - the event waits in the queue

            # This may run inside the handler of another event, which is the current one again afterwards
            old_top_event = self.current_top_event
            old_top_event_priority = self.current_top_event_priority

            self.current_top_event_priority = self.get_priority(current_event)
            self.current_top_event = current_event

            self.remove_next_event()  # Remove only after we've decided to dispatch

            try:
                self.dispatch(current_event, self.dispatched_turn_number)
            except ThreadInterruptedException:
                pass  # The handler was interrupted, and the event that interrupted it is still in the queue
            finally:
                self.current_top_event = old_top_event
                self.current_top_event_priority = old_top_event_priority

    def remove_old_events(self, turn_number:int) -> None:
        with self.events_lock:
            self.events = deque(
                filter(lambda event: not self.is_old_and_non_critical_event(event, turn_number), self.events))

    def sort_events(self) -> None:
        with self.events_lock:
            self.events = deque(sorted(self.events, key=lambda bot_event: (
                -1 if bot_event.critical else 0,
                bot_event.turn_number,
                -self.get_priority(bot_event)
            )))

    def peek_next_event(self):
        with self.events_lock:
            return self.events[0] if self.events else None

    def remove_next_event(self):
        with self.events_lock:
            if self.events:
                self.events.popleft()

    @staticmethod
    def get_priority(bot_event: BotEvent) -> int:
        return EventPriorities.get_priority(type(bot_event))

    def dispatch(self, bot_event: BotEvent, turn_number: int):
        try:
            if self.is_not_old_or_is_critical_event(bot_event, turn_number):
                self.bot_event_handlers.fire_event(bot_event)
        finally:
            # Align with Java semantics: always clear interruptible flag for the event type after dispatch
            EventInterruption.set_interruptible(type(bot_event), False)

    @staticmethod
    def is_not_old_or_is_critical_event(bot_event: BotEvent, turn_number: int) -> bool:
        is_not_old = bot_event.turn_number >= turn_number - EventQueue.MAX_EVENT_AGE
        return is_not_old or bot_event.critical

    @staticmethod
    def is_old_and_non_critical_event(bot_event: BotEvent, turn_number: int) -> bool:
        is_old = bot_event.turn_number < turn_number - EventQueue.MAX_EVENT_AGE
        return is_old and not bot_event.critical

    def add_event(self, bot_event: BotEvent):
        with self.events_lock:
            # Team messages are bounded per sender by the protocol, so they do not count toward the ordinary
            # queue limit. Old events are otherwise only removed on dispatch, so drop stale team messages here
            # to keep the queue bounded when the bot does not call go().
            if not isinstance(bot_event, TeamMessageEvent):
                self.events = deque(
                    event for event in self.events
                    if not (isinstance(event, TeamMessageEvent)
                            and EventQueue.is_old_and_non_critical_event(event, bot_event.turn_number)))
            if isinstance(bot_event, TeamMessageEvent) or sum(
                not isinstance(event, TeamMessageEvent) for event in self.events
            ) < EventQueue.MAX_QUEUE_SIZE:
                self.events.append(bot_event)
            else:
                print(f"Maximum event queue size has been reached: {EventQueue.MAX_QUEUE_SIZE}")

    def add_custom_events(self):
        for condition in self.base_bot_internals.conditions:
            if condition.test():
                self.add_event(
                    CustomEvent(self.base_bot_internals.current_tick_or_throw.turn_number, condition))

    def dump_events(self, turn_number: int):
        string_joiner = ", ".join(
            f"{type(event).__name__}({event.turn_number})" for event in self.events
        )
        print(f"{turn_number} events: {string_joiner}")
