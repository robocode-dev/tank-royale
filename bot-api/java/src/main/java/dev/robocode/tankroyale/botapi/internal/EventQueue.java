package dev.robocode.tankroyale.botapi.internal;

import dev.robocode.tankroyale.botapi.events.*;

import java.util.*;

import static java.lang.Integer.MIN_VALUE;

/**
 * A queue for managing and dispatching bot events in the Tank Royale game.
 * <p>
 * This class is responsible for:
 * <ul>
 *     <li>Maintaining a prioritized queue of bot events</li>
 *     <li>Managing event lifecycle and dispatching</li>
 *     <li>Handling event interruptions and priorities</li>
 *     <li>Processing custom events</li>
 *     <li>Cleaning up old events</li>
 * </ul>
 * <p>
 * The queue has a maximum size of {@value #MAX_QUEUE_SIZE} events and maintains
 * events for up to {@value #MAX_EVENT_AGE} turns before they are considered old
 * and removed (unless they are critical events).
 */
final class EventQueue {

    private static final int MAX_QUEUE_SIZE = 256;
    private static final int MAX_EVENT_AGE = 2;

    private final BaseBotInternals baseBotInternals;
    private final BotEventHandlers botEventHandlers;

    private final List<BotEvent> events = Collections.synchronizedList(new ArrayList<>());

    private BotEvent currentTopEvent;
    private int currentTopEventPriority;
    private int dispatchedTurnNumber; // the newest turn whose events are dispatched, also by a handler that waited for it

    /**
     * Constructs an EventQueue with the specified bot internals and event handlers.
     *
     * @param baseBotInternals the base bot internals instance
     * @param botEventHandlers the bot event handlers instance
     */
    public EventQueue(BaseBotInternals baseBotInternals, BotEventHandlers botEventHandlers) {
        this.baseBotInternals = baseBotInternals;
        this.botEventHandlers = botEventHandlers;
    }

    /**
     * Clears all events from the queue and resets the event priority.
     */
    void clear() {
        clearEvents();
        baseBotInternals.getConditions().clear(); // conditions might be added in the bots run() method each round
        EventInterruption.clear(); // a handler from the previous round may still be running
        currentTopEvent = null;
        currentTopEventPriority = MIN_VALUE;
    }

    /**
     * Returns a copy of all events for the specified turn number after removing old events.
     *
     * @param turnNumber the current turn number
     * @return a list of bot events
     */
    List<BotEvent> getEvents(int turnNumber) {
        removeOldEvents(turnNumber);
        return new ArrayList<>(events);
    }

    /**
     * Removes all events from the queue.
     */
    void clearEvents() {
        synchronized (events) {
            events.clear();
        }
    }

    /**
     * Sets whether the current event can be interrupted.
     *
     * @param interruptible true if the event can be interrupted, false otherwise
     */
    void setCurrentEventInterruptible(boolean interruptible) {
        var currentEvent = currentTopEvent;
        if (currentEvent == null) {
            return; // not inside an event handler; there is no current event to mark as interruptible
        }
        EventInterruption.setInterruptible(currentEvent.getClass(), interruptible);
    }

    /**
     * Runs an action during which the current event handler is interruptible, provided that it handles an event with
     * the priority of the specified event class. Otherwise, the action runs without marking any handler. Afterwards,
     * the handler is as interruptible as it was before. An interruption leaves through this method.
     *
     * @param eventClass the class of the events that may interrupt the current handler
     * @param action     the action to run, which typically blocks until the next turn
     */
    void runInterruptibleBy(Class<? extends BotEvent> eventClass, Runnable action) {
        if (currentTopEvent == null || currentTopEventPriority != EventPriorities.getPriority(eventClass)) {
            action.run();
            return;
        }
        boolean wasInterruptible = isCurrentEventInterruptible();
        setCurrentEventInterruptible(true);
        try {
            action.run();
        } finally {
            setCurrentEventInterruptible(wasInterruptible);
        }
    }

    /**
     * Runs an action as if no event handler were running. The last events of a round are handled when the bot has lost
     * the round, possibly while a handler is still running. That handler must neither hold them back nor be interrupted.
     *
     * @param action the action to run
     */
    void runOutsideHandler(Runnable action) {
        BotEvent oldTopEvent = currentTopEvent;
        int oldTopEventPriority = currentTopEventPriority;
        currentTopEvent = null;
        currentTopEventPriority = MIN_VALUE;
        try {
            action.run();
        } finally {
            currentTopEvent = oldTopEvent;
            currentTopEventPriority = oldTopEventPriority;
        }
    }

    private boolean isCurrentEventInterruptible() {
        return currentTopEvent != null && EventInterruption.isInterruptible(currentTopEvent.getClass());
    }

    /**
     * Adds events from a tick event to the queue, including custom events.
     *
     * @param event the tick event containing events to add
     */
    void addEventsFromTick(TickEvent event) {
        addEvent(event);
        event.getEvents().forEach(this::addEvent);
    }

    /**
     * Dispatches events for the specified turn number, processing them according to their priorities.
     *
     * @param turnNumber the current turn number
     */
    void dispatchEvents(int turnNumber) {
        dispatchEvents(turnNumber, true);
    }

    /**
     * Dispatches queued events, optionally evaluating custom-event conditions first.
     * Conditions are evaluated only while a round is active. A condition can become true on
     * the last tick, but invoking its handler during round-end cleanup can call a blocking bot
     * method with no next tick available.
     */
    void dispatchEvents(int turnNumber, boolean evaluateCustomEvents) {
        dispatchedTurnNumber = turnNumber;

        removeOldEvents(turnNumber);
        if (evaluateCustomEvents) {
            addCustomEvents();
        } else {
            removeCustomEvents();
        }
        sortEvents();

        BotEvent currentEvent;
        while ((currentEvent = peekNextEvent()) != null
                && currentEvent.getTurnNumber() <= dispatchedTurnNumber
                && getPriority(currentEvent) >= currentTopEventPriority) {

            if (getPriority(currentEvent) == currentTopEventPriority) {
                if (isCurrentEventInterruptible()) {
                    setCurrentEventInterruptible(false);
                    throw new ThreadInterruptedException();
                }
                break;
            }

            // This may run inside the handler of another event, which is the current one again afterwards
            BotEvent oldTopEvent = currentTopEvent;
            int oldTopEventPriority = currentTopEventPriority;

            currentTopEventPriority = getPriority(currentEvent);
            currentTopEvent = currentEvent;

            removeNextEvent();

            try {
                dispatch(currentEvent, dispatchedTurnNumber);
            } catch (ThreadInterruptedException ignore) {
                // The handler was interrupted, and the event that interrupted it is still in the queue
            } finally {
                currentTopEvent = oldTopEvent;
                currentTopEventPriority = oldTopEventPriority;
            }
        }
    }

    private void removeCustomEvents() {
        synchronized (events) {
            events.removeIf(event -> event instanceof CustomEvent);
        }
    }

    private void removeOldEvents(int turnNumber) {
        synchronized (events) {
            events.removeIf(event -> isOldAndNonCriticalEvent(event, turnNumber));
        }
    }

    private void sortEvents() {
        events.sort((botEvent1, botEvent2) -> {
            // Critical must be placed before non-critical
            int diff = (botEvent2.isCritical() ? 1 : 0) - (botEvent1.isCritical() ? 1 : 0);
            if (diff != 0) {
                return diff;
            }
            // Lower (older) turn number must be placed before higher (newer) turn number
            diff = botEvent1.getTurnNumber() - botEvent2.getTurnNumber();
            if (diff != 0) {
                return diff;
            }
            // Higher priority value must be placed before lower priority value
            return getPriority(botEvent2) - getPriority(botEvent1);
        });
    }

    private BotEvent peekNextEvent() {
        synchronized (events) {
            return events.isEmpty() ? null : events.get(0);
        }
    }

    private void removeNextEvent() {
        synchronized (events) {
            if (!events.isEmpty()) {
                events.remove(0);
            }
        }
    }

    private int getPriority(BotEvent botEvent) {
        @SuppressWarnings("unchecked")
        var eventClass = (Class<BotEvent>) botEvent.getClass();
        return EventPriorities.getPriority(eventClass);
    }

    private void dispatch(BotEvent botEvent, int turnNumber) {
        try {
            if (isNotOldOrIsCriticalEvent(botEvent, turnNumber)) {
                botEventHandlers.fireEvent(botEvent);
            }
        } finally {
            EventInterruption.setInterruptible(botEvent.getClass(), false);
        }
    }

    private static boolean isNotOldOrIsCriticalEvent(BotEvent botEvent, int turnNumber) {
        var isNotOld = botEvent.getTurnNumber() >= turnNumber - MAX_EVENT_AGE;
        return isNotOld || botEvent.isCritical();
    }

    private static boolean isOldAndNonCriticalEvent(BotEvent botEvent, int turnNumber) {
        var isOld = botEvent.getTurnNumber() < turnNumber - MAX_EVENT_AGE;
        return isOld && !botEvent.isCritical();
    }

    void addEvent(BotEvent botEvent) {
        synchronized (events) {
            // Team messages are already bounded per sender by the protocol. A recipient may receive
            // more than 256 in one turn, so reserve the ordinary queue limit for other events.
            if (!(botEvent instanceof TeamMessageEvent)) {
                // Old events are otherwise only removed on dispatch, so drop stale team messages here
                // to keep the queue bounded when the bot does not call go().
                removeOldTeamMessages(botEvent.getTurnNumber());
            }
            if (botEvent instanceof TeamMessageEvent ||
                    events.stream().filter(event -> !(event instanceof TeamMessageEvent)).count() < MAX_QUEUE_SIZE) {
                events.add(botEvent);
            } else {
                System.err.println("Maximum event queue size has been reached: " + MAX_QUEUE_SIZE);
            }
        }
    }

    private void removeOldTeamMessages(int turnNumber) {
        events.removeIf(event -> event instanceof TeamMessageEvent && isOldAndNonCriticalEvent(event, turnNumber));
    }

    private void addCustomEvents() {
        baseBotInternals.getConditions().stream().filter(Condition::test).forEach(condition ->
                addEvent(new CustomEvent(baseBotInternals.getCurrentTickOrThrow().getTurnNumber(), condition))
        );
    }

    // Used for debugging purposes
    private void dumpEvents(int turnNumber) {
        StringJoiner stringJoiner = new StringJoiner(", ");
        events.forEach(event -> stringJoiner.add(event.getClass().getSimpleName() + "(" + event.getTurnNumber() + ")"));
        System.out.println(turnNumber + " events: " + stringJoiner);
    }
}
