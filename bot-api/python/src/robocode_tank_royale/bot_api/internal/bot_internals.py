from typing import Callable, TYPE_CHECKING
import copy
import math

if TYPE_CHECKING:
    from ..bot import Bot

from .base_bot_internals import BaseBotInternals
from .stop_resume_listener_abs import StopResumeListenerABC
from .thread_interrupted_exception import ThreadInterruptedException
from ..events import TickEvent, HitBotEvent, ScannedBotEvent
from ..constants import MAX_SPEED


class _Order:
    """A move or turn that the bot has asked for, either until an amount is made or at a rate until it asks for another."""

    def __init__(self, remaining: float = 0.0, continuous_rate: float | None = None):
        self.remaining = remaining
        self.continuous_rate = continuous_rate
        self.is_over_driving = False  # only used for a move

    @classmethod
    def continuous(cls, rate: float) -> "_Order":
        return cls(math.inf if rate > 0 else -math.inf if rate < 0 else 0.0, rate)

    @property
    def rate(self) -> float:
        """The rate to ask for. The base internals limit it."""
        return self.remaining if self.continuous_rate is None else self.continuous_rate

    def count_turn(self, made: float) -> None:
        if abs(self.remaining) <= abs(made):
            self.remaining = 0.0
        else:
            self.remaining -= made
            if _is_near_zero(self.remaining):
                self.remaining = 0.0


class _Orders:
    """What the bot has asked its body, gun and radar to do. It stands still until it asks for something."""

    def __init__(self) -> None:
        self.move = _Order.continuous(0.0)
        self.turn = _Order()
        self.gun_turn = _Order()
        self.radar_turn = _Order()


def _is_near_zero(x: float) -> bool:
    return abs(x) < 1e-5


class BotInternals(StopResumeListenerABC):
    def __init__(self, bot: "Bot", base_bot_internals: BaseBotInternals):
        self._base_bot_internals = base_bot_internals
        self._bot = bot
        self._base_bot_internals.stop_resume_listener = self
        self._base_bot_internals.send_intent_handler = self._remember_sent_orders

        self._clear_remaining()

        # Internal handlers are used for maintaining internal state only
        handlers = self._base_bot_internals.internal_event_handlers

        def _stop_thread(_: ...) -> None:
            self._base_bot_internals.stop_thread()

        # Priority 110 ensures _process_turn() runs BEFORE BaseBotInternals._on_next_turn (priority 100)
        # which calls notify_all() to wake up the bot thread. This prevents a race condition
        # where the bot thread wakes up before turn_remaining/distance_remaining are updated.
        handlers.on_next_turn.subscribe(self.on_next_turn, 110)

        # Stop the previous bot thread before BaseBotInternals._on_round_started (priority 100)
        # clears the previous tick and event queue. Otherwise a custom-event condition still
        # running on the old thread can read state after the tick is cleared.
        handlers.on_round_started.subscribe(self._on_round_started_stop, 110)
        # Start the replacement only after BaseBotInternals._on_round_started has reset state. A
        # replacement started too early can observe the previous round's tick as its first tick.
        handlers.on_round_started.subscribe(lambda _: self._on_round_started_prewarm(), 90)

        handlers.on_game_aborted.subscribe(_stop_thread, 100)
        handlers.on_round_ended.subscribe(_stop_thread, 90)
        handlers.on_game_ended.subscribe(_stop_thread, 90)
        handlers.on_disconnected.subscribe(_stop_thread, 90)
        handlers.on_death.subscribe(_stop_thread, 90)
        handlers.on_hit_wall.subscribe(lambda _: self.on_hit_wall(), 90)
        handlers.on_hit_bot.subscribe(self.on_hit_bot, 90)

        # What a stopped bot resumes with
        self._saved_orders = self._orders

    def on_next_turn(self, e: TickEvent) -> None:
        """Handle the next turn event."""
        if e.turn_number == 1:
            self._on_first_turn()
        self._process_turn()

    def _on_round_started_prewarm(self) -> None:
        """Pre-warm bot thread at RoundStarted (P90) so thread is alive before turn 1 arrives."""
        self._clear_remaining()
        self._base_bot_internals.start_thread(self._bot)

    def _on_round_started_stop(self, _event: ...) -> None:
        self._base_bot_internals.stop_thread()
        self._base_bot_internals.invalidate_thread_ownership()

    def _on_first_turn(self) -> None:
        """Handle the first turn — capture initial directions for delta tracking."""
        self._clear_remaining()

    def _clear_remaining(self) -> None:
        """Clear the remaining movement and turn values."""
        self._orders = _Orders()
        # The server made the turn in the next tick with these. The bot has not sent any yet
        self._sent_orders = _Orders()
        try:
            self._previous_direction: float = self._bot.direction
            self._previous_gun_direction: float = self._bot.gun_direction
            self._previous_radar_direction: float = self._bot.radar_direction
        except Exception:
            self._previous_direction = 0.0
            self._previous_gun_direction = 0.0
            self._previous_radar_direction = 0.0
        self._previous_gun_turn_made: float = self._base_bot_internals.gun_turn_made
        self._previous_radar_turn_made: float = self._base_bot_internals.radar_turn_made

    def _remember_sent_orders(self) -> None:
        # A shallow copy holds the same orders, so what is counted in the copy is counted in the orders as well
        self._sent_orders = copy.copy(self._orders)

    @property
    def distance_remaining(self) -> float:
        return self._orders.move.remaining

    @property
    def turn_remaining(self) -> float:
        return self._orders.turn.remaining

    @property
    def gun_turn_remaining(self) -> float:
        return self._orders.gun_turn.remaining

    @property
    def radar_turn_remaining(self) -> float:
        return self._orders.radar_turn.remaining

    def _process_turn(self) -> None:
        """Process the bot's turn, updating movement and turn values."""
        if self._bot.disabled:
            self._clear_remaining()
        else:
            self._count_turn()
            self._apply_orders()

    def _count_turn(self) -> None:
        """Count what the server made in the turn that has ended. It made the orders in the last intent it got."""
        body_turn = self._bot.calc_delta_angle(self._bot.direction, self._previous_direction)
        gun_turn = self._bot.calc_delta_angle(self._bot.gun_direction, self._previous_gun_direction)
        radar_turn = self._bot.calc_delta_angle(self._bot.radar_direction, self._previous_radar_direction)
        self._previous_direction = self._bot.direction
        self._previous_gun_direction = self._bot.gun_direction
        self._previous_radar_direction = self._bot.radar_direction

        # What the body and gun carry the parts above them is not a part of the turn that the bot has asked for
        base = self._base_bot_internals
        requested_gun_turn = base.get_requested_gun_turn(body_turn, gun_turn, self._previous_gun_turn_made)
        requested_radar_turn = base.get_requested_radar_turn(
            body_turn, gun_turn, radar_turn, self._previous_radar_turn_made
        )
        self._previous_gun_turn_made = base.gun_turn_made
        self._previous_radar_turn_made = base.radar_turn_made

        made = self._sent_orders
        made.turn.count_turn(body_turn)
        made.gun_turn.count_turn(requested_gun_turn)
        made.radar_turn.count_turn(requested_radar_turn)
        self._count_move(made.move)

    def _apply_orders(self) -> None:
        """Set what the next intent asks for from what is left of the orders."""
        while True:
            orders = self._orders
            self._apply(orders)
            if orders is self._orders:
                return
            # The bot stopped or resumed in the meantime

    def _apply(self, orders: _Orders) -> None:
        base = self._base_bot_internals
        base.turn_rate = orders.turn.rate
        base.gun_turn_rate = orders.gun_turn.rate
        base.radar_turn_rate = orders.radar_turn.rate
        self._apply_move(orders.move)

    def _apply_move(self, move: _Order) -> None:
        base = self._base_bot_internals
        if move.continuous_rate is not None:
            base.target_speed = move.continuous_rate
        elif math.isinf(move.remaining):
            base.target_speed = MAX_SPEED if move.remaining > 0 else -MAX_SPEED
        else:
            self._set_new_target_speed(move.remaining)

    def on_hit_wall(self):
        self._end_move()

    def on_hit_bot(self, e: HitBotEvent) -> None:
        if e.rammed:
            self._end_move()

    def _end_move(self) -> None:
        # A bot that is late may already have a new order. The collision did not come from that one, so it goes on
        self._sent_orders.move.remaining = 0.0

    @property
    def turn_rate(self) -> float:
        return self._base_bot_internals.turn_rate

    @turn_rate.setter
    def turn_rate(self, x: float) -> None:
        self._orders.turn = _Order.continuous(x)
        self._base_bot_internals.turn_rate = x

    @property
    def gun_turn_rate(self) -> float:
        return self._base_bot_internals.gun_turn_rate

    @gun_turn_rate.setter
    def gun_turn_rate(self, x: float) -> None:
        self._orders.gun_turn = _Order.continuous(x)
        self._base_bot_internals.gun_turn_rate = x

    @property
    def radar_turn_rate(self) -> float:
        return self._base_bot_internals.radar_turn_rate

    @radar_turn_rate.setter
    def radar_turn_rate(self, x: float) -> None:
        self._orders.radar_turn = _Order.continuous(x)
        self._base_bot_internals.radar_turn_rate = x

    @property
    def target_speed(self) -> float | None:
        return self._base_bot_internals.target_speed

    @target_speed.setter
    def target_speed(self, speed: float) -> None:
        self._orders.move = _Order.continuous(speed)
        self._base_bot_internals.target_speed = speed

    def set_forward(self, distance: float) -> None:
        if math.isnan(distance):
            raise ValueError("'distance' cannot be NaN")
        self._set_new_target_speed(distance)
        self._orders.move = _Order(distance)

    def forward(self, distance: float) -> None:
        if self._bot.stopped:
            self._bot.go()
        else:
            self.set_forward(distance)
            self.wait_for(
                lambda: self.distance_remaining == 0.0 and self._bot.speed == 0.0
            )

    def set_turn_left(self, degrees: float) -> None:
        self._orders.turn = _Order(degrees)
        self._base_bot_internals.turn_rate = degrees

    def turn_left(self, degrees: float) -> None:
        if self._bot.stopped:
            self._bot.go()
        else:
            self.set_turn_left(degrees)
            self.wait_for(lambda: self.turn_remaining == 0)

    def set_turn_gun_left(self, degrees: float) -> None:
        self._orders.gun_turn = _Order(degrees)
        self._base_bot_internals.gun_turn_rate = degrees

    def turn_gun_left(self, degrees: float) -> None:
        if self._bot.stopped:
            self._bot.go()
        else:
            self.set_turn_gun_left(degrees)
            self.wait_for(lambda: self.gun_turn_remaining == 0)

    def set_turn_radar_left(self, degrees: float) -> None:
        self._orders.radar_turn = _Order(degrees)
        self._base_bot_internals.radar_turn_rate = degrees

    def turn_radar_left(self, degrees: float) -> None:
        if self._bot.stopped:
            self._bot.go()
        else:
            self.set_turn_radar_left(degrees)
            self.wait_for(lambda: self.radar_turn_remaining == 0)

    def fire(self, firepower: float) -> None:
        self._bot.set_fire(firepower)
        self._bot.go()

    def rescan(self) -> None:
        self._bot.set_rescan()
        self._base_bot_internals.run_interruptible_by(ScannedBotEvent, self._bot.go)

    def wait_for(self, condition: Callable[[], bool]) -> None:
        self._bot.go()
        while self._base_bot_internals.is_running() and self._has_turn() and not condition():
            self._bot.go()

    def _has_turn(self) -> bool:
        """Before a round's first turn, only a handler outside the queue can wait.

        That handler holds back the turn it would wait for, so it must not.
        """
        return self._base_bot_internals.current_tick_or_null is not None

    def stop(self, overwrite: bool) -> None:
        self._bot.set_stop(overwrite)
        self._bot.go()

    def resume(self) -> None:
        self._base_bot_internals.set_resume()
        self._bot.go()

    def on_stop(self) -> None:
        self._saved_orders = self._orders
        self._orders = _Orders()

    def on_resume(self) -> None:
        self._orders = self._saved_orders
        self._apply_orders()

    def on_max_speed_changed(self) -> None:
        """The speed for a move over a distance depends on the maximum speed."""
        self._apply_move(self._orders.move)

    def _count_move(self, move: _Order) -> None:
        if move.continuous_rate is not None or math.isinf(move.remaining):
            return
        distance = move.remaining
        speed = self._bot.speed

        # This is Nat Pavasant's method described here:
        # https://robowiki.net/wiki/User:Positive/Optimal_Velocity#Nat.27s_updateMovement

        # If we are over-driving our distance, and we are now at speed=0, then we stopped
        if _is_near_zero(speed) and move.is_over_driving:
            distance = 0.0
            move.is_over_driving = False

        # the overdrive flag
        if distance * speed >= 0:
            move.is_over_driving = (
                self._base_bot_internals.get_distance_traveled_until_stop(speed) > abs(distance)
            )

        move.remaining = distance - speed

    def _set_new_target_speed(self, distance: float) -> None:
        base = self._base_bot_internals
        base.target_speed = base.get_new_target_speed(self._bot.speed, distance)
