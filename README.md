# Luck vs Skill

An accurate DPS box and party DPS meter for bossing, with the luck of every kill. It works out what each attack should do from your gear, levels, boosts and prayers against the monster's defence, as the [OSRS Wiki's DPS calculator](https://tools.runescape.wiki/osrs-dps/) does, and keeps up with the fight.

## What it shows
- **The DPS overlay:** your weapon's DPS, max hit and accuracy against the monster you're fighting, and its special attack's. It follows drained Defence, the boss's phase and raid scaling. It works against any monster.
- **Party DPS:** in a RuneLite party, each member's damage, expected damage and luck. Rank by expected to see who did the most with the dice taken out. Members without the plugin are listed with an estimate.
- **Luck for every kill:** after a boss kill, where your damage fell among the ways the same attacks could have rolled (top 5%, average, bottom 5%), the seconds that saved or cost, and each weapon's DPS against expected.

<table>
<tr>
<td valign="top"><img src="docs/images/recorded-party-live.png" alt="The side panel 44 seconds into a duo Yama fight: luck so far bottom 18%, Kill DPS 10.2 against 11.5 expected, the party meter with your row and your partner's estimate, and the damage by weapon" width="264"></td>
<td valign="top"><img src="docs/images/overlay-loadout.png" alt="The DPS overlay for a Dragon warhammer against General Graardor: DPS, max hit and accuracy, and the special attack's max hit, accuracy and expected damage" width="246"></td>
</tr>
<tr><td valign="top">The side panel in a live duo fight<br>(the partner's name is covered)</td><td valign="top">The DPS overlay</td></tr>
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

## How it's worked out
- **Expected damage** is worked out for every attack you make, from your gear, levels, boosts and prayer against the monster's Defence at that moment, the way the OSRS Wiki's DPS calculator does.
- **Drained Defence counts:** your specials and your party's lower it for everyone's numbers, within each boss's limits.
- **Luck** compares your damage with that expected damage over the whole kill, the boss and its adds together.
- **Kill DPS** is per second of the whole kill; **a weapon's DPS** counts only its own attack time, so it doesn't drop while you dodge.
- **Checked against real kills** at 18 bosses; [docs/LIMITS.md](docs/LIMITS.md) lists what isn't covered.

## Planned
Returning from the full version in later updates: kill history and personal bests, Skill grading, the in-fight overlay, CSV export, and thrall damage kept apart from yours.

## Changelog
**1.0.1:** the Doom of Mokhaiotl's shield (with a demonbane weapon) and burrowed form can't be missed, and Vorkath takes half damage during his acid special, so luck reads more accurately. Removed a deprecated setting.

**1.0** (first release): the DPS overlay, party DPS and luck for every kill. The full list: [CHANGELOG.md](CHANGELOG.md).

## About
Luck vs Skill began as a fork of Arodab's [PvM Performance Tracker](https://github.com/Arodab/pvm-performance-tracker).

**Credits:** Arodab, the LlemonDuck dps-calculator, the [OSRS Wiki](https://oldschool.runescape.wiki) and its DPS calculator, GearScape, and RuneLite's Special Attack Counter, Better Party Defence and Party Defence Tracker. Notices: [`THIRD-PARTY.md`](THIRD-PARTY.md).

**Feedback:** [open an issue](https://github.com/Kuderic/luck-vs-skill/issues/new/choose). **Developing:** [docs/DEVELOPING.md](docs/DEVELOPING.md).
