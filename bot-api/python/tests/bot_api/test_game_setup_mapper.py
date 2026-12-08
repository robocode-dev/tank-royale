"""PRO-019: the Bot API reports the first-turn timeout of the game setup, or the turn timeout when it is absent."""
import pytest

from robocode_tank_royale.bot_api.internal.base_bot_internals import time_left_micros
from robocode_tank_royale.bot_api.mapper.game_setup_mapper import GameSetupMapper
from robocode_tank_royale.schema import GameSetup as SchemaGameSetup

pytestmark = [pytest.mark.Unit, pytest.mark.PRO_019]


def _schema_setup(first_turn_timeout):
    return SchemaGameSetup(
        game_type="classic",
        arena_width=801,
        is_arena_width_locked=False,
        arena_height=602,
        is_arena_height_locked=False,
        min_number_of_participants=2,
        is_min_number_of_participants_locked=False,
        is_max_number_of_participants_locked=False,
        number_of_rounds=13,
        is_number_of_rounds_locked=False,
        gun_cooling_rate=0.25,
        is_gun_cooling_rate_locked=False,
        max_inactivity_turns=451,
        is_max_inactivity_turns_locked=False,
        turn_timeout=30_007,
        is_turn_timeout_locked=False,
        ready_timeout=1_000_003,
        is_ready_timeout_locked=False,
        default_turns_per_second=30,
        first_turn_timeout=first_turn_timeout,
    )


def test_PRO019_unit_positive_first_turn_timeout_is_reported_from_the_game_setup():
    setup = GameSetupMapper.map(_schema_setup(300_011))

    assert setup.first_turn_timeout == 300_011
    assert setup.turn_timeout == 30_007
    assert setup.ready_timeout == 1_000_003
    assert setup.max_inactivity_turns == 451


def test_PRO019_unit_negative_absent_first_turn_timeout_is_reported_as_the_turn_timeout():
    setup = GameSetupMapper.map(_schema_setup(None))

    assert setup.first_turn_timeout == 30_007


def test_PRO019_unit_positive_time_left_in_turn_1_is_counted_from_the_first_turn_timeout():
    setup = GameSetupMapper.map(_schema_setup(300_011))

    assert time_left_micros(setup, 1, 100_000) == 200_011


def test_PRO019_unit_negative_time_left_in_later_turns_is_counted_from_the_turn_timeout():
    setup = GameSetupMapper.map(_schema_setup(300_011))

    assert time_left_micros(setup, 2, 10_000) == 20_007
    assert time_left_micros(setup, 2, 100_000) == 0
