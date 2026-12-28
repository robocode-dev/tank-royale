from dataclasses import dataclass

@dataclass
class BotResults:
    """Represents individual bot results."""

    rank: int
    """Rank/placement of the bot, where 1 means 1st place, 4 means 4th place etc."""

    survival: float
    """Accumulated survival score. Every bot still alive scores 50 points every time a bot on another team is defeated.
    A bot without a team counts as a team of its own.
    """

    last_survivor_bonus: float
    """Last survivor score. When only one team is left, each of its bots still alive scores 10 points for every bot on
    the other teams.
    """

    bullet_damage: float
    """Bullet damage score. A bot scores 1 point for each point of damage it does to enemy bots. Hitting a teammate
    gives no points.
    """

    bullet_kill_bonus: float
    """Bullet kill-bonus. When a bot kills an enemy bot with a bullet, it scores an additional 20% of all the damage it
    and its teammates did to that bot.
    """

    ram_damage: float
    """Ram damage score. A bot scores 2 points for each point of damage it does by ramming enemy bots. Ramming is the
    act of deliberately driving into another bot. Ramming a teammate gives no points.
    """

    ram_kill_bonus: float
    """Ram kill-bonus. When a bot kills an enemy bot by ramming it, it scores an additional 30% of all the damage it and
    its teammates did to that bot.
    """

    total_score: float
    """Total score is the sum of all scores and determines the ranking."""

    first_places: int
    """Number of 1st places for the bot."""

    second_places: int
    """Number of 2nd places for the bot."""

    third_places: int
    """Number of 3rd places for the bot."""