# Scoring

## Calculation scores

In a team battle, only bots on other teams are enemies. A bot scores nothing for hitting, ramming or destroying a teammate.

### Bullet Damage

Bots score 1 point for each point of damage they do to enemies.

### Bullet Damage Bonus

When a bot kills an enemy, it scores an additional 20% of all the damage it did to that enemy. In a team battle, the damage its teammates did to that enemy in the round counts too, also from teammates that have since died. Only the bot that kills the enemy gets the bonus.

### Survival Score

Each living bot scores 50 points when a bot on another team dies. A bot does not earn survival points for a teammate's death. In team battles, each member's individual score is calculated this way, then the team result adds its members' scores together.

### Last Survivor Bonus

When only one team remains, each living member of that team scores 10 additional points for every bot on opposing teams. An unteamed bot counts as its own team, so this rule also covers solo battles.

### Ram Damage

Bots score 2 points for each point of damage they cause by ramming enemies.

### Ram Damage Bonus

When a bot kills an enemy by ramming, it scores an additional 30% of all the damage it did to that enemy. The damage of its teammates counts here too.

### Total score

The total score is everything else added up and determines each bot's rank in this battle.

### 1sts, 2nds, 3rds

These do not contribute to the scoring but are the number of rounds a bot is being placed 1st, 2nd, and 3rd.

## Score versus lone survivor

A bot will not necessarily win, just by being the last bot left on the arena as the last survivor. A bot that does not
fire much but "just" saves the energy is getting a lesser score than a bot that hits other bots with lots of bullets.
So, do not save your bullets too long as an attempt to survive. But make sure you hit with as many of your bullets as
possible. The better your bot is at hitting other bots, the better your score will become.

## Further Reading

For strategic guidance on optimizing your bot's scoring:

- **[Bullet Power Selection Strategy](https://book.robocode.dev/energy-and-scoring/bullet-power-selection-strategy)** - When to use high vs. low firepower
- **[Energy as a Resource](https://book.robocode.dev/energy-and-scoring/energy-as-a-resource)** - Strategic energy management
- **[Scoring Systems & Battle Types](https://book.robocode.dev/energy-and-scoring/scoring-systems-battle-types)** - Detailed scoring mechanics for different battle formats
- **[Competition Formats & Rankings](https://book.robocode.dev/energy-and-scoring/competition-formats-rankings)** - Tournament structures and rating systems
- **[Energy Management in 1v1 and Melee](https://book.robocode.dev/energy-and-scoring/energy-management-1v1-melee)** - Advanced energy tactics

Also see [Physics](physics) for damage calculations and [Team Strategies](team-strategies) for team scoring considerations.
