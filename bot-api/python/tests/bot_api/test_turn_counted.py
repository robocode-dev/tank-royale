"""
A bot goes on only when the Bot API has counted the turn, also when its thread wakes while that is going on (MOVE-009). The Java
and .NET twins are TurnCountedTest.java and TurnCountedTest.cs. TypeScript has no twin, because the bot and its ticks share one
thread there.
"""
import time
from concurrent.futures import Future

import pytest

from robocode_tank_royale.bot_api import Bot
from tests.bot_api.abstract_bot_test import AbstractBotTest

pytestmark = [pytest.mark.CMD, pytest.mark.TR_API_CMD_006]


class RadarBot(Bot):
    """Turns the radar 100 degrees, and tells what is left after one turn."""

    def __init__(self, bot_info, server_url):
        super().__init__(bot_info, server_url)
        self.remaining: Future = Future()

    def run(self) -> None:
        self.set_turn_radar_left(100)
        time.sleep(0.4)  # time enough for the Bot API to count the turn if it has not done so yet
        self.go()
        self.remaining.set_result(self.radar_turn_remaining)


def _wake_before_counting(bot: Bot, turn_number: int) -> None:
    """Wake the bot's thread when the Bot API has the tick of a turn, and let it take its time before it counts the turn."""
    internals = bot._internals
    condition = internals._next_turn_condition

    def wake(tick) -> None:
        if tick.turn_number == turn_number:
            with condition:
                condition.notify_all()
            time.sleep(0.2)

    internals.internal_event_handlers.on_next_turn.subscribe(wake, 120)  # before the turn is counted


class TestTurnCounted(AbstractBotTest):

    def _assert_radar_turn_is_kept(self, slow_turn_number: int) -> None:
        bot = RadarBot(self.bot_info, self.server.server_url)
        self._bots.append(bot)
        _wake_before_counting(bot, slow_turn_number)
        self.server.set_turn_made(0, 75)
        self.start_async(bot)
        self.assertTrue(self.server.await_bot_ready(5000))
        self.server.continue_bot_intent()
        self.assertTrue(self.server.await_bot_intent(5000))
        self.assertEqual(75, self.server.get_bot_intent().radar_turn_rate)
        self.assertEqual(25, bot.remaining.result(timeout=5))

    def test_orders_given_at_the_start_of_run_are_not_lost(self):
        self._assert_radar_turn_is_kept(1)

    def test_the_turn_is_counted_when_go_returns(self):
        self._assert_radar_turn_is_kept(2)

    def test_the_events_of_a_turn_are_queued_before_the_bot_can_see_its_tick(self):
        """Java and .NET do it in this order too. Otherwise a bot that looks in between gets the events a turn late."""
        bot = RadarBot(self.bot_info, self.server.server_url)
        self._bots.append(bot)
        internals = bot._internals
        queued = []
        add_events_from_tick = internals.event_queue.add_events_from_tick

        def add(tick) -> None:
            queued.append((tick.turn_number, internals.current_tick_or_null))
            add_events_from_tick(tick)

        internals.event_queue.add_events_from_tick = add
        self.start_async(bot)
        self.assertTrue(self.server.await_bot_ready(5000))
        self.assertTrue(self.await_condition(lambda: len(queued) > 0, 5000))
        self.assertEqual((1, None), queued[0])
