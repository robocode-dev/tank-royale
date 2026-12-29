import itertools
import pytest
import json
import os
import math
import sys
from typing import Any, List, Dict, Optional, Set
from unittest.mock import MagicMock

# Add src to path
sys.path.append(os.path.join(os.path.dirname(__file__), '../src'))

from robocode_tank_royale.bot_api.internal.base_bot_internals import BaseBotInternals
from robocode_tank_royale.bot_api.internal.intent_validator import IntentValidator
from robocode_tank_royale.bot_api.internal.json_util import MessageEncoder
from robocode_tank_royale.bot_api.util.color_util import ColorUtil
from robocode_tank_royale.bot_api.internal.event_priorities import EventPriorities
from robocode_tank_royale.bot_api.internal.event_queue import EventQueue
from robocode_tank_royale.bot_api.internal.thread_interrupted_exception import ThreadInterruptedException
from robocode_tank_royale.bot_api.internal.bot_event_handlers import BotEventHandlers
from robocode_tank_royale.bot_api.base_bot import BaseBot as BaseBotClass
from robocode_tank_royale.bot_api.bot_exception import BotException
from robocode_tank_royale.bot_api.team_message_batch import TeamMessageBatch
from robocode_tank_royale.bot_api.bot_info import BotInfo
from robocode_tank_royale.bot_api.initial_position import InitialPosition
from robocode_tank_royale.bot_api.graphics import Color
from robocode_tank_royale.bot_api import constants
from robocode_tank_royale.bot_api.game_type import GameType
from robocode_tank_royale.bot_api.default_event_priority import DefaultEventPriority
from robocode_tank_royale.bot_api.events import *
from robocode_tank_royale.bot_api.bullet_state import BulletState

SHARED_TESTS_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), "../../tests/shared"))

def get_shared_test_cases():
    test_cases = []
    if not os.path.exists(SHARED_TESTS_DIR):
        return test_cases

    for filename in os.listdir(SHARED_TESTS_DIR):
        if filename.endswith(".json") and not filename.endswith("schema.json"):
            with open(os.path.join(SHARED_TESTS_DIR, filename), 'r') as f:
                suite = json.load(f)
                for test in suite['tests']:
                    test_cases.append((suite['suite'], test))
    return test_cases

def parse_arg(arg: Any) -> Any:
    if arg == "NaN":
        return float('nan')
    if arg == "Infinity":
        return float('inf')
    if arg == "-Infinity":
        return float('-inf')
    if isinstance(arg, dict) and 'r' in arg:
        return Color.from_rgba(arg['r'], arg['g'], arg['b'], arg.get('a', 255))
    return arg

def get_constant(name):
    # Try constants module
    if hasattr(constants, name):
        return getattr(constants, name)
    # Try GameType
    if hasattr(GameType, name):
        return getattr(GameType, name)
    # Try DefaultEventPriority (with normalization)
    normalized = name.replace("Event", "")
    import re
    normalized = re.sub(r'([a-z])([A-Z])', r'\1_\2', normalized).upper()
    if hasattr(DefaultEventPriority, normalized):
        return getattr(DefaultEventPriority, normalized)
    # Fallback to direct name in DefaultEventPriority
    if hasattr(DefaultEventPriority, name):
        return getattr(DefaultEventPriority, name)
    return None

def create_event(event_name):
    if event_name == "BotDeathEvent": return BotDeathEvent(turn_number=0, victim_id=0)
    if event_name == "WonRoundEvent": return WonRoundEvent(turn_number=0)
    if event_name == "SkippedTurnEvent": return SkippedTurnEvent(turn_number=0)
    if event_name == "BotHitBotEvent": return HitBotEvent(turn_number=0, victim_id=0, energy=0, x=0, y=0, rammed=False)
    if event_name == "BotHitWallEvent": return HitWallEvent(turn_number=0)
    if event_name == "BulletFiredEvent": return BulletFiredEvent(turn_number=0, bullet=MagicMock(spec=BulletState))
    if event_name == "BulletHitBotEvent": return BulletHitBotEvent(turn_number=0, victim_id=0, bullet=MagicMock(spec=BulletState), damage=0, energy=0)
    if event_name == "BulletHitBulletEvent": return BulletHitBulletEvent(turn_number=0, bullet=MagicMock(spec=BulletState), hit_bullet=MagicMock(spec=BulletState))
    if event_name == "BulletHitWallEvent": return BulletHitWallEvent(turn_number=0, bullet=MagicMock(spec=BulletState))
    if event_name == "HitByBulletEvent": return HitByBulletEvent(turn_number=0, bullet=MagicMock(spec=BulletState), damage=0, energy=0)
    if event_name == "ScannedBotEvent": return ScannedBotEvent(turn_number=0, scanned_by_bot_id=0, scanned_bot_id=0, energy=0, x=0, y=0, direction=0, speed=0)
    if event_name == "CustomEvent": return CustomEvent(turn_number=0, condition=Condition(name="test", callable=lambda: True))
    if event_name == "TeamMessageEvent": return TeamMessageEvent(turn_number=0, message="test", sender_id=0)
    if event_name == "TickEvent": return TickEvent(turn_number=0, round_number=0, bot_state=None, bullet_states=[], events=[])
    if event_name == "DeathEvent": return DeathEvent(turn_number=0)
    if event_name == "HitWallEvent": return HitWallEvent(turn_number=0)
    if event_name == "HitBotEvent": return HitBotEvent(turn_number=0, victim_id=0, energy=0, x=0, y=0, rammed=False)
    raise ValueError(f"Unknown event: {event_name}")

def create_event_at(event_name, turn_number, sequence=0):
    if event_name == "WonRoundEvent":   return WonRoundEvent(turn_number=turn_number)
    if event_name == "DeathEvent":      return DeathEvent(turn_number=turn_number)
    if event_name == "ScannedBotEvent": return ScannedBotEvent(turn_number=turn_number, scanned_by_bot_id=0, scanned_bot_id=0, energy=0, x=0, y=0, direction=0, speed=0)
    if event_name == "SkippedTurnEvent":return SkippedTurnEvent(turn_number=turn_number)
    if event_name == "HitWallEvent":    return HitWallEvent(turn_number=turn_number)
    if event_name == "BotDeathEvent":   return BotDeathEvent(turn_number=turn_number, victim_id=0)
    if event_name == "TeamMessageEvent":return TeamMessageEvent(turn_number=turn_number, message=str(sequence), sender_id=0)
    if event_name == "TickEvent":       return TickEvent(turn_number=turn_number, round_number=0, bot_state=None, bullet_states=[], events=[])
    raise ValueError(f"Unknown event for scenario: {event_name}")

@pytest.mark.Unit
@pytest.mark.parametrize("suite_name, test_case", get_shared_test_cases(), ids=lambda x: f"{x[0]} | {x[1]['id']}" if isinstance(x, tuple) else x)
def test_shared(suite_name, test_case):
    if test_case.get('type') == 'scenario':
        _run_scenario(test_case)
        return
    if test_case.get('type') == 'botDefault':
        _run_bot_default(test_case)
        return

    mock_bot = MagicMock()
    mock_bot.energy = 100.0
    mock_bot.gun_heat = 0.0
    
    internals = BaseBotInternals(mock_bot, None, "ws://localhost", None)
    
    setup = test_case.get('setup', {})
    if 'energy' in setup: mock_bot.energy = float(setup['energy'])
    if 'gunHeat' in setup: mock_bot.gun_heat = float(setup['gunHeat'])
    if 'maxSpeed' in setup: internals.set_max_speed(float(setup['maxSpeed']))
    if 'maxTurnRate' in setup: internals.set_max_turn_rate(float(setup['maxTurnRate']))
    if 'maxGunTurnRate' in setup: internals.max_gun_turn_rate = float(setup['maxGunTurnRate'])
    if 'maxRadarTurnRate' in setup: internals.max_radar_turn_rate = float(setup['maxRadarTurnRate'])
    if 'firepower' in setup: internals.set_fire(float(setup['firepower']))

    last_action_value = [None]
    
    def run_action():
        args = [parse_arg(a) for a in test_case.get('args', [])]
        method = test_case['method']
        
        if method == "setFire":
            last_action_value[0] = internals.set_fire(args[0])
        elif method == "setTurnRate":
            internals.turn_rate = args[0]
        elif method == "setGunTurnRate":
            internals.gun_turn_rate = args[0]
        elif method == "setRadarTurnRate":
            internals.radar_turn_rate = args[0]
        elif method == "setTargetSpeed":
            internals.target_speed = args[0]
        elif method == "setMaxSpeed":
            internals.set_max_speed(args[0])
        elif method == "setMaxTurnRate":
            internals.set_max_turn_rate(args[0])
        elif method == "getNewTargetSpeed":
            last_action_value[0] = IntentValidator.get_new_target_speed(args[0], args[1], args[2])
        elif method == "getDistanceTraveledUntilStop":
            last_action_value[0] = IntentValidator.get_distance_traveled_until_stop(args[0], args[1])
        elif method == "getRequestedGunTurn":
            last_action_value[0] = IntentValidator.get_requested_gun_turn(*args)
        elif method == "getRequestedRadarTurn":
            last_action_value[0] = IntentValidator.get_requested_radar_turn(*args)
        elif method == "BotInfo":
            last_action_value[0] = BotInfo(
                args[0], args[1], args[2],
                args[3] if len(args) > 3 else None,
                args[4] if len(args) > 4 else None,
                args[5] if len(args) > 5 else None,
                set(args[6]) if len(args) > 6 and args[6] else None,
                args[7] if len(args) > 7 else None,
                args[8] if len(args) > 8 else None
            )
        elif method == "initialPositionFromBotInfoJson":
            last_action_value[0] = initial_position_from_bot_info_json(args[0])
        elif method == "fromRgb":
            last_action_value[0] = Color.from_rgb(args[0], args[1], args[2])
        elif method == "fromRgba":
            last_action_value[0] = Color.from_rgba(args[0], args[1], args[2], args[3])
        elif method == "colorToHex":
            last_action_value[0] = IntentValidator.color_to_schema(args[0])
        elif method == "parseColorText":
            last_action_value[0] = ColorUtil.from_string(args[0])
        elif method == "teamMessageColorText":
            last_action_value[0] = json.loads(json.dumps({"color": args[0]}, cls=MessageEncoder))["color"]
        elif method == "colorTextRoundTrip":
            last_action_value[0] = json.loads(json.dumps({"color": ColorUtil.from_string(args[0])}, cls=MessageEncoder))["color"]
        elif method == "getColorConstant":
            last_action_value[0] = getattr(Color, args[0].upper())
        elif method == "getConstant":
            last_action_value[0] = get_constant(args[0])
        elif method == "createTeamMessageBatch":
            last_action_value[0] = list(TeamMessageBatch(args[0]).messages)
        elif method == "isCritical":
            last_action_value[0] = create_event(args[0]).critical
        elif method == "getDefaultPriority":
            last_action_value[0] = get_constant(args[0])
        elif method == "calcBulletSpeed":
            last_action_value[0] = BaseBotClass.calc_bullet_speed(None, args[0])
        elif method == "calcMaxTurnRate":
            last_action_value[0] = BaseBotClass.calc_max_turn_rate(None, args[0])
        elif method == "calcGunHeat":
            last_action_value[0] = BaseBotClass.calc_gun_heat(None, args[0])
        elif method == "calcBearing":
            self_direction = args[0] if len(args) == 2 else 0.0
            target_direction = args[1] if len(args) == 2 else args[0]
            last_action_value[0] = BaseBotClass.normalize_relative_angle(None, target_direction - self_direction)
        elif method == "normalizeAbsoluteAngle":
            last_action_value[0] = BaseBotClass.normalize_absolute_angle(None, args[0])
        elif method == "normalizeRelativeAngle":
            last_action_value[0] = BaseBotClass.normalize_relative_angle(None, args[0])
        else:
            pytest.fail(f"Method {method} not implemented in runner")

    expected = test_case['expected']
    if 'throws' in expected:
        with pytest.raises((ValueError, Exception)):
            run_action()
    else:
        run_action()
        
        if 'returns' in expected:
            exp_ret = parse_arg(expected['returns'])
            if isinstance(exp_ret, float) and math.isnan(exp_ret):
                assert math.isnan(last_action_value[0])
            elif isinstance(exp_ret, float):
                assert last_action_value[0] == pytest.approx(exp_ret)
            elif isinstance(exp_ret, str) and exp_ret.startswith("#"):
                actual_ret = last_action_value[0]
                if hasattr(actual_ret, 'value'):
                    actual_ret = actual_ret.value
                assert actual_ret.lower() == exp_ret.lower()
            else:
                assert last_action_value[0] == exp_ret

        intent = internals.bot_intent
        for key, val in expected.items():
            if key in ('returns', 'throws'):
                continue
            
            actual = None
            if key == "firepower": actual = intent.firepower or 0.0
            elif key == "turnRate": actual = intent.turn_rate
            elif key == "gunTurnRate": actual = intent.gun_turn_rate
            elif key == "radarTurnRate": actual = intent.radar_turn_rate
            elif key == "getGunTurnRate": actual = internals.gun_turn_rate
            elif key == "getRadarTurnRate": actual = internals.radar_turn_rate
            elif key == "targetSpeed": actual = intent.target_speed
            elif key == "maxSpeed": actual = internals.max_speed
            elif key == "maxTurnRate": actual = internals.max_turn_rate
            elif isinstance(last_action_value[0], Color):
                c = last_action_value[0]
                if key == "r": actual = c.red
                elif key == "g": actual = c.green
                elif key == "b": actual = c.blue
                elif key == "a": actual = c.alpha
            elif isinstance(last_action_value[0], BotInfo):
                info = last_action_value[0]
                if key == "name": actual = info.name
                elif key == "version": actual = info.version
                elif key == "authors": actual = info.authors
                elif key == "countryCodes": actual = info.country_codes

            if actual is not None:
                if isinstance(val, float):
                    assert actual == pytest.approx(val)
                else:
                    assert actual == val


def initial_position_from_bot_info_json(initial_position):
    """The initial position of a bot whose JSON file has the given value, with "random" for each left-out value."""
    data = {"name": "Bot", "version": "1.0", "authors": ["Author"]}
    if initial_position is not None:
        data["initialPosition"] = initial_position
    position = BotInfo.from_json(json.dumps(data)).initial_position
    if position is None:
        return "none"
    values = (position.x, position.y, position.direction)
    return ",".join("random" if value is None else str(int(value)) for value in values)


def _run_scenario(test_case):
    mock_internals = MagicMock()
    mock_internals.conditions = []
    tick = MagicMock()
    tick.turn_number = 1
    mock_internals.current_tick_or_throw = tick
    handlers = MagicMock(spec=BotEventHandlers)
    queue = EventQueue(mock_internals, handlers)

    trace = []
    on_next = {}
    original_priorities = {}
    sequence = itertools.count()

    def handle(event):
        name = type(event).__name__
        trace.append(f"begin {name}@{event.turn_number}")
        handler = on_next.pop(name, None)
        if handler is not None:
            handler()
        trace.append(f"end {name}@{event.turn_number}")

    handlers.fire_event.side_effect = handle

    def run_steps(steps):
        for step in steps:
            action = step.get('action')
            if action == 'addEvent':
                for _ in range(step.get('repeat', 1)):
                    queue.add_event(create_event_at(step['eventType'], step['turnNumber'], next(sequence)))
            elif action == 'dispatchEvents':
                queue.dispatch_events(step['atTurn'])
            elif action == 'dispatchLastEvents':
                queue.run_outside_handler(lambda turn=step['atTurn']: queue.dispatch_events(turn))
            elif action == 'stopped':
                raise ThreadInterruptedException()
            elif action == 'clear':
                queue.clear()
            elif action == 'setInterruptible':
                queue.set_current_event_interruptible(step['interruptible'])
            elif action == 'rescan':
                queue.run_interruptible_by(ScannedBotEvent, lambda nested=step['steps']: run_steps(nested))
            elif action == 'setPriority':
                event_class = type(create_event_at(step['eventType'], 0, 0))
                original_priorities.setdefault(event_class, EventPriorities.get_priority(event_class))
                EventPriorities.set_priority(event_class, step['priority'])
            elif action == 'onEvent':
                on_next[step['eventType']] = lambda nested=step['steps']: run_steps(nested)
            else:
                raise ValueError(f"Unknown scenario action: {action}")

    try:
        run_steps(test_case.get('steps', []))
    finally:
        for event_class, priority in original_priorities.items():
            EventPriorities.set_priority(event_class, priority)

    expect_after = test_case.get('expectAfter', {})
    if 'dispatchOrder' in expect_after:
        expected_order = expect_after['dispatchOrder']
        fired_calls = handlers.fire_event.call_args_list
        assert len(fired_calls) == len(expected_order), f"Dispatch count mismatch: got {len(fired_calls)}, expected {len(expected_order)}"
        for i, expected_type in enumerate(expected_order):
            actual = fired_calls[i][0][0]
            assert type(actual).__name__ == expected_type, f"Event at index {i}: got {type(actual).__name__}, expected {expected_type}"
    if 'dispatchedMessages' in expect_after:
        actual_messages = [call[0][0].message for call in handlers.fire_event.call_args_list
                           if isinstance(call[0][0], TeamMessageEvent)]
        assert actual_messages == expect_after['dispatchedMessages'], "Team message dispatch order mismatch"
    if 'queueSize' in expect_after:
        expected_size = expect_after['queueSize']
        assert len(queue.events) == expected_size, f"Queue size mismatch: got {len(queue.events)}, expected {expected_size}"
    if 'handlerTrace' in expect_after:
        assert trace == expect_after['handlerTrace'], "Handler trace mismatch"


def _run_bot_default(test_case):
    class BotDefaultStub(BaseBotClass):
        def __init__(self):
            super().__init__(BotInfo(name="StubBot", version="1.0", authors=["Author"]))
        def run(self): pass

    bot = BotDefaultStub()

    setup = test_case.get("setup") or {}
    if "initialPosition" in setup:
        values = setup["initialPosition"]
        bot._internals.initial_position = InitialPosition(
            values.get("x"), values.get("y"), values.get("direction")
        )

    method_map = {
        "getMyId":                  lambda: bot.my_id,
        "getVariant":               lambda: bot.variant,
        "getVersion":               lambda: bot.version,
        "getEnergy":                lambda: bot.energy,
        "getX":                     lambda: bot.x,
        "getY":                     lambda: bot.y,
        "getDirection":             lambda: bot.direction,
        "getGunDirection":          lambda: bot.gun_direction,
        "getRadarDirection":        lambda: bot.radar_direction,
        "getSpeed":                 lambda: bot.speed,
        "getGunHeat":               lambda: bot.gun_heat,
        "getBulletStates":          lambda: bot.bullet_states,
        "getEvents":                lambda: bot.events,
        "getArenaWidth":            lambda: bot.arena_width,
        "getArenaHeight":           lambda: bot.arena_height,
        "getGameType":              lambda: bot.game_type,
        "isAdjustGunForBodyTurn":   lambda: bot.adjust_gun_for_body_turn,
        "isAdjustRadarForBodyTurn": lambda: bot.adjust_radar_for_body_turn,
        "isAdjustRadarForGunTurn":  lambda: bot.adjust_radar_for_gun_turn,
    }

    call = method_map.get(test_case['method'])
    if call is None:
        pytest.fail(f"Unknown botDefault method: {test_case['method']}")

    expected = test_case['expected']
    if 'throws' in expected:
        with pytest.raises(BotException):
            call()
    elif 'returns' in expected:
        result = call()
        exp = expected['returns']
        if isinstance(exp, (int, float)):
            assert result == pytest.approx(exp)
        else:
            assert result == exp
    elif 'returnsEmpty' in expected:
        result = call()
        assert len(result) == 0, f"Expected empty collection but got {len(result)} items"
