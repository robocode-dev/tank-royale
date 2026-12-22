"""Interrupts the handlers of a bot that runs on its own thread, through its own blocking calls.

The shared scenarios cover the event queue alone. The Java and .NET twins are InterruptibleHandlerTest.java and
InterruptibleHandlerTest.cs.
"""
import time

import pytest

from robocode_tank_royale.bot_api.bot import Bot
from robocode_tank_royale.bot_api.events.scanned_bot_event import ScannedBotEvent
from tests.bot_api.abstract_bot_test import AbstractBotTest

pytestmark = [pytest.mark.Unit, pytest.mark.EVT]

HANDLERS = 5
# The mocked server sends a scan of turn 1 in every turn; it is too old from here on
FIRST_TURN = 5


class ScannedEveryTurnBot(Bot):
    """Is scanned in every turn from a given one, and records how far each scan handler gets."""

    def __init__(self, bot_info, server_url, blocking_call):
        super().__init__(bot_info, server_url)
        self.blocking_call = blocking_call
        self.trace = []
        self.skip_scans = 0

    def run(self):
        while self.running:
            self.go()

    def on_tick(self, event):
        if self.skip_scans > 0:
            self.skip_scans -= 1
        elif event.turn_number >= FIRST_TURN:
            self._internals.add_event(ScannedBotEvent(event.turn_number, 1, 2, 100, 0, 0, 0, 0))

    def on_scanned_bot(self, event):
        if event.turn_number < FIRST_TURN:
            return
        self.trace.append(f"begin {event.turn_number}")
        self.blocking_call(self)
        self.trace.append(f"end {event.turn_number}")


class InterruptibleHandlerTest(AbstractBotTest):

    def trace_of(self, blocking_call):
        bot = ScannedEveryTurnBot(self.bot_info, self.server.server_url, blocking_call)
        self._bots.append(bot)
        self.start_async(bot)
        self.assertTrue(self.server.await_bot_ready(2000))
        deadline = time.monotonic() + 8
        while sum(entry.startswith("begin") for entry in bot.trace) < HANDLERS:
            self.assertLess(time.monotonic(), deadline, bot.trace)
            self.server.continue_bot_intent()
            time.sleep(0.005)
        return list(bot.trace)

    def assert_every_handler_ends(self, trace):
        for begin, end in zip(trace[::2], trace[1::2]):
            self.assertTrue(begin.startswith("begin"), trace)
            self.assertEqual(end, begin.replace("begin", "end"))

    def test_TR_API_EVT_012_interruptible_handler_ends_at_its_blocking_call(self):
        def call(bot):
            bot.set_interruptible(True)
            bot.go()

        trace = self.trace_of(call)
        self.assertTrue(all(entry.startswith("begin") for entry in trace), trace)

    def test_TR_API_EVT_012_handler_that_is_not_interruptible_runs_to_its_end(self):
        self.assert_every_handler_ends(self.trace_of(lambda bot: bot.go()))

    def test_TR_API_EVT_013_scan_handler_ends_at_its_rescan(self):
        trace = self.trace_of(lambda bot: bot.rescan())
        self.assertTrue(all(entry.startswith("begin") for entry in trace), trace)

    def test_TR_API_EVT_013_scan_handler_is_not_interruptible_after_its_rescan(self):
        def call(bot):
            # The first scan after the rescan would interrupt it, so the rescan is made in a turn without a scan
            bot.skip_scans = 1
            bot.rescan()
            bot.go()

        self.assert_every_handler_ends(self.trace_of(call))
