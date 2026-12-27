"""
What is left of a turn of the gun and radar when the parts below carry them (TURN-004). The Java and .NET twins are
RemainingTurnTest.java and RemainingTurnTest.cs, and the TypeScript twin is RemainingTurn.test.ts.
"""
import threading
import time

import pytest

from robocode_tank_royale.bot_api import Bot
from tests.bot_api.abstract_bot_test import AbstractBotTest

pytestmark = [pytest.mark.CMD, pytest.mark.TR_API_CMD_004]


class TurningBot(Bot):
    """Turns the gun 45 degrees and the radar 100, and tells what is left after one turn."""

    def __init__(self, bot_info, server_url, independent: bool):
        super().__init__(bot_info, server_url)
        self._independent = independent
        self.remaining: list[float] = []
        self.measured = threading.Event()

    def run(self) -> None:
        self.adjust_gun_for_body_turn = self._independent
        self.adjust_radar_for_body_turn = self._independent
        self.adjust_radar_for_gun_turn = self._independent
        self.set_turn_gun_left(45)
        self.set_turn_radar_left(100)
        self.go()
        self.remaining = [self.gun_turn_remaining, self.radar_turn_remaining]
        self.measured.set()


class LateBot(Bot):
    """Changes the settings after its first turn, and is so late that the next turn is over before it sends them."""

    def __init__(self, bot_info, server_url, stops: bool = False):
        super().__init__(bot_info, server_url)
        self._stops = stops
        self.late = threading.Event()
        self.remaining: list[float] = []
        self.measured = threading.Event()

    def run(self) -> None:
        self.set_turn_gun_left(45)
        self.set_turn_radar_left(100)
        self.go()
        self.adjust_gun_for_body_turn = True
        self.adjust_radar_for_body_turn = True
        self.adjust_radar_for_gun_turn = True
        if self._stops:
            self.set_stop()
        self.late.set()
        while self.running and (self.gun_turn_remaining == 45 or self.radar_turn_remaining == 100):
            time.sleep(0.001)
        if self._stops:
            self.set_resume()
            self.go()
        self.remaining = [self.gun_turn_remaining, self.radar_turn_remaining]
        self.measured.set()


class TestRemainingTurn(AbstractBotTest):

    def _remaining_after_one_turn(self, independent: bool) -> list[float]:
        # The body turned 10 degrees, and all motors turned at full speed
        self.server.set_turn_increment(10)
        self.server.set_gun_turn_increment(30)
        self.server.set_radar_turn_increment(75)

        bot = TurningBot(self.bot_info, self.server.server_url, independent)
        self._bots.append(bot)
        self.start_async(bot)
        self.assertTrue(self.server.await_bot_ready(5000))
        self.server.continue_bot_intent()
        self.await_bot_intent(5000)

        intent = self.server.get_bot_intent()
        self.assertEqual(intent.gun_turn_rate, 30)
        self.assertEqual(intent.radar_turn_rate, 75)
        self.assertTrue(bot.measured.wait(5))
        return bot.remaining

    def test_what_the_body_and_gun_carry_does_not_count_as_turning(self):
        assert self._remaining_after_one_turn(False) == pytest.approx([25, 55])

    def _remaining_of_late_bot(self, made: tuple[float, float] | None, stops: bool = False) -> list[float]:
        bot = LateBot(self.bot_info, self.server.server_url, stops)
        self._bots.append(bot)
        self.start_async(bot)
        self.assertTrue(self.server.await_bot_ready(5000))
        self.server.continue_bot_intent()
        self.assertTrue(bot.late.wait(5))
        if made is not None:
            self.server.set_turn_made(*made)
        self.server.set_bot_state_and_await_tick(
            direction=self.server.get_direction() + 10,
            gun_direction=self.server.get_gun_direction() + 30,
            radar_direction=self.server.get_radar_direction() + 75,
        )
        if stops:
            self.server.continue_bot_intent()

        self.assertTrue(bot.measured.wait(5))
        return bot.remaining

    def test_a_late_bot_counts_with_the_settings_it_sent_for_the_turn(self):
        assert self._remaining_of_late_bot(None) == pytest.approx([25, 55])

    def test_what_the_server_tells_was_made_counts(self):
        # Neither the settings that were sent nor the current ones fit what the server tells
        assert self._remaining_of_late_bot((5, 7)) == pytest.approx([40, 93])

    def test_what_was_made_while_the_bot_was_stopped_counts_when_it_resumes(self):
        # One turn ends after the bot has stopped, and one after it has resumed
        assert self._remaining_of_late_bot((5, 7), stops=True) == pytest.approx([35, 86])

    def test_the_whole_turn_of_independent_parts_counts(self):
        assert self._remaining_after_one_turn(True) == pytest.approx([15, 25])
