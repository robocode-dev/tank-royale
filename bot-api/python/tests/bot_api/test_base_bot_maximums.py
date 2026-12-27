"""
The maximums count for what a BaseBot asked for in an earlier turn (MOVE-006). A base bot sends its rates once, and the server
goes on with them. The Java and .NET twins are BaseBotMaximumsTest.java and BaseBotMaximumsTest.cs, and the TypeScript twin is
BaseBotMaximums.test.ts.
"""
import pytest

from robocode_tank_royale.bot_api.base_bot import BaseBot
from robocode_tank_royale.bot_api.internal.thread_interrupted_exception import ThreadInterruptedException
from tests.bot_api.abstract_bot_test import AbstractBotTest

pytestmark = [pytest.mark.CMD, pytest.mark.TR_API_CMD_005]


class TestBaseBotMaximums(AbstractBotTest):

    def setUp(self) -> None:
        super().setUp()
        self.bot = BaseBot(self.bot_info, self.server.server_url)
        self._bots.append(self.bot)
        self.start_async(self.bot)
        self.assertTrue(self.server.await_bot_ready(5000))
        self.await_tick(self.bot)

    def _set_maximums(self, speed: float, turn_rate: float, gun_turn_rate: float, radar_turn_rate: float) -> None:
        self.bot.max_speed = speed
        self.bot.max_turn_rate = turn_rate
        self.bot.max_gun_turn_rate = gun_turn_rate
        self.bot.max_radar_turn_rate = radar_turn_rate

    def _assert_next_intent(self, *expected: float | None) -> None:
        turn_number = self.bot.turn_number
        self.server.reset_bot_intent_event()
        self.server.continue_bot_intent()
        try:
            self.bot.go()
        except ThreadInterruptedException:
            pass  # a base bot has no thread of its own to wait in for the next turn
        self.assertTrue(self.server.await_bot_intent(5000))
        intent = self.server.get_bot_intent()
        assert (intent.target_speed, intent.turn_rate, intent.gun_turn_rate, intent.radar_turn_rate) == expected
        self.assertTrue(self.await_condition(lambda: self.bot.turn_number > turn_number, 5000))

    def test_a_new_maximum_counts_for_what_the_bot_asked_for_in_an_earlier_turn(self):
        self.bot.target_speed = 8
        self.bot.turn_rate = 10
        self.bot.gun_turn_rate = 20
        self.bot.radar_turn_rate = 45
        self._assert_next_intent(8, 10, 20, 45)
        self._set_maximums(1, 2, 3, 4)
        self._assert_next_intent(1, 2, 3, 4)
        self.bot.set_stop()
        self._assert_next_intent(0, 0, 0, 0)
        self._set_maximums(5, 6, 7, 8)
        self._assert_next_intent(0, 0, 0, 0)
        self.bot.set_resume()
        self._assert_next_intent(5, 6, 7, 8)

    def test_a_new_maximum_does_not_bring_back_what_the_bot_asked_for_in_an_earlier_round(self):
        self.bot.target_speed = 8
        self.bot.turn_rate = 10
        self.bot.gun_turn_rate = 20
        self.bot.radar_turn_rate = 45
        self._assert_next_intent(8, 10, 20, 45)
        turn_number = self.bot.turn_number
        self.server.send_raw('{"type":"RoundStartedEvent","roundNumber":2}')
        self.server.set_bot_state_and_await_tick(energy=100)
        self.assertTrue(self.await_condition(lambda: self.bot.turn_number > turn_number, 5000))
        self._set_maximums(1, 2, 3, 4)
        self._assert_next_intent(None, None, None, None)
