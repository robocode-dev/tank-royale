import math
import traceback
from abc import ABC, abstractmethod
from typing import Any, Optional, Sequence

from .graphics import GraphicsABC

from .events import *
from .bullet_state import BulletState
from .graphics import Color
from . import constants as _C


class BaseBotABC(ABC):
    """
    Interface containing the core API for a bot.
    """

    TEAM_MESSAGE_MAX_SIZE: int = _C.TEAM_MESSAGE_MAX_SIZE
    """Maximum UTF-8 bytes of one compact JSON-encoded team message (48 KiB)."""

    MAX_NUMBER_OF_TEAM_MESSAGES_PER_TURN: int = _C.MAX_NUMBER_OF_TEAM_MESSAGES_PER_TURN
    """Maximum number of team-message packets per turn, with each batch counting as one packet (64)."""

    MAX_LOGICAL_TEAM_MESSAGES_PER_TURN: int = _C.MAX_LOGICAL_TEAM_MESSAGES_PER_TURN
    """Maximum logical payloads per turn, counting each batch entry (128)."""

    TEAM_MESSAGES_MAX_BYTES_PER_TURN: int = _C.TEAM_MESSAGES_MAX_BYTES_PER_TURN
    """Maximum UTF-8 bytes of the compact encoded team-message array per turn (256 KiB)."""

    @abstractmethod
    def start(self) -> None:
        """
        The method used to start running the bot. You should call this method from the main function or a similar entry point.

        This method blocks until the bot disconnects from the server.

        Example::

            if __name__ == "__main__":
                # create my_bot
                ...
                my_bot.start()
        """
        pass

    @abstractmethod
    def go(self) -> None:
        """
        Commits the current commands (actions), which finalizes the current turn for the bot.

        This method must be called once per turn to send the bot actions to the server and must be
        called before the turn timeout occurs. A turn timer is started when the GameStartedEvent
        and TickEvent occurs. If the go() method is called too late, a turn timeout will
        occur and the SkippedTurnEvent will occur, which means that the bot has skipped all
        actions for the last turn. In this case, the server will continue executing the last actions
        received. This could be fatal for the bot due to loss of control over the bot. So make sure that
        go() is called before the turn ends.

        The commands executed when go() is called are set by calling the various setter
        methods prior to calling the go() method: turn_rate, gun_turn_rate,
        radar_turn_rate, target_speed, and set_fire().

        See Also:
            turn_timeout
        """
        pass

    @property
    @abstractmethod
    def my_id(self) -> int:
        """
        The bot's unique identifier.
        """
        pass

    @property
    @abstractmethod
    def variant(self) -> str:
        """
        The game variant, which is "Tank Royale".

        Returns:
            str: The game variant of Robocode.
        """
        pass

    @property
    @abstractmethod
    def version(self) -> str:
        """
        Game version, e.g. "1.0.0".

        Returns:
            str: The game version.
        """
        pass

    @property
    @abstractmethod
    def game_type(self) -> str:
        """
        Game type, e.g. "melee" or "1v1".

        First available when the game has started.

        Returns:
            str: The game type.
        """
        pass

    @property
    @abstractmethod
    def arena_width(self) -> int:
        """
        Width of the arena measured in units.

        First available when the game has started.

        Returns:
            int: The arena width measured in units
        """
        pass

    @property
    @abstractmethod
    def arena_height(self) -> int:
        """
        Height of the arena measured in units.

        First available when the game has started.

        Returns:
            int: The arena height measured in units
        """
        pass

    @property
    @abstractmethod
    def number_of_rounds(self) -> int:
        """
        The number of rounds in a battle.

        First available when the game has started.

        Returns:
            int: The number of rounds in a battle.
        """
        pass

    @property
    @abstractmethod
    def gun_cooling_rate(self) -> float:
        """
        Gun cooling rate.

        The gun needs to cool down to a gun heat of zero before the gun can fire.
        The gun cooling rate determines how fast the gun cools down. That is, the gun cooling rate is
        subtracted from the gun heat each turn until the gun heat reaches zero.

        First available when the game has started.

        Returns:
            float: The gun cooling rate.
        """
        pass

    @property
    @abstractmethod
    def max_inactivity_turns(self) -> int:
        """
        The maximum number of inactive turns allowed.

        The bot will become zapped by the game for being inactive. Inactive means
        that the bot has taken no action in several turns in a row.

        First available when the game has started.

        Returns:
            int: The maximum number of allowed inactive turns.
        """
        pass

    @property
    @abstractmethod
    def turn_timeout(self) -> int:
        """
        The turn timeout in microseconds.

        The turn timeout is important as the bot needs to take action by calling go() before
        the turn timeout occurs. As soon as the TickEvent() is triggered, i.e. when onTick() is called,
        you need to call go() to take action before the turn timeout occurs.
        Otherwise, your bot will skip a turn and receive a onSkippedTurn for each turn where
        go() is called too late.

        First available when the game has started.

        Returns:
            int: The turn timeout in microseconds.
        """
        pass

    @property
    @abstractmethod
    def time_left(self) -> int:
        """
        The number of microseconds left of this turn before the bot will skip the turn.

        Make sure to call go() before the time runs out. The first turn of each round has the longer
        first-turn timeout (GameSetup.first_turn_timeout), and the time left in that turn is counted from it.

        Returns:
            int: The amount of time left in microseconds.
        """
        pass

    @property
    @abstractmethod
    def round_number(self) -> int:
        """
        Current round number.

        Returns:
            int: The current round number.
        """
        pass

    @property
    @abstractmethod
    def turn_number(self) -> int:
        """
        Current turn number.

        Returns:
            int: The current turn number.
        """
        pass

    @property
    @abstractmethod
    def enemy_count(self) -> int:
        """
        Number of enemies left in the round.

        Returns:
            int: The number of enemies left in the round.
        """
        pass

    @property
    @abstractmethod
    def energy(self) -> float:
        """
        Current energy level.

        When the energy level is positive, the bot is alive and active. When the
        energy level is 0, the bot is still alive but disabled. If the bot becomes disabled it will not
        be able to move or take any action. If negative, the bot has been defeated.

        Returns:
            float: The current energy level.
        """
        pass

    @property
    @abstractmethod
    def disabled(self) -> bool:
        """
        Specifies if the bot is disabled, i.e., when the energy is zero.

        When the bot is disabled, it is not able to take any action like movement, turning, and firing.

        Returns:
            bool: True if the bot is disabled; False otherwise.
        """
        pass

    @property
    @abstractmethod
    def x(self) -> float:
        """
        Current X coordinate of the center of the bot.

        Returns:
            float: The current X coordinate of the bot.
        """
        pass

    @property
    @abstractmethod
    def y(self) -> float:
        """
        Current Y coordinate of the center of the bot.

        Returns:
            float: The current Y coordinate of the bot.
        """
        pass

    @property
    @abstractmethod
    def direction(self) -> float:
        """
        Current driving direction of the bot in degrees.

        Returns:
            float: The current driving direction of the bot.
        """
        pass

    @property
    @abstractmethod
    def gun_direction(self) -> float:
        """
        Current direction of the gun in degrees.

        Returns:
            float: The current gun direction of the bot.
        """
        pass

    @property
    @abstractmethod
    def radar_direction(self) -> float:
        """
        Current direction of the radar in degrees.

        Returns:
            float: The current radar direction of the bot.
        """
        pass

    @property
    @abstractmethod
    def speed(self) -> float:
        """
        The current speed measured in units per turn.

        If the speed is positive, the bot moves forward. If negative, the bot moves backward.
        Zero speed means that the bot is not moving from its current position.

        Returns:
            float: The current speed.
        """
        pass

    @property
    @abstractmethod
    def gun_heat(self) -> float:
        """
        Current gun heat.

        When the gun is fired it gets heated and will not be able to fire before it has
        been cooled down. The gun is cooled down when the gun heat is zero.
        When the gun has fired the gun heat is set to 1 + (firepower / 5) and will be cooled down by
        the gun cooling rate in every turn, also the turn it is fired in.

        Returns:
            float: The current gun heat.
        """
        pass

    @property
    @abstractmethod
    def bullet_states(self) -> Sequence[BulletState | None] | None:
        """
        Current bullet states.

        Keeps track of all the bullets fired by the bot, which are still active on the arena.

        Returns:
            list[BulletState]: The current bullet states.
        """
        pass

    @property
    @abstractmethod
    def events(self) -> Sequence[BotEvent | None] | None:
        """
        Returns an ordered list containing all events currently in the bot's event queue.

        You might, for example, call this while processing another event.

        Returns:
            list[BotEvent]: An ordered list containing all events currently in the bot's event queue.
        """
        pass

    @abstractmethod
    def clear_events(self) -> None:
        """
        Clears out any pending events in the bot's event queue immediately.
        """
        pass

    @property
    @abstractmethod
    def turn_rate(self) -> float:
        """
        Returns the turn rate of the bot in degrees per turn.

        Returns:
            float: The turn rate of the bot.
        """
        pass

    @turn_rate.setter
    @abstractmethod
    def turn_rate(self, turn_rate: float) -> None:
        """
        Sets the turn rate of the bot, which can be positive or negative. The turn rate is measured in
        degrees per turn. The turn rate is added to the current direction of the bot, as well as the
        current directions of the gun and radar. This is because the gun is mounted on the bot's body
        and turns with it, and the radar is mounted on the gun and moves with it.

        You can compensate for the bot's turn rate by subtracting the bot's turn rate from the turn
        rates of the gun and radar. However, be aware that the turn limits defined for the gun and
        radar cannot be exceeded.

        The turn rate is truncated to `MAX_TURN_RATE` if the turn rate exceeds this value.

        If this property is set multiple times, the last value set before `go()` is called will be used.

        Args:
            turn_rate (float): The new turn rate of the bot in degrees per turn.
        """
        pass

    @property
    @abstractmethod
    def max_turn_rate(self) -> float:
        """
        Returns the maximum turn rate of the bot in degrees per turn.

        Returns:
            float: The maximum turn rate of the bot.
        """
        pass

    @max_turn_rate.setter
    @abstractmethod
    def max_turn_rate(self, max_turn_rate: float) -> None:
        """
        Sets the maximum turn rate, which applies to turning the bot to the left or right.

        The maximum turn rate must be an absolute value between 0 and `Constants.MAX_TURN_RATE`, inclusive.
        If the input turn rate is negative, the maximum turn rate will be set to zero. If the input turn
        rate exceeds `Constants.MAX_TURN_RATE`, the maximum turn rate will be set to `Constants.MAX_TURN_RATE`.

        For example, if the maximum turn rate is set to 5, the bot will be able to:
        - Turn right with a rate down to -5 degrees per turn.
        - Turn left with a rate up to 5 degrees per turn.

        This method will take effect only when the `go()` method is called, allowing other setter methods
        to be invoked beforehand. This makes it possible to set multiple actions (e.g., move, turn the body,
        radar, gun, and fire) in parallel within a single turn when calling `go()`.

        Note that calling this method multiple times will result in the last call before `go()` taking precedence.

        Args:
            max_turn_rate (float): The new maximum turn rate.

        See Also:
            set_turn_rate: For setting the turn rate directly.
        """
        pass

    @property
    @abstractmethod
    def gun_turn_rate(self) -> float:
        """
        Returns the gun turn rate in degrees per turn.

        Returns:
            float: The turn rate of the gun.
        """
        pass

    @gun_turn_rate.setter
    @abstractmethod
    def gun_turn_rate(self, gun_turn_rate: float) -> None:
        """
        Sets the turn rate of the gun, which can be positive or negative. The gun turn rate is
        measured in degrees per turn. The turn rate is added to the current turn direction of the gun.
        However, the turn rate also influences the radar direction, as the radar is mounted on the gun
        and moves with it.

        To compensate for the gun's turn rate, you can subtract the gun turn rate from the radar turn
        rate, but note that the radar turn limits cannot be exceeded.

        The motor of the gun turns at most `Constants.MAX_GUN_TURN_RATE` per turn, including what it turns to
        compensate for the body, see `adjust_gun_for_body_turn`.

        If this property is set multiple times, only the last value set prior to calling `go()` is used.

        Args:
            gun_turn_rate (float): The new turn rate of the gun, in degrees per turn.
        """
        pass

    @property
    @abstractmethod
    def max_gun_turn_rate(self) -> float:
        """
        Returns the maximum gun turn rate in degrees per turn.

        Returns:
            float: The maximum turn rate of the gun.
        """
        pass

    @max_gun_turn_rate.setter
    @abstractmethod
    def max_gun_turn_rate(self, max_gun_turn_rate: float) -> None:
        """
        Sets the maximum turn rate for rotating the gun to the left or right. The maximum turn rate
        must be an absolute value between 0 and `Constants.MAX_GUN_TURN_RATE`, inclusive. If the input
        turn rate is negative, it will be set to 0. If the input turn rate exceeds
        `Constants.MAX_GUN_TURN_RATE`, it will be set to `Constants.MAX_GUN_TURN_RATE`.

        For example, if the maximum gun turn rate is set to 5, the gun will be able to turn left
        or right with a turn rate ranging from -5 degrees per turn (when turning right) to
        5 degrees per turn (when turning left).

        This method will take effect when the `go()` method is called, making it possible to set
        multiple attributes such as movement, body rotation, radar rotation, gun rotation, and firing
        actions in parallel within a single turn. Note that this is only achievable by calling
        setter methods before invoking `go()`.

        If this method is called multiple times before `go()` is executed, only the last call will
        take effect.

        Args:
            max_gun_turn_rate (float): The new maximum gun turn rate.

        See Also:
            set_gun_turn_rate: To adjust the current gun turn rate.
        """
        pass

    @property
    @abstractmethod
    def radar_turn_rate(self) -> float:
        """
        Returns the radar turn rate in degrees per turn.

        Returns:
            float: The turn rate of the radar.
        """
        pass

    @radar_turn_rate.setter
    @abstractmethod
    def radar_turn_rate(self, radar_turn_rate: float) -> None:
        """
        Sets the turn rate of the radar, which can be positive or negative. The radar turn rate is
        measured in degrees per turn. The turn rate is added to the current direction of the radar.

        Note:
            - Besides the turn rate of the radar, the turn rates of the bot and gun are also added
              to the radar direction because the radar moves with the gun, which is mounted on the gun
              that moves with the body.
            - You can compensate for the turn rate of the gun by subtracting the turn rates of the bot
              and gun from the radar turn rate. However, be aware that the turn limits defined for the
              radar cannot be exceeded.
            - The motor of the radar turns at most `Constants.MAX_RADAR_TURN_RATE` per turn, including what it turns
              to compensate for the body and gun, see `adjust_radar_for_body_turn` and `adjust_radar_for_gun_turn`.
            - If this method is called multiple times, the last value set before the `go()` method is called
              will take effect.

        Args:
            radar_turn_rate (float): The new turn rate of the radar in degrees per turn.
        """
        pass

    @property
    @abstractmethod
    def max_radar_turn_rate(self) -> float:
        """
        Returns the maximum radar turn rate in degrees per turn.

        Returns:
            float: The maximum turn rate of the radar.
        """
        pass

    @max_radar_turn_rate.setter
    @abstractmethod
    def max_radar_turn_rate(self, max_radar_turn_rate: float) -> None:
        """
        Sets the maximum turn rate for turning the radar to the left or right. The maximum turn rate must
        be an absolute value between 0 and `Constants.MAX_RADAR_TURN_RATE`, inclusive. If the input turn
        rate is negative, the maximum turn rate will be set to zero. If the input turn rate exceeds
        `Constants.MAX_RADAR_TURN_RATE`, it will be capped at `Constants.MAX_RADAR_TURN_RATE`.

        For example, if the maximum radar turn rate is set to 5, the radar can turn up to 5 degrees to
        the left or down to -5 degrees to the right per turn.

        This method will only take effect when the `go()` method is called. This allows the bot to
        configure multiple settings for movement, body turns, radar turns, gun turns, and firing actions
        in a single turn before executing them with `go()`. Note that executing multiple methods in
        parallel is only achievable by calling setter methods prior to invoking `go()`.

        If this method is called multiple times, the last invocation before `go()` will determine the
        effective radar turn rate.

        Args:
            max_radar_turn_rate (float): The new maximum radar turn rate.

        See Also:
            set_radar_turn_rate()
        """
        pass

    @property
    @abstractmethod
    def target_speed(self) -> float:
        """
        Returns the target speed in units per turn.

        Returns:
            float: The target speed.
        """
        pass

    @target_speed.setter
    @abstractmethod
    def target_speed(self, target_speed: float) -> None:
        """
        Sets the new target speed for the bot in units per turn. The target speed is the speed you want
        to achieve eventually, which could take one to several turns depending on the current speed.
        For example, if the bot is moving forward with max speed, and then must change to move backward
        at full speed, the bot will have to first decelerate/brake its positive speed (moving forward).
        After passing a speed of zero, it will then need to accelerate to achieve max negative speed.

        Note:
            - Acceleration is 1 unit per turn.
            - Deceleration/braking is faster than acceleration, as it is -2 units per turn.
            - Deceleration is applied as a negative value since it is added to the speed, reducing it
              when slowing down.

        The target speed is truncated to the maximum allowable speed if it exceeds the defined limit.

        If this property is set multiple times before execution (e.g., in a single turn), only the
        last set value will be applied once the method `go()` is invoked.

        Args:
            target_speed (float): The new target speed in units per turn.
        """
        pass

    @property
    @abstractmethod
    def max_speed(self) -> float:
        """
        Returns the maximum speed in units per turn.

        Returns:
            float: The maximum speed.
        """
        pass

    @max_speed.setter
    @abstractmethod
    def max_speed(self, max_speed: float) -> None:
        """
        Sets the maximum speed for the bot.

        The value must be between 0 and Constants.MAX_SPEED. Negative values
        default to 0, and values above Constants.MAX_SPEED are truncated.

        Example:
            set_max_speed(5)  # Sets max speed to 5 units per turn.

        Args:
            max_speed (float): The desired maximum speed.
        """
        pass

    @abstractmethod
    def set_fire(self, firepower: float) -> bool:
        """
        Sets the gun to fire in the direction that the gun is pointing with the specified firepower.

        Firepower is the amount of energy your bot will spend on firing the gun. This means that the
        bot will lose power on firing the gun, where the energy loss is equal to the firepower. You
        cannot spend more energy than is available from your bot. A bot that spends all its energy is
        disabled until a bullet hit gives it energy again.

        The gun heat must be zero before the gun can fire.

        If the bullet hits an opponent bot, you will gain energy from the bullet hit.
        When hitting another bot, your bot will be rewarded and retrieve an energy boost of 3x
        the firepower.

        A firepower above MAX_FIREPOWER counts as MAX_FIREPOWER, and one between 0 and MIN_FIREPOWER
        counts as MIN_FIREPOWER. This holds for the bullet, the energy it costs and the gun heat. The
        gun does not fire with a firepower of 0 or less.

        Whenever the gun is fired, the gun becomes heated and needs to cool down before it can fire
        again. The gun heat must be zero before the gun can fire again. The gun heat generated by firing
        the gun is calculated as 1 + (firepower / 5). Hence, the more firepower used, the longer it
        takes to cool down the gun. The gun cooling rate can be retrieved using the `get_gun_cooling_rate()` function.

        The amount of energy used for firing the gun is subtracted from the bot's total energy. The
        amount of damage dealt by a bullet hitting another bot is 4x firepower. If the firepower is
        greater than 1, it will deal an additional 2 x (firepower - 1) damage.

        Note that the gun will automatically keep firing each turn as soon as the gun heat reaches
        zero. It is possible to disable the gun firing by setting the firepower to zero.

        If this property is set multiple times, the last value set before calling `go()` is used. A
        firepower that is refused because the bot lacks the energy leaves an earlier one unchanged.

        Args:
            firepower (float): The new firepower.

        Returns:
            bool: True only if the bot can spend energy on the shot (i.e., if the firepower is above 0, there
                is no gun heat, and the bot has the energy for the firepower), False otherwise.

        See Also:
            - `on_bullet_fired()`
            - `get_firepower()`
            - `get_gun_heat()`
            - `get_gun_cooling_rate()`
        """
        pass

    @property
    @abstractmethod
    def firepower(self) -> float:
        """
        Returns the firepower, limited as described for `set_fire()`.

        Returns:
            float: The firepower.
        """
        pass

    @abstractmethod
    def set_rescan(self) -> None:
        """
        Sets the bot to rescan with the radar.

        This method is useful if the radar has not turned, and hence will not automatically scan bots.
        The last radar direction and sweep angle will be used for scanning for bots.
        """
        pass

    @abstractmethod
    def set_fire_assist(self, enable: bool) -> None:
        """
        Enables or disables fire assistance explicitly. Fire assistance is useful for bots with
        limited aiming capabilities as it helps the bot by firing directly at a scanned bot
        when the gun is fired, which is a very simple aiming strategy.

        When fire assistance is enabled, the gun will fire towards the center of the scanned bot
        when all these conditions are met:

        1. The gun is fired (via `set_fire` or `fire()`).
        2. The radar is scanning a bot *when* firing the gun (e.g., in the `on_scanned_bot()` event,
           after calling `set_rescan()` or `rescan()`).
        3. The gun and radar are pointing in the exact same direction. You can disable radar
           and gun movement alignment using `set_adjust_radar_for_gun_turn(False)` to ensure
           the gun and radar stay aligned while avoiding radar turning independently of the gun.

        The fire assistance feature is provided for backwards compatibility with the original Robocode,
        where bots that were not considered `AdvancedRobot` had fire assistance enabled by default,
        as their gun and radar could not move independently of each other. In contrast, `AdvancedRobot`
        allows the body, gun, and radar to move independently.

        Args:
            enable (bool): Enables fire assistance when set to True, and disables it otherwise.
        """
        pass

    @abstractmethod
    def set_interruptible(self, interruptible: bool) -> None:
        """
        Sets whether the current event handler is interruptible.

        Call this method during an event handler to control continuing or restarting the event handler,
        when a new event occurs again for the same event handler while processing an earlier event.
        An event of another type with the same priority also interrupts the handler, but does not restart it.
        The setting ends with the event handler that made it.

        Args:
            interruptible (bool): True if the event handler should be interrupted and hence restart when a new
                event of the same event type occurs again; False if it should continue processing.
        """
        pass

    @property
    @abstractmethod
    def adjust_gun_for_body_turn(self) -> bool:
        """
        Returns whether the gun adjusts for the bot's body turn.

        Returns:
            bool: True if the gun adjusts for body turn; False otherwise.
        """
        pass

    @adjust_gun_for_body_turn.setter
    @abstractmethod
    def adjust_gun_for_body_turn(self, adjust: bool) -> None:
        """
        Sets whether the gun's direction should adjust for the bot's body turn.

        When set to True, the gun turns independently of the body. The body still carries the gun, so the motor of the
        gun turns the opposite way to compensate for it. This is a part of the `Constants.MAX_GUN_TURN_RATE` it can
        turn. If the body turns 10 degrees, the gun can turn up to 30 degrees the same way, but only 10 degrees the
        other way.
        When set to False, the gun turns with the body.

        Args:
            adjust (bool): If True, gun direction is adjusted for body turn.
        """
        pass

    @property
    @abstractmethod
    def adjust_radar_for_body_turn(self) -> bool:
        """
        Returns whether the radar adjusts for the bot's body turn.

        Returns:
            bool: True if the radar adjusts for body turn; False otherwise.
        """
        pass

    @adjust_radar_for_body_turn.setter
    @abstractmethod
    def adjust_radar_for_body_turn(self, adjust: bool) -> None:
        """
        Sets whether the radar's direction should adjust for the bot's body turn.

        When set to True, the radar turns independently of the body. The motor of the radar turns the opposite way of
        the body to compensate for it, and this is a part of the `Constants.MAX_RADAR_TURN_RATE` it can turn. If the
        radar follows the gun, and the gun already compensates for the body, then the body does not turn the radar, and
        this setting has no effect.
        When set to False, the radar turns with the body.

        Args:
            adjust (bool): If True, radar direction is adjusted for body turn.
        """
        pass

    @property
    @abstractmethod
    def adjust_radar_for_gun_turn(self) -> bool:
        """
        Returns whether the radar adjusts for the gun's turn.

        Returns:
            bool: True if the radar adjusts for gun turn; False otherwise.
        """
        pass

    @adjust_radar_for_gun_turn.setter
    @abstractmethod
    def adjust_radar_for_gun_turn(self, adjust: bool) -> None:
        """
        Sets whether the radar's direction should adjust for the gun's turn.

        When set to True, the radar turns independently of the gun. The motor of the radar turns the opposite way of the
        motor of the gun to compensate for it, and this is a part of the `Constants.MAX_RADAR_TURN_RATE` it can turn.
        The body still turns the radar, unless `adjust_radar_for_body_turn` is set as well.
        When set to False, the radar turns with the gun.

        Args:
            adjust (bool): If True, radar direction is adjusted for gun turn.
        """
        pass

    @abstractmethod
    def is_teammate(self, bot_id: int) -> bool:
        """
        Checks if the specified bot ID is a teammate.

        Args:
            bot_id (int): The bot ID to check.

        Returns:
            bool: True if the bot is a teammate; False otherwise.
        """
        pass

    @abstractmethod
    def get_bot_name(self, bot_id: int) -> Optional[str]:
        """Returns the server-provided name for this bot or a teammate.

        The name includes the advertised version and any battle-wide duplicate suffix.
        Opponent and unknown IDs return None. The lookup is available after the game starts.

        Args:
            bot_id: The ID of the bot whose name is requested.

        Returns:
            The battle name, or None when the ID is not this bot or a teammate.

        Raises:
            BotException: If the game has not started.
        """
        pass

    @property
    @abstractmethod
    def teammate_ids(self) -> set[int]:
        """
        The IDs of all teammates.

        The first bot in the list of team members is the team leader. It starts each round with 100 additional energy
        points (200 in total, or 220 if it is a droid). When the leader is destroyed, each teammate still in the battle
        loses 30 energy points. A teammate with 30 energy points or less, droid or not, is not destroyed by this. It is
        left with 0 and is disabled, and the next bullet that hits it destroys it. A team with only one bot in the
        battle has no leader.

        Returns:
            Set[int]: A set of IDs of all teammates if the bot is participating in a team,
            or an empty set if the bot is not in a team.

        See Also:
            is_teammate: Checks if a bot is a teammate.
            send_team_message: Sends a message to the team.
        """
        pass

    @abstractmethod
    def broadcast_team_message(self, message: Any) -> None:
        """
        Broadcasts a message to all teammates.

        When the message is sent, it is serialized into a JSON representation. This means that all public
        fields, and only public fields, are serialized into a JSON representation as a data transfer object (DTO).

        A turn accepts at most `MAX_NUMBER_OF_TEAM_MESSAGES_PER_TURN` packets and
        `MAX_LOGICAL_TEAM_MESSAGES_PER_TURN` logical payloads, counting entries in batches. Each compact JSON packet
        uses at most `TEAM_MESSAGE_MAX_SIZE` UTF-8 bytes, and the compact message array uses at most
        `TEAM_MESSAGES_MAX_BYTES_PER_TURN` UTF-8 bytes. Accepted messages arrive on the next turn. A failed call does
        not enqueue its packet.

        Args:
            message: The message to broadcast.

        Raises:
            BotException: If the per-turn message count has been reached.
            ValueError: If the message or complete batch exceeds its UTF-8 byte limit.

        See Also:
            send_team_message: Method to send a message to teammates.
            get_teammate_ids: Method to retrieve IDs of all teammates.
        """
        pass

    @abstractmethod
    def send_team_message(self, teammate_id: int, message: Any) -> None:
        """
        Sends a message to a specific teammate.

        When the message is sent, it is serialized into a JSON representation,
        meaning that all public fields, and only public fields, are being
        serialized into a JSON representation as a DTO (data transfer object).

        A turn accepts at most `MAX_NUMBER_OF_TEAM_MESSAGES_PER_TURN` packets and
        `MAX_LOGICAL_TEAM_MESSAGES_PER_TURN` logical payloads, counting entries in batches. Each compact JSON packet
        uses at most `TEAM_MESSAGE_MAX_SIZE` UTF-8 bytes, and the compact message array uses at most
        `TEAM_MESSAGES_MAX_BYTES_PER_TURN` UTF-8 bytes. Accepted messages arrive on the next turn. A failed call does
        not enqueue its packet.

        Args:
            teammate_id: The id of the teammate to send the message to.
            message: The message to send.

        Raises:
            BotException: If the per-turn message count has been reached.
            ValueError: If the recipient is invalid or the message or complete batch exceeds its UTF-8 byte limit.
        """
        pass

    @abstractmethod
    def broadcast_team_message_batch(self, messages: Any) -> None:
        """Broadcasts ordered entries in one packet and one next-turn event.

        Every recipient must support batch version 1. Empty or null-containing batches and packets or intents over
        the documented limits are rejected before enqueue.
        """
        pass

    @abstractmethod
    def send_team_message_batch(self, teammate_id: int, messages: Any) -> None:
        """Sends ordered entries to one teammate in one packet and one next-turn event.

        The recipient must support batch version 1. Empty or null-containing batches and packets or intents over
        the documented limits are rejected before enqueue.
        """
        pass

    @property
    @abstractmethod
    def stopped(self) -> bool:
        """
        Checks if the movement has been stopped.

        Returns:
            bool: True if the movement has been stopped by `set_stop()`, False otherwise.

        See Also:
            set_resume: Resumes the movement.
            set_stop(): Stops the movement.
            set_stop(flag: bool): Stops the movement, with a flag to specify additional behavior.
        """
        pass

    @property
    @abstractmethod
    def body_color(self) -> Color | None:
        """
        Returns the color of the body.

        Returns:
            Color: The color of the body, or `None` if no color has been set yet.
                   In that case, the default color will be used.
        """
        pass

    @body_color.setter
    @abstractmethod
    def body_color(self, color: Color | None) -> None:
        """
        Sets the color of the body. Colors can (only) be changed each turn.

        Example:
            set_body_color(Color.RED)         # the red color
            set_body_color(Color(255, 0, 0))  # also the red color

        Args:
            color: The color of the body or `None` if the bot must use the default color instead.
        """
        pass

    @property
    @abstractmethod
    def turret_color(self) -> Color|None:
        """
        Returns the color of the gun turret.

        Returns:
            The color of the turret or `None` if no color has been set yet,
            meaning that the default color will be used.
        """
        pass

    @turret_color.setter
    @abstractmethod
    def turret_color(self, color: Color|None) -> None:
        """
        Sets the color of the gun turret.

        Colors can (only) be changed each turn.

        Example:
            set_turret_color(Color.RED)         # the red color
            set_turret_color(Color(255, 0, 0))  # also the red color

        Args:
            color: The color of the gun turret or `None` if the bot must use the
                default color instead.
        """
        pass

    @property
    @abstractmethod
    def radar_color(self) -> Color|None:
        """
        Returns the color of the radar.

        Returns:
            Color: The color of the radar. If no color has been set yet, returns `None`,
            which indicates that the default radar color will be used.
        """
        pass

    @radar_color.setter
    @abstractmethod
    def radar_color(self, color: Color|None) -> None:
        """
        Sets the color of the radar.

        Colors can (only) be changed each turn.

        Example:
            set_radar_color(Color.RED)         # the red color
            set_radar_color(Color(255, 0, 0))  # also the red color

        Args:
            color: The color of the radar or `None` if the bot must use the default color instead.
        """
        pass

    @property
    @abstractmethod
    def bullet_color(self) -> Color|None:
        """
        Returns the color of the fired bullets.

        Returns:
            Color: The color of the bullets, or `None` if no color has been set yet,
            meaning that the default color will be used.
        """
        pass

    @bullet_color.setter
    @abstractmethod
    def bullet_color(self, color: Color|None) -> None:
        """
        Sets the color of the fired bullets. Colors can only be changed each turn.

        Note:
            A fired bullet will not change its color once it has been fired. However, new bullets fired
            after setting the bullet color will use the new color.

        Example:
            set_bullet_color(Color.RED)         # The red color
            set_bullet_color(Color(255, 0, 0))  # Also the red color

        Args:
            color (Color or None):
                The color of the fired bullets. Pass `None` to use the default color instead.
        """
        pass

    @property
    @abstractmethod
    def scan_color(self) -> Color|None:
        """
        Returns the color of the scan arc.

        Returns:
            Color: The color of the scan arc, or `None` if no color has been set, meaning the default color will be used.
        """
        pass

    @scan_color.setter
    @abstractmethod
    def scan_color(self, color: Color|None) -> None:
        """
        Sets the color of the scan arc. Colors can (only) be changed each turn.

        Example:
            set_scan_color(Color.RED)         # the red color
            set_scan_color(Color(255, 0, 0))  # also the red color

        Args:
            color: The color of the scan arc. Pass `None` if the bot should use the default color instead.
        """
        pass

    @property
    @abstractmethod
    def tracks_color(self) -> Color|None:
        """
        Returns the color of the tank tracks.

        Returns:
            Color: The color of the tank tracks, or `None` if no color has been set yet,
            meaning that the default color will be used.
        """
        pass

    @tracks_color.setter
    @abstractmethod
    def tracks_color(self, color: Color|None) -> None:
        """
        Sets the color of the tracks. Colors can only be changed once per turn.

        Example:
            set_tracks_color(Color.RED)         # The red color
            set_tracks_color(Color(255, 0, 0))  # Also the red color

        Args:
            color (Color or None): The color of the tracks. Use `None` to reset to the default color.
        """
        pass

    @property
    @abstractmethod
    def gun_color(self) -> Color|None:
        """
        Returns the color of the gun.

        Returns:
            Color: The color of the gun, or `None` if no color has been set yet. If `None`, the default color
            will be used.
        """
        pass

    @gun_color.setter
    @abstractmethod
    def gun_color(self, color: Color|None) -> None:
        """
        Sets the color of the gun.

        Colors can (only) be changed each turn.

        Example:
            set_gun_color(Color.RED)         # the red color
            set_gun_color(Color(255, 0, 0))  # also the red color

        Args:
            color: The color of the gun or `None` if the bot must use the
                default color instead.
        """
        pass

    @property
    @abstractmethod
    def debugging_enabled(self) -> bool:
        """
        Indicates whether graphical debugging is enabled. If enabled, the `graphics`
        property can be used for debug painting.

        Returns:
            bool: True if graphical debugging is enabled, False otherwise.
        """
        pass

    @property
    @abstractmethod
    def graphics(self) -> GraphicsABC:
        """
        Gets a graphics object for debug painting.

        Example:
            g = self.graphics
            g.set_fill_color(Color.from_rgb(0, 0, 255))
            g.fill_rectangle(50, 50, 100, 100)  # A blue filled rect

        Returns:
            A graphics canvas to use for painting graphical objects, making debugging easier.
        """
        pass

    @staticmethod
    def on_connected(connected_event: ConnectedEvent) -> None:
        """
        The event handler triggered when connected to the server.

        Args:
            connected_event: The event details from the game.
        """
        print(f"Connected to: {connected_event.server_uri}")  # Use f-string

    @staticmethod
    def on_disconnected(disconnected_event: DisconnectedEvent) -> None:
        """
        The event handler triggered when disconnected from the server.

        Args:
            disconnected_event: The event details from the game.
        """
        msg = f"Disconnected from: {disconnected_event.server_uri}"  # Use f-string
        if disconnected_event.status_code is not None:
            msg += f", status code: {disconnected_event.status_code}"
        if disconnected_event.reason is not None:
            msg += f", reason: {disconnected_event.reason}"

        print(msg)

    @staticmethod
    def on_connection_error(connection_error_event: ConnectionErrorEvent) -> None:
        """
        The event handler triggered when a connection error occurs.

        Args:
            connection_error_event: The event details from the game.
        """
        print(f"Connection error with {connection_error_event.server_uri}")

        if connection_error_event.error is not None:
            traceback.print_exception(
                connection_error_event.error
            )  # Print the exception

    def on_game_started(self, game_started_event: GameStartedEvent) -> None:
        """
        The event handler triggered when a game has started.

        Args:
            game_started_event: The event details from the game.
        """
        pass

    def on_game_ended(self, game_ended_event: GameEndedEvent) -> None:
        """
        The event handler triggered when a game has ended.

        Args:
            game_ended_event: The event details from the game.
        """
        pass

    def on_round_started(self, round_started_event: RoundStartedEvent) -> None:
        """
        The event handler triggered when a new round has started.

        Args:
            round_started_event: The event details from the game.
        """
        pass

    def on_round_ended(self, round_ended_event: RoundEndedEvent) -> None:
        """
        The event handler triggered when a round has ended.

        Args:
            round_ended_event: The event details from the game.
        """
        pass

    def on_tick(self, tick_event: TickEvent) -> None:
        """
        The event handler triggered when a game tick event occurs, i.e., when a new turn in a round has started.

        Args:
            tick_event: The event details from the game.
        """
        pass

    def on_bot_death(self, bot_death_event: BotDeathEvent) -> None:
        """
        The event handler triggered when another bot has died.

        Args:
            bot_death_event: The event details from the game.
        """
        pass

    def on_death(self, death_event: DeathEvent) -> None:
        """
        The event handler triggered when this bot has died.

        Args:
            death_event: The event details from the game.
        """
        pass

    def on_hit_bot(self, bot_hit_bot_event: HitBotEvent) -> None:
        """
        The event handler triggered when the bot has collided with another bot.

        Args:
            bot_hit_bot_event: The event details from the game.
        """
        pass

    def on_hit_wall(self, bot_hit_wall_event: HitWallEvent) -> None:
        """
        The event handler triggered when the bot has hit a wall.

        Args:
            bot_hit_wall_event: The event details from the game.
        """
        pass

    def on_bullet_fired(self, bullet_fired_event: BulletFiredEvent) -> None:
        """
        The event handler triggered when the bot has fired a bullet.

        Args:
            bullet_fired_event: The event details from the game.
        """
        pass

    def on_hit_by_bullet(self, hit_by_bullet_event: HitByBulletEvent) -> None:
        """
        The event handler triggered when the bot has been hit by a bullet.

        Args:
            hit_by_bullet_event: The event details from the game.
        """
        pass

    def on_bullet_hit(self, bullet_hit_bot_event: BulletHitBotEvent) -> None:
        """
        The event handler triggered when the bot has hit another bot with a bullet.

        Args:
            bullet_hit_bot_event: The event details from the game.
        """
        pass

    def on_bullet_hit_bullet(
        self, bullet_hit_bullet_event: BulletHitBulletEvent
    ) -> None:
        """
        The event handler triggered when a bullet fired from the bot has collided with another bullet.

        Args:
            bullet_hit_bullet_event: The event details from the game.
        """
        pass

    def on_bullet_hit_wall(self, bullet_hit_wall_event: BulletHitWallEvent) -> None:
        """
        The event handler triggered when a bullet has hit a wall.

        Args:
            bullet_hit_wall_event: The event details from the game.
        """
        pass

    def on_scanned_bot(self, scanned_bot_event: ScannedBotEvent) -> None:
        """
        The event handler triggered when the bot has skipped a turn. This event occurs if the bot did
        not take any action in a specific turn. That is, `go()` was not called before the turn
        timeout occurred for the turn. If the bot does not take action for multiple turns in a row, it
        will receive a SkippedTurnEvent for each turn where it did not take action. When the
        bot is skipping a turn, the server did not receive the message from the bot, and the server
        will use the newest received instructions for target speed, turn rates, firing, etc.

        Args:
            scanned_bot_event: The event details from the game.
        """
        pass

    def on_skipped_turn(self, skipped_turn_event: SkippedTurnEvent) -> None:
        """
        Handles the event triggered when the bot skips a turn.

        A turn is skipped if the bot does not send any instructions to the server (via the `go()` method)
        before the turn timeout occurs. When this happens, the server continues using the last received
        set of actions, such as movement, turning rates, or firing commands.

        Reasons for skipped turns may include:
            - Excessive processing or delays in the bot's logic, leading to a timeout.
            - Failure to invoke the `go()` method in the current turn.
            - Misaligned or unintended logic in the bot's turn-handling code.

        This method can be overridden to define custom behavior for handling skipped turns, such as
        logging the event, debugging performance issues, or modifying the bot's logic to avoid future skips.

        Args:
            skipped_turn_event: An event containing details about the skipped turn.
        """
        pass

    def on_won_round(self, won_round_event: WonRoundEvent) -> None:
        """
        The event handler triggered when the bot has won a round.

        Args:
            won_round_event: The event details from the game.
        """
        pass

    def on_custom_event(self, custom_event: CustomEvent) -> None:
        """
        The event handler triggered when some condition has been met. Use the `name` of the condition
        when you need to differentiate between different types of conditions received with this event
        handler.

        Args:
            custom_event: The event details from the game.
        """
        pass

    def on_team_message(self, team_message_event: TeamMessageEvent) -> None:
        """
        The event handler triggered when the bot has received a message from a teammate.

        Args:
            team_message_event: The event details from the game.
        """
        pass

    @abstractmethod
    def calc_max_turn_rate(self, speed: float) -> float:
        """
        Calculates the maximum turn rate for a specific speed.

        Args:
            speed (float): The speed.

        Returns:
            float: The maximum turn rate determined by the given speed.
        """
        pass

    @abstractmethod
    def calc_bullet_speed(self, firepower: float) -> float:
        """
        Calculates the bullet speed given a firepower.

        Args:
            firepower (float): The firepower.

        Returns:
            float: The bullet speed determined by the given firepower.
        """
        pass

    @abstractmethod
    def calc_gun_heat(self, firepower: float) -> float:
        """
        Calculates the gun heat produced by firing the gun, before the gun cools in the same turn.

        Args:
            firepower (float): The firepower used when firing the gun.

        Returns:
            float: The gun heat produced when firing the gun with the given firepower.
        """
        pass

    @abstractmethod
    def get_event_priority(self, event_class: type) -> int:
        """
        Returns the event priority for a specific event class.

        Example:
            scanned_bot_event_priority = get_priority(ScannedBotEvent)

        Args:
            event_class: The event class to get the event priority for.

        Returns:
            int: The event priority for a specific event class.

        See Also:
            DefaultEventPriority
            set_event_priority
        """
        pass

    @abstractmethod
    def set_event_priority(self, event_class: type, priority: int) -> None:
        """
        Changes the event priority for an event class. The event priority determines
        which event types (classes) must be fired and handled before others. Events
        with higher priorities will be handled before events with lower priorities.

        Note:
            You should normally not need to change the event priority.

        Args:
            event_class (Type[BotEvent]): The event class to change the priority for.
            priority (int): The new priority, typically a positive number from 1 to 150.
                The higher the value, the higher the priority.

        See Also:
            DefaultEventPriority, get_event_priority.
        """
        pass

    def calc_bearing(self, direction: float) -> float:
        """
        Calculates the bearing (delta angle) between the input direction and the bot's direction.

        Example:
            bearing = calc_bearing(direction) = normalize_relative_degrees(direction - self.direction)

        Args:
            direction (float): The input direction to calculate the bearing from.

        Returns:
            float: A normalized bearing (delta angle) in the range [-180, 180).

        See Also:
            direction, normalize_relative_angle.
        """
        return self.normalize_relative_angle(direction - self.direction)

    def calc_gun_bearing(self, direction: float) -> float:
        """
        Calculates the bearing (delta angle) between the input direction and the gun's direction.

        Example:
            bearing = calc_gun_bearing(direction) =
                      normalize_relative_degrees(direction - self.gun_direction)

        Args:
            direction (float): The input direction to calculate the bearing from.

        Returns:
            float: A normalized bearing (delta angle) in the range [-180, 180).

        See Also:
            gun_direction, normalize_relative_angle.
        """
        return self.normalize_relative_angle(direction - self.gun_direction)

    def calc_radar_bearing(self, direction: float) -> float:
        """
        Calculates the bearing (delta angle) between the input direction and the radar's direction.

        Example:
            bearing = calc_radar_bearing(direction) =
                      normalize_relative_degrees(direction - self.radar_direction)

        Args:
            direction (float): The input direction to calculate the bearing from.

        Returns:
            float: A normalized bearing (delta angle) in the range [-180, 180).

        See Also:
            radar_direction, normalize_relative_angle.
        """
        return self.normalize_relative_angle(direction - self.radar_direction)

    def direction_to(self, x: float, y: float) -> float:
        """
        Calculates the direction (angle) from the bot's coordinates to a point (x, y).

        Args:
            x (float): The x-coordinate of the point.
            y (float): The y-coordinate of the point.

        Returns:
            float: The direction to the point (x, y) in the range [0, 360).
        """
        return self.normalize_absolute_angle(
            math.degrees(math.atan2(y - self.y, x - self.x))
        )

    def bearing_to(self, x: float, y: float) -> float:
        """
        Calculates the bearing (delta angle) between the bot's current direction and
        the direction to a point (x, y).

        Args:
            x (float): The x-coordinate of the point.
            y (float): The y-coordinate of the point.

        Returns:
            float: A bearing to the point (x, y) in the range [-180, 180).
        """
        return self.normalize_relative_angle(
            self.direction_to(x, y) - self.direction
        )

    def gun_bearing_to(self, x: float, y: float) -> float:
        """
        Calculates the bearing (delta angle) between the gun's current direction and
        the direction to a point (x, y).

        Args:
            x (float): The x-coordinate of the point.
            y (float): The y-coordinate of the point.

        Returns:
            float: A bearing to the point (x, y) in the range [-180, 180).
        """
        return self.normalize_relative_angle(
            self.direction_to(x, y) - self.gun_direction
        )

    def radar_bearing_to(self, x: float, y: float) -> float:
        """
        Calculates the bearing (delta angle) between the radar's current direction and
        the direction to a point (x, y).

        Args:
            x (float): The x-coordinate of the point.
            y (float): The y-coordinate of the point.

        Returns:
            float: A bearing to the point (x, y) in the range [-180, 180).
        """
        return self.normalize_relative_angle(
            self.direction_to(x, y) - self.radar_direction
        )

    def distance_to(self, x: float, y: float) -> float:
        """
        Calculates the distance from the bot's coordinates to a point (x, y).

        Args:
            x (float): The x-coordinate of the point.
            y (float): The y-coordinate of the point.

        Returns:
            float: The distance to the point (x, y).
        """
        return math.hypot(x - self.x, y - self.y)

    def normalize_absolute_angle(self, angle: float) -> float:
        """
        Normalizes an angle to an absolute angle in the range [0, 360).

        Args:
            angle (float): The angle to normalize.

        Returns:
            float: The normalized absolute angle.
        """
        angle %= 360
        return angle if angle >= 0 else angle + 360

    def normalize_relative_angle(self, angle: float) -> float:
        """
        Normalizes the given angle to the range [-180, 180] degrees.

        Args:
            angle (float): The angle to normalize.

        Returns:
            float: The normalized angle in degrees.
        """

        angle %= 360
        if angle >= 0:
            return angle if angle < 180 else angle - 360
        else:
            return angle if angle >= -180 else angle + 360

    def calc_delta_angle(self, target_angle: float, source_angle: float) -> float:
        """
        Calculates the difference between two angles, i.e., the number of degrees
        from a source angle to a target angle.

        Args:
            target_angle (float): The target angle.
            source_angle (float): The source angle.

        Returns:
            float: The delta angle in the range [-180, 180].
        """
        angle = target_angle - source_angle
        if angle > 180:
            angle -= 360
        elif angle < -180:
            angle += 360
        return angle
