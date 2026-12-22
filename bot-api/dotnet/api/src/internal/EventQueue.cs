using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading;
using Robocode.TankRoyale.BotApi.Events;
using static System.Int32;

namespace Robocode.TankRoyale.BotApi.Internal;

/// <summary>
/// A queue for managing and dispatching bot events in the Tank Royale game.
/// </summary>
/// <remarks>
/// This class is responsible for:
/// <list type="bullet">
///     <item><description>Maintaining a prioritized queue of bot events</description></item>
///     <item><description>Managing event lifecycle and dispatching</description></item>
///     <item><description>Handling event interruptions and priorities</description></item>
///     <item><description>Processing custom events</description></item>
///     <item><description>Cleaning up old events</description></item>
/// </list>
/// <para>
/// The queue has a maximum size of <see cref="MaxQueueSize"/> events and maintains
/// events for up to <see cref="MaxEventAge"/> turns before they are considered old
/// and removed (unless they are critical events).
/// </para>
/// </remarks>
sealed class EventQueue : IComparer<BotEvent>
{
    private const int MaxQueueSize = 256;
    private const int MaxEventAge = 2;

    private readonly BaseBotInternals _baseBotInternals;
    private readonly BotEventHandlers _botEventHandlers;

    private readonly List<BotEvent> _events = new();

    private BotEvent _currentTopEvent;
    private int _currentTopEventPriority;
    private int _dispatchedTurnNumber; // the newest turn whose events are dispatched, also by a handler that waited for it

    /// <summary>
    /// Constructs an EventQueue with the specified bot internals and event handlers.
    /// </summary>
    /// <param name="baseBotInternals">The base bot internals instance</param>
    /// <param name="botEventHandlers">The bot event handlers instance</param>
    internal EventQueue(BaseBotInternals baseBotInternals, BotEventHandlers botEventHandlers)
    {
        _baseBotInternals = baseBotInternals;
        _botEventHandlers = botEventHandlers;
    }

    /// <summary>
    /// Clears all events from the queue and resets the event priority.
    /// </summary>
    internal void Clear()
    {
        ClearEvents();
        _baseBotInternals.ClearConditions(); // conditions might be added in the bots Run() method each round
        EventInterruption.Clear(); // a handler from the previous round may still be running
        _currentTopEvent = null;
        _currentTopEventPriority = MinValue;
    }

    /// <summary>
    /// Returns a copy of all events for the specified turn number after removing old events.
    /// </summary>
    /// <param name="turnNumber">The current turn number</param>
    /// <returns>A list of bot events</returns>
    internal IList<BotEvent> Events(int turnNumber)
    {
        lock (_events)
        {
            RemoveOldEvents(turnNumber);
            return new List<BotEvent>(_events);
        }
    }

    /// <summary>
    /// Removes all events from the queue.
    /// </summary>
    internal void ClearEvents()
    {
        lock (_events)
        {
            _events.Clear();
        }
    }

    /// <summary>
    /// Sets whether the current event can be interrupted.
    /// </summary>
    /// <param name="interruptible">True if the event can be interrupted, false otherwise</param>
    internal void SetCurrentEventInterruptible(bool interruptible)
    {
        var currentEvent = _currentTopEvent;
        if (currentEvent == null)
        {
            return; // not inside an event handler; there is no current event to mark as interruptible
        }
        EventInterruption.SetInterruptible(currentEvent.GetType(), interruptible);
    }

    /// <summary>
    /// Runs an action during which the current event handler is interruptible, provided that it handles an event with
    /// the priority of the specified event type. Otherwise, the action runs without marking any handler. Afterwards,
    /// the handler is as interruptible as it was before. An interruption leaves through this method.
    /// </summary>
    /// <param name="eventType">The type of the events that may interrupt the current handler</param>
    /// <param name="action">The action to run, which typically blocks until the next turn</param>
    internal void RunInterruptibleBy(Type eventType, Action action)
    {
        if (_currentTopEvent == null || _currentTopEventPriority != EventPriorities.GetPriority(eventType))
        {
            action();
            return;
        }
        var wasInterruptible = IsCurrentEventInterruptible;
        SetCurrentEventInterruptible(true);
        try
        {
            action();
        }
        finally
        {
            SetCurrentEventInterruptible(wasInterruptible);
        }
    }

    /// <summary>
    /// Runs an action as if no event handler were running. The last events of a round are handled when the bot has lost
    /// the round, possibly while a handler is still running. That handler must neither hold them back nor be interrupted.
    /// </summary>
    /// <param name="action">The action to run</param>
    internal void RunOutsideHandler(Action action)
    {
        var oldTopEvent = _currentTopEvent;
        var oldTopEventPriority = _currentTopEventPriority;
        _currentTopEvent = null;
        _currentTopEventPriority = MinValue;
        try
        {
            action();
        }
        finally
        {
            _currentTopEvent = oldTopEvent;
            _currentTopEventPriority = oldTopEventPriority;
        }
    }

    private bool IsCurrentEventInterruptible =>
        _currentTopEvent != null && EventInterruption.IsInterruptible(_currentTopEvent.GetType());

    /// <summary>
    /// Adds events from a tick event to the queue, including custom events.
    /// </summary>
    /// <param name="tickEvent">The tick event containing events to add</param>
    internal void AddEventsFromTick(TickEvent tickEvent)
    {
        AddEvent(tickEvent);
        foreach (var botEvent in tickEvent.Events)
        {
            AddEvent(botEvent);
        }
    }

    /// <summary>
    /// Dispatches events for the specified turn number, processing them according to their priorities.
    /// </summary>
    /// <param name="turnNumber">The current turn number</param>
    internal void DispatchEvents(int turnNumber, bool evaluateCustomEvents = true)
    {
//        DumpEvents(); // for debugging purposes

        _dispatchedTurnNumber = turnNumber;

        RemoveOldEvents(turnNumber);
        if (evaluateCustomEvents)
        {
            AddCustomEvents();
        }
        else
        {
            lock (_events)
            {
                _events.RemoveAll(botEvent => botEvent is CustomEvent);
            }
        }
        SortEvents();

        BotEvent currentEvent;
        while ((currentEvent = PeekNextEvent()) != null
               && currentEvent.TurnNumber <= _dispatchedTurnNumber
               && GetPriority(currentEvent) >= _currentTopEventPriority)
        {
            if (GetPriority(currentEvent) == _currentTopEventPriority)
            {
                if (IsCurrentEventInterruptible)
                {
                    SetCurrentEventInterruptible(false);

                    // We are already in an event handler, took action, and a new event was generated.
                    // So we want to break out of the old handler to process the new event here.
                    throw new ThreadInterruptedException();
                }

                break; // Same priority but not interruptible - the event waits in the queue
            }

            // This may run inside the handler of another event, which is the current one again afterwards
            var oldTopEvent = _currentTopEvent;
            int oldTopEventPriority = _currentTopEventPriority;

            _currentTopEventPriority = GetPriority(currentEvent);
            _currentTopEvent = currentEvent;

            RemoveNextEvent(); // Remove only after we've decided to dispatch

            try
            {
                Dispatch(currentEvent, _dispatchedTurnNumber);
            }
            catch (ThreadInterruptedException)
            {
                // The handler was interrupted, and the event that interrupted it is still in the queue
            }
            finally
            {
                _currentTopEvent = oldTopEvent;
                _currentTopEventPriority = oldTopEventPriority;
            }
        }
    }

    private void RemoveOldEvents(int turnNumber)
    {
        lock (_events)
        {
            foreach (var botEvent in _events.Where(botEvent => IsOldAndNonCriticalEvent(botEvent, turnNumber)).ToList())
            {
                _events.Remove(botEvent);
            }
        }
    }

    private void SortEvents()
    {
        lock (_events)
        {
            // List.Sort is unstable; OrderBy keeps same-turn, same-priority events (e.g. team messages) in arrival order
            var sorted = _events.OrderBy(botEvent => botEvent, this).ToList();
            _events.Clear();
            _events.AddRange(sorted);
        }
    }

    private BotEvent PeekNextEvent()
    {
        lock (_events)
        {
            return _events.Count == 0 ? null : _events[0];
        }
    }

    private void RemoveNextEvent()
    {
        lock (_events)
        {
            if (_events.Count > 0)
            {
                _events.RemoveAt(0);
            }
        }
    }

    private int GetPriority(BotEvent botEvent)
    {
        return EventPriorities.GetPriority(botEvent.GetType());
    }

    private void Dispatch(BotEvent botEvent, int turnNumber)
    {
        try
        {
            if (IsNotOldOrIsCriticalEvent(botEvent, turnNumber))
            {
                _botEventHandlers.FireEvent(botEvent);
            }
        }
        finally
        {
            EventInterruption.SetInterruptible(botEvent.GetType(), false);
        }
    }

    /// <summary>
    /// Compares two BotEvent objects to determine their order in the event queue.
    /// </summary>
    /// <remarks>
    /// The comparison is based on three factors (in order of precedence):
    /// <list type="number">
    ///     <item><description>Critical events come before non-critical events</description></item>
    ///     <item><description>Older turn number (lower value) comes before newer turn number (higher value)</description></item>
    ///     <item><description>Higher priority value comes before lower priority value</description></item>
    /// </list>
    /// </remarks>
    /// <param name="botEvent1">The first BotEvent to compare</param>
    /// <param name="botEvent2">The second BotEvent to compare</param>
    /// <returns>
    /// A negative value if botEvent1 should come before botEvent2,
    /// a positive value if botEvent2 should come before botEvent1,
    /// or zero if they are equivalent in priority
    /// </returns>
    public int Compare(BotEvent botEvent1, BotEvent botEvent2)
    {
        // Critical must be placed before non-critical
        var diff = (botEvent2!.IsCritical ? 1 : 0) - (botEvent1!.IsCritical ? 1 : 0);
        if (diff != 0)
        {
            return diff;
        }

        // Lower (older) turn number must be placed before higher (newer) turn number
        diff = botEvent1!.TurnNumber - botEvent2!.TurnNumber;
        if (diff != 0)
        {
            return diff;
        }

        // Higher priority value must be placed before lower priority value
        return GetPriority(botEvent2) - GetPriority(botEvent1);
    }

    private static bool IsNotOldOrIsCriticalEvent(BotEvent botEvent, int turnNumber)
    {
        var isNotOld = botEvent.TurnNumber >= turnNumber - MaxEventAge;
        return isNotOld || botEvent.IsCritical;
    }

    private static bool IsOldAndNonCriticalEvent(BotEvent botEvent, int turnNumber)
    {
        var isOld = botEvent.TurnNumber < turnNumber - MaxEventAge;
        return isOld && !botEvent.IsCritical;
    }

    internal void AddEvent(BotEvent botEvent)
    {
        lock (_events)
        {
            // Team messages are already bounded per sender by the protocol. A recipient may receive
            // more than 256 in one turn, so reserve the ordinary queue limit for other events.
            if (botEvent is not TeamMessageEvent)
            {
                // Old events are otherwise only removed on dispatch, so drop stale team messages here
                // to keep the queue bounded when the bot does not call Go().
                _events.RemoveAll(e => e is TeamMessageEvent && IsOldAndNonCriticalEvent(e, botEvent.TurnNumber));
            }
            if (botEvent is TeamMessageEvent || _events.Count(e => e is not TeamMessageEvent) < MaxQueueSize)
            {
                _events.Add(botEvent);
            }
            else
            {
                Console.Error.WriteLine("Maximum event queue size has been reached: " + MaxQueueSize);
            }
        }
    }

    private void AddCustomEvents()
    {
        foreach (var condition in _baseBotInternals.Conditions.Where(condition => condition.Test()))
        {
            AddEvent(new CustomEvent(_baseBotInternals.CurrentTickOrThrow.TurnNumber, condition));
        }
    }

    // Used for debugging purposes
    private void DumpEvents(int turnNumber)
    {
        lock (_events)
        {
            var eventsString = string.Join(", ", _events.Select(e => $"{e.GetType().Name}({e.TurnNumber})"));
            Console.WriteLine($"{turnNumber} events: {eventsString}");
        }
    }
}
