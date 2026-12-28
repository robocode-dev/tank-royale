import threading
import time

import pytest

from robocode_tank_royale.bot_api.events.death_event import DeathEvent
from robocode_tank_royale.bot_api.events.scanned_bot_event import ScannedBotEvent
from robocode_tank_royale.bot_api.events.tick_event import TickEvent

from robocode_tank_royale.bot_api.bot_info import BotInfo
from robocode_tank_royale.bot_api.base_bot import BaseBot
from robocode_tank_royale.bot_api.internal.thread_interrupted_exception import ThreadInterruptedException


class TestBot(BaseBot):
    def __init__(self):
        super().__init__(BotInfo(name="LifecycleTest", version="1.0", authors=["Test"], game_types={"classic"}))

    def run(self):
        pass


@pytest.mark.TR_API_TCK_018
@pytest.mark.TCK
def test_TR_API_TCK_018_stale_thread_is_rejected_after_round_owner_changes():
    """A thread that no longer owns the round is stopped by the blocking bot methods.

    _wait_for_next_turn is the production path every blocking bot method funnels through,
    so the guard is asserted there rather than on _stop_rogue_thread in isolation.
    """
    internals = TestBot()._internals
    internals.set_running(True)
    internals.thread = threading.Thread()  # the round is owned by some other thread

    with pytest.raises(ThreadInterruptedException):
        internals._wait_for_next_turn(1)


@pytest.mark.Unit
@pytest.mark.BOT
def test_wait_for_next_turn_unwinds_when_no_bot_thread_owns_the_round():
    """A BaseBot with no run() loop owns no thread, so go() unwinds after sending the intent.

    This matches Java and .NET, where stopRogueThread() throws whenever the calling thread is
    not the round owner - including when no thread owns it at all.
    """
    internals = TestBot()._internals
    internals.set_running(True)
    internals.thread = None

    with pytest.raises(ThreadInterruptedException):
        internals._wait_for_next_turn(1)


@pytest.mark.TR_API_TCK_020
@pytest.mark.TCK
def test_TR_API_TCK_020_unexpected_error_from_run_still_drains_final_turn_events():
    """run() blowing up must not cost the bot its final-turn events.

    Mirrored by the Java, .NET and TypeScript lifecycle tests.
    """
    dispatched = []

    class ExplodingBot(TestBot):
        def run(self):
            raise RuntimeError("boom")

        def go(self):
            # End the post-run() pre-warm loop on the first go(), the way a stopped bot does.
            raise ThreadInterruptedException()

        def on_tick(self, event):
            dispatched.append(event)

    bot = ExplodingBot()
    internals = bot._internals
    tick = TickEvent(1, 1, None, [], [])
    internals.tick_event = tick
    internals.add_events_from_tick(tick)
    internals.internal_event_handlers.on_next_turn.publish(tick)  # the turn is counted, so run() may start

    internals.start_thread(bot)
    deadline = time.monotonic() + 2.0
    while not dispatched and time.monotonic() < deadline:
        time.sleep(0.005)
    internals.stop_thread()

    assert len(dispatched) >= 1


@pytest.mark.TR_API_TCK_019
@pytest.mark.TCK
def test_TR_API_TCK_019_final_turn_events_flush_after_the_bot_thread_loses_ownership():
    """Events queued for the current tick still drain once the bot thread stops owning the round.

    This is what the game-ended, game-aborted and disconnected paths rely on.
    Mirrored by the Java, .NET and TypeScript lifecycle tests.
    """
    dispatched = []

    class CountingBot(TestBot):
        def on_tick(self, event):
            dispatched.append(event)

    bot = CountingBot()
    internals = bot._internals
    tick = TickEvent(1, 1, None, [], [])
    internals.tick_event = tick
    internals.add_events_from_tick(tick)

    internals.stop_thread()  # invalidates bot-thread ownership
    internals.flush_final_turn_events()

    assert len(dispatched) == 1


@pytest.mark.Unit
@pytest.mark.EVT
def test_TR_API_EVT_012_waiting_handler_neither_holds_back_the_last_events_of_a_round_nor_is_interrupted_by_them():
    """Mirrored by the Java, .NET and TypeScript lifecycle tests."""
    trace = []

    class RoundEndsInHandlerBot(TestBot):
        def on_death(self, event):
            trace.append(f"death {event.turn_number}")

        def on_scanned_bot(self, event):
            trace.append(f"begin {event.turn_number}")
            if event.turn_number == 1:
                self._internals.set_interruptible(True)
                self._internals.tick_event = TickEvent(2, 1, None, [], [])
                self._internals.add_event(ScannedBotEvent(2, 1, 2, 100, 0, 0, 0, 0))
                self._internals.add_event(DeathEvent(2))
                self._internals.flush_final_turn_events()
            trace.append(f"end {event.turn_number}")

    internals = RoundEndsInHandlerBot()._internals
    internals.tick_event = TickEvent(1, 1, None, [], [])
    internals.add_event(ScannedBotEvent(1, 1, 2, 100, 0, 0, 0, 0))

    internals.dispatch_events(1)

    assert trace == ["begin 1", "death 2", "begin 2", "end 2", "end 1"]


@pytest.mark.Unit
@pytest.mark.BOT
def test_flush_final_turn_events_is_a_no_op_without_a_tick():
    """flush_final_turn_events runs on the WebSocket thread after ownership is released."""
    internals = TestBot()._internals
    internals.stop_thread()

    internals.flush_final_turn_events()  # no tick yet - must not raise
