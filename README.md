# Luck vs Skill

An accurate DPS box and party DPS meter for bossing, with the luck of every kill. It works out what each attack should do from your gear, levels, boosts and prayers against the monster's defence, as the [OSRS Wiki's DPS calculator](https://tools.runescape.wiki/osrs-dps/) does, and keeps up with the fight.

<p><img src="docs/images/overlay-loadout.png" alt="The DPS overlay for a Dragon warhammer against General Graardor: DPS, max hit and accuracy, and the special attack's max hit, accuracy and expected damage" width="163"><br>The DPS overlay</p>

## What it shows
- **The DPS overlay:** your weapon's DPS, max hit and accuracy against the monster you're fighting, and its special attack's. It follows drained Defence, the boss's phase and raid scaling. It works against any monster.
- **Party DPS:** in a RuneLite party, each member's damage, expected damage and luck. Rank by expected to see who did the most with the dice taken out. Members without the plugin are listed with an estimate.
- **Luck for every kill:** after a boss kill, where your damage fell among the ways the same attacks could have rolled (top 5%, average, bottom 5%), the seconds that saved or cost, and each weapon's DPS against expected.

<table>
<tr>
<td width="50%"><img src="docs/images/panel-party.png" alt="The side panel after a Tombs of Amascut room at Zebak, three in the RuneLite party each running the plugin: time 2:09, average luck, Kill DPS 22.9 against 21.8 expected, and the party meter with each member's damage, expected damage and luck" width="242"></td>
<td width="50%"><img src="docs/images/panel-fight.png" alt="The side panel after a General Graardor kill: time 0:34, average luck, Kill DPS 6.8 against 6.8 expected, and the damage by weapon against expected" width="242"></td>
</tr>
<tr><td>A party where everyone runs the plugin (invented names)</td><td>Your kill card and weapons after a kill</td></tr>
</table>

Every number explains itself on hover. Settings: [docs/SETTINGS.md](docs/SETTINGS.md).

## Privacy
- **One download:** the OSRS Wiki DPS calculator's monster data, at most once a week.
- **Your own numbers go to your RuneLite party** while you're in one. **Share with my RuneLite party** turns it off.
- **Nothing else leaves your computer,** and it never shows the boss's attacks. Details: [docs/PRIVACY.md](docs/PRIVACY.md).

## Known limits
- A thrall's, recoil's, vengeance's and cannon's damage counts as yours (a thrall's expected damage is added, so luck stays about right).
- Defence drained by someone outside your RuneLite party is seen for the warhammer and Bandos godsword only.
- Only bosses get a kill card.

The full list: [docs/LIMITS.md](docs/LIMITS.md).

## Planned
Returning from the full version in later updates: kill history and personal bests, Skill grading, the in-fight overlay, CSV export, and thrall damage kept apart from yours.

## About
**1.0** is the first release ([changelog](CHANGELOG.md)). Luck vs Skill began as a fork of Arodab's [PvM Performance Tracker](https://github.com/Arodab/pvm-performance-tracker); the two install side by side.

**Credits:** Arodab, the LlemonDuck dps-calculator, the [OSRS Wiki](https://oldschool.runescape.wiki) and its DPS calculator, GearScape, and RuneLite's Special Attack Counter, Better Party Defence and Party Defence Tracker; thanks to Kinomoto and zLost. Notices: [`THIRD-PARTY.md`](THIRD-PARTY.md).

**Feedback:** [open an issue](https://github.com/Kuderic/luck-vs-skill/issues/new/choose). **Developing:** [docs/DEVELOPING.md](docs/DEVELOPING.md).
