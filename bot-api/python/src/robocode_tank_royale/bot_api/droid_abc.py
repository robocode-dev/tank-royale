from abc import ABC


class DroidABC(ABC):
    """
    An abstract base class representing a specialized droid bot for team-based operations.

    A droid bot starts with 120 energy points, 20 more than a standard robot, but it lacks
    a scanner. Due to this limitation, droids rely entirely on their teammates to perform
    scanning tasks and share critical information, such as the coordinates of target enemies.

    Teams composed of droids and at least one non-droid team member gain a strategic
    advantage over similarly sized teams without droids, thanks to the increased energy pool.

    The first member of a team is the team leader, which starts with 100 additional energy points, i.e. 220 in total
    if the leader is a droid. When the leader is destroyed, each teammate still in the battle, droid or not, loses 30
    energy points. A droid with 30 energy points or less is not destroyed by this, but is left with 0 and is disabled.
    See `BaseBotABC.teammate_ids`.
    """
    pass