import queue
import threading
import unittest
from typing import Callable
from robocode_tank_royale.bot_api.bot import Bot
from robocode_tank_royale.schema.bot_intent import BotIntent
from tests.bot_api.abstract_bot_test import AbstractBotTest
import pytest
pytestmark = [pytest.mark.CMD, pytest.mark.TR_API_CMD_003]
import time

class RadarTestBot(Bot):
    """Runs the requested commands on the bot's own thread, like Java's RadarTestBot.

    The rescan flag is cleared when an intent has been sent, so a flag that another thread sets meanwhile is lost.
    """

    def __init__(self, bot_info, server_url):
        super().__init__(bot_info, server_url)
        self._blocking_rescan_requested = threading.Event()
        self._pending_commands: "queue.SimpleQueue[Callable[[], None]]" = queue.SimpleQueue()

    def run(self) -> None:
        while self.running:
            if self._blocking_rescan_requested.is_set():
                self._blocking_rescan_requested.clear()
                self.rescan()
            else:
                try:
                    self._pending_commands.get_nowait()()
                except queue.Empty:
                    pass
                self.go()

    def request_blocking_rescan(self) -> None:
        self._blocking_rescan_requested.set()

    def request_command(self, command: Callable[[], None]) -> None:
        self._pending_commands.put(command)


class CommandsRadarTest(AbstractBotTest):
    """Radar commands test class (TR-API-CMD-003)."""

    def start_radar_bot(self) -> RadarTestBot:
        """Start a bot without draining the initial intent.

        Mirrors Java's startRadarBot(): waits for the first tick but leaves the
        initial intent pending at the server. await_expected_intent() skips it.
        """
        bot = RadarTestBot(self.bot_info, self.server.server_url)
        self._bots.append(bot)
        self.start_async(bot)
        if not self.server.await_bot_ready(2000):
            raise TimeoutError("Bot failed to become ready")
        return bot

    def await_expected_intent(self, predicate: Callable[[BotIntent], bool]) -> None:
        """Wait for an intent that satisfies a predicate.

        Mirrors Java's awaitExpectedIntent(): continue first, then await,
        then reset only after a non-matching intent.
        """
        start_time = time.time()
        count = 0
        while time.time() - start_time < 10:
            count += 1
            self.server.continue_bot_intent()
            if self.server.await_bot_intent(2000):
                intent = self.server.get_bot_intent()
                if predicate(intent):
                    return
                self.server.reset_bot_intent_latch()
        self.fail("Timed out waiting for expected intent")

    def test_rescan_intent(self) -> None:
        """set_rescan() sets the rescan flag in the intent."""
        bot = self.start_radar_bot()

        bot.request_command(bot.set_rescan)
        self.await_expected_intent(lambda intent: intent.rescan is True)

    def test_blocking_rescan(self) -> None:
        """rescan() blocking call sets the rescan flag in the intent."""
        bot = self.start_radar_bot()

        # rescan() must run on the bot's own thread because it blocks until the next turn
        bot.request_blocking_rescan()
        self.await_expected_intent(lambda intent: intent.rescan is True)

    def test_adjust_radar_body(self) -> None:
        """adjust_radar_for_body_turn sets the flag in the intent."""
        bot = self.start_radar_bot()

        # Test True
        bot.adjust_radar_for_body_turn = True
        self.await_expected_intent(lambda intent: intent.adjust_radar_for_body_turn is True)

        # Test False
        bot.adjust_radar_for_body_turn = False
        self.await_expected_intent(lambda intent: intent.adjust_radar_for_body_turn is False)

    def test_adjust_radar_gun(self) -> None:
        """adjust_radar_for_gun_turn sets the flag in the intent."""
        bot = self.start_radar_bot()

        # Test True
        bot.adjust_radar_for_gun_turn = True
        self.await_expected_intent(lambda intent: intent.adjust_radar_for_gun_turn is True)

        # Test False
        bot.adjust_radar_for_gun_turn = False
        self.await_expected_intent(lambda intent: intent.adjust_radar_for_gun_turn is False)

if __name__ == "__main__":
    unittest.main()
