"""PRO-019: drives the time left that BaseBot.time_left returns, with a tick that started a known time ago."""
import time
from unittest.mock import MagicMock

import pytest

from robocode_tank_royale.bot_api.events import TickEvent
from robocode_tank_royale.bot_api.game_setup import GameSetup
from robocode_tank_royale.bot_api.internal.base_bot_internals import BaseBotInternals

pytestmark = [pytest.mark.Unit, pytest.mark.PRO_019]

TURN_TIMEOUT = 30_007
FIRST_TURN_TIMEOUT = 300_011


def _internals_in_turn(turn_number: int, round_number: int, elapsed_micros: int) -> BaseBotInternals:
    internals = BaseBotInternals(MagicMock(), None, "ws://localhost", None)
    internals.game_setup = GameSetup("classic", 800, 600, 10, 0.1, 450, TURN_TIMEOUT, 1_000_003, FIRST_TURN_TIMEOUT)
    internals.tick_event = TickEvent(
        turn_number=turn_number, round_number=round_number, bot_state=None, bullet_states=[], events=[]
    )
    internals.tick_start_nano_time = time.monotonic_ns() - elapsed_micros * 1000
    return internals


def test_PRO019_unit_positive_time_left_in_turn_1_of_every_round_is_counted_from_the_first_turn_timeout():
    # 100 ms into turn 1 there is still most of the first-turn timeout left, far more than a whole turn timeout
    round1 = _internals_in_turn(1, 1, 100_000).get_time_left()
    assert TURN_TIMEOUT < round1 <= FIRST_TURN_TIMEOUT - 100_000

    round3 = _internals_in_turn(1, 3, 100_000).get_time_left()
    assert TURN_TIMEOUT < round3 <= FIRST_TURN_TIMEOUT - 100_000


def test_PRO019_unit_negative_time_left_in_later_turns_is_counted_from_the_turn_timeout():
    assert 0 <= _internals_in_turn(2, 1, 10_000).get_time_left() <= TURN_TIMEOUT - 10_000
    assert _internals_in_turn(5, 1, 100_000).get_time_left() == 0
