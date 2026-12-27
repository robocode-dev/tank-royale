"""
What is left of a move, which maximum counts, and what a bot does while it is stopped and when it resumes
(MOVE-002, MOVE-003, MOVE-004, MOVE-006). The Java
and .NET twins are StopAndMoveTest.java and StopAndMoveTest.cs, and the TypeScript twin is StopAndMove.test.ts.
"""
import math
import queue
import time
from concurrent.futures import Future
from typing import Callable

import pytest

from robocode_tank_royale.bot_api import Bot
from robocode_tank_royale.bot_api.events import SkippedTurnEvent
from robocode_tank_royale.schema import BotHitBotEvent, BotHitWallEvent, Message
from tests.bot_api.abstract_bot_test import AbstractBotTest

pytestmark = [pytest.mark.CMD, pytest.mark.TR_API_CMD_005]


class SteppedBot(Bot):
    """Does in its own thread what the test asks for."""

    def __init__(self, bot_info, server_url):
        super().__init__(bot_info, server_url)
        self._steps: queue.Queue[tuple[Callable[[], None], Future]] = queue.Queue()

    def run(self) -> None:
        while self.running:
            try:
                step, done = self._steps.get(timeout=0.01)
            except queue.Empty:
                continue
            try:
                step()
                done.set_result(None)
            except BaseException as e:
                done.set_exception(e)
                raise

    def step(self, step: Callable[[], None]) -> None:
        done: Future = Future()
        self._steps.put((step, done))
        done.result(timeout=5)


class TestStopAndMove(AbstractBotTest):

    def setUp(self) -> None:
        super().setUp()
        self.server.set_turn_made(0, 0)
        self.bot = SteppedBot(self.bot_info, self.server.server_url)
        self._bots.append(self.bot)
        self.start_async(self.bot)
        self.assertTrue(self.server.await_bot_ready(5000))
        self._await_turn(0)

    def _await_turn(self, former_turn_number: int) -> None:
        deadline = time.monotonic() + 5
        while time.monotonic() < deadline:
            try:
                if self.bot.turn_number > former_turn_number:
                    return
            except Exception:
                pass  # no turn yet
            time.sleep(0.001)
        self.fail("The bot did not get the turn")

    def _turn(self, speed: float, body_turn: float = 0, gun_turn: float = 0, radar_turn: float = 0) -> None:
        """The bot sends its orders, and the server makes a turn with them."""
        self.server.set_turn_made(gun_turn, radar_turn)
        self.server.set_initial_bot_state(speed=speed, direction=self.server.get_direction() + body_turn)
        self.server.continue_bot_intent()
        self.bot.step(self.bot.go)

    def _late_turn(self, speed: float, gun_turn: float = 0) -> None:
        """The server makes a turn with the orders that the bot sent last, because the bot is late."""
        turn_number = self.bot.turn_number + 1
        self.server.set_turn_made(gun_turn, 0)
        self.server.set_bot_state_and_await_tick(speed=speed)
        # The bot takes one message at a time, so it is done with the tick when it has the next message
        self.server.send_raw(f'{{"type":"SkippedTurnEvent","turnNumber":{turn_number}}}')

        def await_message() -> None:
            deadline = time.monotonic() + 4
            while time.monotonic() < deadline:
                if self.bot.turn_number == turn_number and any(isinstance(e, SkippedTurnEvent) for e in self.bot.events):
                    return
                time.sleep(0.001)
            raise AssertionError("The bot did not get the turn")

        self.bot.step(await_message)

    def _assert_remaining(self, *expected: float) -> None:
        bot = self.bot
        remaining = (bot.distance_remaining, bot.turn_remaining, bot.gun_turn_remaining, bot.radar_turn_remaining)
        assert remaining == expected

    def _assert_sent(self, *expected: float) -> None:
        intent = self.server.get_bot_intent()
        assert (intent.target_speed, intent.turn_rate, intent.gun_turn_rate, intent.radar_turn_rate) == expected

    def _move_and_turn(self) -> None:
        def orders() -> None:
            self.bot.set_forward(100)
            self.bot.set_turn_left(45)
            self.bot.set_turn_gun_left(90)
            self.bot.set_turn_radar_left(200)

        self.bot.step(orders)
        self._turn(1, 10, 20, 45)
        self._assert_remaining(99, 35, 70, 155)

    def test_the_distance_is_reduced_by_the_speed_in_each_turn(self):
        self.bot.step(lambda: self.bot.set_forward(4))
        self._turn(1)
        self._assert_remaining(3, 0, 0, 0)
        self._turn(2)
        self._assert_remaining(1, 0, 0, 0)
        self._turn(1)
        self._assert_remaining(0, 0, 0, 0)
        self._turn(0)
        self._assert_remaining(0, 0, 0, 0)

    def test_nothing_is_left_when_the_bot_drove_past_its_goal_and_stands_still(self):
        self.bot.step(lambda: self.bot.set_forward(100))
        self._turn(8)
        self.bot.step(lambda: self.bot.set_forward(1))
        self._turn(6)
        self._turn(4)
        self._turn(2)
        self._assert_remaining(-11, 0, 0, 0)
        self._turn(0)
        self._assert_remaining(0, 0, 0, 0)
        self._turn(0)
        self._assert_sent(0, 0, 0, 0)

    def test_a_turn_made_before_the_server_knew_of_a_move_does_not_count(self):
        self.bot.step(lambda: self.bot.set_forward(100))
        self._turn(1)
        self.bot.step(lambda: self.bot.set_forward(50))
        self._late_turn(2)
        self._turn(3)
        self._assert_remaining(47, 0, 0, 0)

    def test_the_last_maximum_speed_counts_for_a_move(self):
        def move(max_speed_before: float, distance: float, max_speed: float) -> None:
            self.bot.max_speed = max_speed_before
            self.bot.set_forward(distance)
            self.bot.max_speed = max_speed

        self._turn(0)
        self.bot.step(lambda: move(0, 100, 8))
        self._turn(1)
        self._assert_sent(1, 0, 0, 0)
        self._turn(2)
        self._turn(3)
        self.bot.step(lambda: move(8, 100, 2))
        self._turn(2)
        self._assert_sent(2, 0, 0, 0)
        self.bot.step(lambda: move(2, math.inf, 5))
        self._turn(3)
        self._assert_sent(5, 0, 0, 0)
        self.bot.step(lambda: setattr(self.bot, "max_speed", 2))
        self._turn(2)
        self._assert_sent(2, 0, 0, 0)

    def test_the_last_maximums_count_for_a_target_speed_and_turns(self):
        def left() -> None:
            self.bot.target_speed = 8
            self.bot.set_turn_left(90)
            self.bot.set_turn_gun_left(90)
            self.bot.set_turn_radar_left(90)
            self.bot.max_speed = 1
            self.bot.max_turn_rate = 2
            self.bot.max_gun_turn_rate = 3
            self.bot.max_radar_turn_rate = 4

        self.bot.step(left)
        self._turn(0)
        self._assert_sent(1, 2, 3, 4)

        def right() -> None:
            self.bot.target_speed = -8
            self.bot.turn_rate = -10
            self.bot.gun_turn_rate = -20
            self.bot.radar_turn_rate = -45
            self.bot.max_speed = 5
            self.bot.max_turn_rate = 6
            self.bot.max_gun_turn_rate = 7
            self.bot.max_radar_turn_rate = 8

        self.bot.step(right)
        self._turn(0)
        self._assert_sent(-5, -6, -7, -8)

    def test_a_new_maximum_does_not_start_a_stopped_bot(self):
        def stop() -> None:
            self.bot.target_speed = 8
            self.bot.turn_rate = 10
            self.bot.set_stop()
            self.bot.max_speed = 5
            self.bot.max_turn_rate = 6

        self.bot.step(stop)
        self._turn(0)
        self._assert_sent(0, 0, 0, 0)
        self.bot.step(self.bot.set_resume)
        self._turn(1)
        self._assert_sent(5, 6, 0, 0)

    def test_a_stopped_bot_stays_stopped(self):
        self._move_and_turn()
        self.bot.step(self.bot.set_stop)
        self._assert_remaining(0, 0, 0, 0)
        for _ in range(3):
            self._turn(0)
            self._assert_sent(0, 0, 0, 0)
            self._assert_remaining(0, 0, 0, 0)
            assert self.bot.stopped

    def test_a_stopped_bot_brakes_and_stays_where_it_stands(self):
        self.bot.step(lambda: self.bot.set_forward(100))
        self._turn(3)
        self.bot.step(self.bot.set_stop)
        for speed in (1, 0, 0):
            self._turn(speed)
            self._assert_sent(0, 0, 0, 0)
            self._assert_remaining(0, 0, 0, 0)

    def test_an_order_given_while_a_stopped_bot_brakes_is_carried_out(self):
        self.bot.step(lambda: self.bot.set_forward(100))
        self._turn(8)
        self.bot.step(self.bot.set_stop)
        self._turn(6)
        self._reverse_while_braking()

    def test_an_order_given_while_the_bot_brakes_past_its_goal_is_carried_out(self):
        self.bot.step(lambda: self.bot.set_forward(100))
        self._turn(8)
        self.bot.step(lambda: self.bot.set_forward(1))
        self._turn(6)
        self._assert_remaining(-5, 0, 0, 0)
        self._reverse_while_braking()

    def _reverse_while_braking(self) -> None:
        self.bot.step(lambda: self.bot.set_forward(-100))
        self._turn(4)
        self._turn(2)
        self._turn(0)
        self._assert_remaining(-106, 0, 0, 0)
        self._turn(-1)
        self._assert_sent(-1, 0, 0, 0)
        self._assert_remaining(-105, 0, 0, 0)

    def test_a_stopped_bot_keeps_its_rates_from_being_sent(self):
        def rates() -> None:
            self.bot.target_speed = 5
            self.bot.turn_rate = 4
            self.bot.gun_turn_rate = 3
            self.bot.radar_turn_rate = 2

        self.bot.step(rates)
        self._turn(1)
        self.bot.step(self.bot.set_stop)
        self._turn(0)
        self._turn(0)
        self._assert_sent(0, 0, 0, 0)
        self.bot.step(self.bot.set_resume)
        self._turn(1)
        self._assert_sent(5, 4, 3, 2)
        self._assert_remaining(math.inf, math.inf, math.inf, math.inf)

    def test_a_bot_that_resumes_gets_back_what_it_had_left(self):
        self._move_and_turn()
        self.bot.step(self.bot.set_stop)
        self._turn(0)
        self._turn(0)
        self.bot.step(self.bot.set_resume)
        self._assert_remaining(99, 35, 70, 155)
        assert not self.bot.stopped
        self._turn(1, 10, 20, 45)
        self._assert_sent(1, 10, 30, 75)
        self._assert_remaining(98, 25, 50, 110)

    def test_an_order_given_while_stopped_is_carried_out_until_the_bot_resumes(self):
        self._move_and_turn()
        self.bot.step(self.bot.set_stop)
        self._turn(0)
        self.bot.step(lambda: self.bot.set_forward(-20))
        self._turn(-1)
        self._assert_sent(-1, 0, 0, 0)
        self._assert_remaining(-19, 0, 0, 0)
        self.bot.step(self.bot.set_stop)  # already stopped
        self._assert_remaining(-19, 0, 0, 0)
        self.bot.step(self.bot.set_resume)
        self._assert_remaining(99, 35, 70, 155)

    def test_a_stop_that_overwrites_saves_the_newest_orders(self):
        self._move_and_turn()
        self.bot.step(self.bot.set_stop)
        self._turn(0)
        self.bot.step(lambda: self.bot.set_forward(-20))
        self._turn(-1)
        self.bot.step(lambda: self.bot.set_stop(True))
        self._assert_remaining(0, 0, 0, 0)
        self._turn(0)
        self.bot.step(self.bot.set_resume)
        self._assert_remaining(-19, 0, 0, 0)

    def test_a_turn_made_before_the_server_knew_of_the_stop_counts(self):
        self._move_and_turn()
        self.bot.step(self.bot.set_stop)
        self._late_turn(2, 20)
        self._turn(0)
        self._assert_remaining(0, 0, 0, 0)
        self.bot.step(self.bot.set_resume)
        self._assert_remaining(97, 35, 50, 155)

    def test_a_wall_hit_before_the_server_knew_of_the_stop_ends_the_move_for_good(self):
        self._move_and_turn()
        self.bot.step(self.bot.set_stop)
        self._add_hit_wall()
        self._late_turn(0)
        self._turn(0)
        self.bot.step(self.bot.set_resume)
        self._assert_remaining(0, 35, 70, 155)

    def test_ramming_another_bot_before_the_server_knew_of_the_stop_ends_the_move_for_good(self):
        self._hit_bot(True)
        self._assert_remaining(0, 35, 70, 155)

    def test_being_hit_by_another_bot_does_not_end_the_move(self):
        self._hit_bot(False)
        self._assert_remaining(99, 35, 70, 155)

    def _hit_bot(self, rammed: bool) -> None:
        self._move_and_turn()
        self.bot.step(self.bot.set_stop)
        self.server.add_event(BotHitBotEvent(
            victim_id=2, bot_id=self.server.my_id, energy=100.0, x=100.0, y=100.0, rammed=rammed,
            turn_number=self.bot.turn_number + 1, type=Message.Type.BOT_HIT_BOT_EVENT))
        self._late_turn(0)
        self._turn(0)
        self.bot.step(self.bot.set_resume)

    def test_a_wall_hit_before_the_server_knew_of_an_order_does_not_end_it(self):
        self.bot.step(lambda: self.bot.set_forward(100))
        self._turn(8)
        self.bot.step(self.bot.set_stop)
        self._turn(6)
        self.bot.step(lambda: self.bot.set_forward(-100))
        self._add_hit_wall()
        self._late_turn(0)
        self._turn(-1)
        self._assert_sent(-1, 0, 0, 0)
        self._assert_remaining(-99, 0, 0, 0)

    def test_a_wall_hit_does_not_end_a_target_speed(self):
        def target_speed() -> None:
            self.bot.target_speed = 5

        self.bot.step(target_speed)
        self._turn(1)
        self.bot.step(self.bot.set_stop)
        self._add_hit_wall()
        self._late_turn(0)
        self.bot.step(self.bot.set_resume)
        self._turn(1)
        self._assert_sent(5, 0, 0, 0)

    def _add_hit_wall(self) -> None:
        self.server.add_event(BotHitWallEvent(
            victim_id=self.server.my_id, turn_number=self.bot.turn_number + 1, type=Message.Type.BOT_HIT_WALL_EVENT))

    def test_a_turn_made_before_the_server_knew_that_the_bot_resumed_does_not_count(self):
        self._move_and_turn()
        self.bot.step(self.bot.set_stop)
        self._turn(0)
        self.bot.step(self.bot.set_resume)
        self._late_turn(2, 20)
        self._turn(1)
        self._assert_remaining(98, 35, 70, 155)
