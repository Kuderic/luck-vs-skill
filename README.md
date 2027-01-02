# Luck vs Skill

A party DPS meter for bossing, and the only one on the Plugin Hub that measures every player against an accurate expected DPS, weapon by weapon. Expected damage is worked out the way the [OSRS Wiki's DPS calculator](https://tools.runescape.wiki/osrs-dps/) does, from gear, boosts, prayers and Defence-draining specials.

AI disclosure: Yes, this was written with the help of Claude code, but I'm also a software engineer by profession. If you see a wrong number, missing boss mechanics, or something unexpected, please [open an issue](https://github.com/Kuderic/luck-vs-skill/issues/new/choose) with a saved debug log so I can get it fixed.

## Party DPS with a per-weapon breakdown
<img src="docs/images/sidebar-kill.png" alt="The side panel after a duo Wardens kill: the kill's time and luck, the party's table with each player's damage, DPS and expected DPS, and your damage by weapon with every weapon beside what was expected" width="302"> <img src="docs/images/sidebar-party-member.png" alt="The same kill with the partner's row clicked: the Damage card lists the partner's weapons, each with its damage, its attacks and what was expected" width="302">

The side panel after a duo Wardens kill. Left: your damage by weapon. Right: your partner's, after a click on their row.

Every party member gets damage, DPS, expected DPS and the gap between the two (+/-). Click a weapon for its hit rate, average hit and biggest hit. The card on top says how lucky the kill was and how many seconds that saved or cost you.

During a fight the same table is on your game screen. Members without the plugin show an estimate, marked `~`.

<img src="docs/images/recorded-dps-meter.webp" alt="The DPS meter through the end of a duo Yama kill: his hitpoints and health bar fall from 30% to nothing, over a row for each player with damage, DPS, expected DPS and the difference. The partner's bar is past its expected mark, yours is short of it" width="584">

The end of a duo Yama kill, sped up.

## The DPS overlay
Stop alt-tabbing to the DPS calculator. This one sits on your game screen and recalculates every game tick. Every gear swap, prayer and stat boost counts the moment it happens, and so do Defence drains on the boss, its phases and mechanics, and raid scaling. It works against any monster.

<img src="docs/images/overlay-loadout.png" alt="The DPS overlay for a Dragon warhammer against General Graardor: DPS, max hit and accuracy, and the special attack's max hit, accuracy and expected damage" width="246">

## Privacy
- **One download:** the OSRS Wiki DPS calculator's monster data, at most once a week.
- **Your own numbers go to your RuneLite party** while you're in one. **Share with my RuneLite party** turns it off.
- **Nothing else leaves your computer,** and it never shows the boss's attacks. Details: [docs/PRIVACY.md](docs/PRIVACY.md).

## Known limits
- Your thrall's hits are told from yours by their size, so a few small hits of yours can land in its row.
- Recoil, vengeance and cannon damage count as yours.
- Defence drains by players outside your RuneLite party are seen only for the dragon warhammer and Bandos godsword.
- Only bosses get a kill card.

The full list: [docs/LIMITS.md](docs/LIMITS.md).

## Planned
Kill history: every kill saved, so you can look back at past kills and personal bests.

## About
Luck vs Skill began as a fork of Arodab's [PvM Performance Tracker](https://github.com/Arodab/pvm-performance-tracker).

**Credits:** Arodab, the LlemonDuck dps-calculator, the [OSRS Wiki](https://oldschool.runescape.wiki) and its DPS calculator, GearScape, and RuneLite's Special Attack Counter, Better Party Defence and Party Defence Tracker. Notices: [`THIRD-PARTY.md`](THIRD-PARTY.md).

[Changelog](CHANGELOG.md) · [Settings](docs/SETTINGS.md) · [Feedback](https://github.com/Kuderic/luck-vs-skill/issues/new/choose) · [Developing](docs/DEVELOPING.md)
