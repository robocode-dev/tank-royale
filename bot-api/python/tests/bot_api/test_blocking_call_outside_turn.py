"""
Makes blocking calls in the handlers that run when the bot has no turn to take. Such a call ends its handler, and
nothing else (EVH-004). The Java and .NET twins are BlockingCallOutsideTurnTest.java and BlockingCallOutsideTurnTest.cs,
and the TypeScript twin is in BotLifecycle.test.ts.
"""
import json
import threading
import time
from typing import Callable

import pytest

from robocode_tank_royale.bot_api import Bot
from tests.bot_api.abstract_bot_test import AbstractBotTest

ROUND_ENDED = {"type": "RoundEndedEventForBot", "roundNumber": 1, "turnNumber": 100}
GAME_ENDED = {"type": "GameEndedEventForBot", "numberOfRounds": 1}
GAME_STARTED = {
    "type": "GameStartedEventForBot", "myId": 1, "teammateIds": [], "startX": 0, "startY": 0, "startDirection": 0,
    "gameSetup": {
        "gameType": "classic", "arenaWidth": 800, "isArenaWidthLocked": False, "arenaHeight": 600,
        "isArenaHeightLocked": False, "minNumberOfParticipants": 2, "isMinNumberOfParticipantsLocked": False,
        "isMaxNumberOfParticipantsLocked": False, "numberOfRounds": 2, "isNumberOfRoundsLocked": False,
        "gunCoolingRate": 0.1, "isGunCoolingRateLocked": False, "maxInactivityTurns": 450,
        "isMaxInactivityTurnsLocked": False, "turnTimeout": 30000, "isTurnTimeoutLocked": False,
        "readyTimeout": 1000000, "isReadyTimeoutLocked": False, "defaultTurnsPerSecond": 30,
    },
}
RESULTS = {
    "rank": 1, "survival": 0, "lastSurvivorBonus": 0, "bulletDamage": 0, "bulletKillBonus": 0, "ramDamage": 0,
    "ramKillBonus": 0, "totalScore": 0, "firstPlaces": 0, "secondPlaces": 0, "thirdPlaces": 0,
}
WON_ROUND = {"type": "WonRoundEvent", "turnNumber": 100}


def tick(round_number: int, turn_number: int, *events: dict) -> dict:
    return {
        "type": "TickEventForBot", "roundNumber": round_number, "turnNumber": turn_number,
        "botState": {
            "isDroid": False, "energy": 100, "x": 100, "y": 100, "direction": 0, "gunDirection": 0,
            "radarDirection": 0, "radarSweep": 0, "speed": 0, "turnRate": 0, "gunTurnRate": 0, "radarTurnRate": 0,
            "gunHeat": 0, "enemyCount": 1, "isDebuggingEnabled": False,
        },
        "bulletStates": [], "events": list(events),
    }


@pytest.mark.TCK
class TestBlockingCallOutsideTurn(AbstractBotTest):

    def setUp(self) -> None:
        super().setUp()
        self.trace: list[str] = []
        self.first_round_over = threading.Event()
        self.stopped = threading.Event()

    def tearDown(self) -> None:
        self.first_round_over.set()
        super().tearDown()

    @pytest.mark.TR_API_TCK_025
    def test_blocking_call_when_a_round_ends_keeps_the_last_events_and_the_next_round(self):
        self._start_bot("round ended")

        self._send(tick(1, 100, WON_ROUND), {**ROUND_ENDED, "results": RESULTS})
        self._start_round_2()

        self._assert_trace("round ended", "won round", "tick in run 2")
        self.assertNotIn("call returned", self.trace)

    @pytest.mark.TR_API_TCK_025
    def test_blocking_call_when_a_game_ends_keeps_the_last_events_and_the_next_game(self):
        self._start_bot("game ended")

        self._send(tick(1, 100, WON_ROUND), {**GAME_ENDED, "results": RESULTS})
        self._start_next_game()

        self._assert_trace("game ended", "won round", "game started", "tick in run 2")
        self.assertNotIn("call returned", self.trace)

    @pytest.mark.TR_API_TCK_025
    def test_blocking_call_when_the_next_game_starts_sends_the_intent_and_keeps_that_game(self):
        self._start_bot("game started")
        self._send({**GAME_ENDED, "results": RESULTS})
        self._await_trace("game ended")
        self.trace.clear()

        self._start_next_game()

        # The new game has had no turn, so the call returns
        self._assert_trace("game started", "call returned", "tick in run 2")

    @pytest.mark.TR_API_TCK_025
    def test_blocking_call_when_the_connection_is_closed_lets_the_bot_stop(self):
        self._assert_that_bot_stops_when(self.server.close_connections)

    @pytest.mark.TR_API_TCK_025
    def test_blocking_call_when_the_connection_is_cut_off_lets_the_bot_stop(self):
        self._assert_that_bot_stops_when(lambda: self.server.close_connections(abort=True))

    @pytest.mark.TR_API_TCK_025
    def test_blocking_call_when_a_connection_error_occurs_lets_the_bot_stop(self):
        def fail() -> None:
            self._send({"type": "UnknownMessage"})
            self._start_round_2()

        self._assert_that_bot_stops_when(fail)
        time.sleep(0.2)
        self.assertNotIn("run 2", self.trace)

    @pytest.mark.TR_API_TCK_026
    def test_blocking_call_when_a_round_starts_sends_the_intent_and_returns_before_the_run(self):
        self._start_bot("round started")

        self._assert_trace("round started", "call returned", "run 1")
        # The first run sends nothing, so this is the intent of the blocking call
        self.server.continue_bot_intent()
        self.assertTrue(self.server.await_bot_intent(5000), "the server receives the intent")
        self.assertGreater(self.server.get_bot_intent().target_speed, 0)

    def _assert_that_bot_stops_when(self, connection_is_lost: Callable[[], None]) -> None:
        bot = self._start_bot("connection lost")

        self._send(tick(1, 100, WON_ROUND))
        self._await_trace("tick 100 received")
        connection_is_lost()

        self.assertTrue(self.stopped.wait(5), "start() returns")
        self.assertFalse(bot.running)
        self._assert_trace("connection lost", "won round")
        self.assertNotIn("call returned", self.trace)

    def _send(self, *messages: dict) -> None:
        for message in messages:
            self.server.send_raw(json.dumps(message))

    def _start_round_2(self) -> None:
        self._send({"type": "RoundStartedEvent", "roundNumber": 2}, tick(2, 1))

    def _start_next_game(self) -> None:
        self.server.reset_bot_ready_event()
        self._send(GAME_STARTED)
        self._send_first_tick()

    def _send_first_tick(self) -> None:
        """Send the first tick of a game. The server starts the round when the bot is ready."""
        self.assertTrue(self.server.await_bot_ready_message(5000), "the bot is ready")
        self._send(tick(1, 1))

    def _start_bot(self, blocking_handler: str) -> Bot:
        """Start a bot that makes a blocking call in the given handler, and wait until it runs."""
        bot = self._tracing_bot(blocking_handler)

        def start() -> None:
            bot.start()
            self.stopped.set()

        threading.Thread(target=start, daemon=True).start()
        self._send_first_tick()
        self._await_trace("run 1")
        return bot

    def _await_trace(self, entry: str) -> None:
        deadline = time.monotonic() + 5
        while entry not in self.trace and time.monotonic() < deadline:
            time.sleep(0.005)
        self.assertIn(entry, self.trace)

    def _assert_trace(self, *expected: str) -> None:
        """Assert that the entries were traced in this order."""
        self._await_trace(expected[-1])
        entries = iter(self.trace)
        self.assertTrue(all(entry in entries for entry in expected), f"{expected} in {self.trace}")

    def _tracing_bot(self, blocking_handler: str) -> Bot:
        """A bot that leaves the events in the queue in its first run, and plays in the next."""
        trace, first_round_over = self.trace, self.first_round_over

        class TracingBot(Bot):
            runs = 0

            def _handle(self, handler: str) -> None:
                trace.append(handler)
                if handler == blocking_handler:
                    self.go()  # ends the handler when the bot has had a turn, because it has no other turn to take
                    trace.append("call returned")

            def run(self) -> None:
                self.runs += 1
                trace.append(f"run {self.runs}")
                if self.runs == 1:
                    while self.turn_number != 100 and not first_round_over.wait(0.001):
                        pass
                    trace.append("tick 100 received")
                    first_round_over.wait(10)
                    return
                while self.running:
                    self.go()

            def on_tick(self, event) -> None:
                trace.append(f"tick in run {self.runs}")

            def on_won_round(self, event) -> None:
                trace.append("won round")

            def on_round_started(self, event) -> None:
                trace.append("round started")
                if blocking_handler == "round started":
                    self.forward(100)  # repeats go() until the bot has moved
                    trace.append("call returned")

            def on_round_ended(self, event) -> None:
                self._handle("round ended")

            def on_game_started(self, event) -> None:
                if self.runs == 0:
                    trace.append("game started")  # the mocked server takes no intent before the bot is ready
                else:
                    self._handle("game started")

            def on_game_ended(self, event) -> None:
                self._handle("game ended")

            def on_disconnected(self, event) -> None:
                self._handle("connection lost")

            def on_connection_error(self, event) -> None:
                self._handle("connection lost")

        return TracingBot(self.bot_info, self.server.server_url)
