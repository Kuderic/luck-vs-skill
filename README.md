# Luck vs Skill

A RuneLite plugin for bossing. It works out what each of your attacks should do, from your gear, levels, boosts and prayers against the monster's defence, and shows you three things with it:

- **An accurate DPS box:** your weapon's DPS, max hit and accuracy against the monster you're fighting, following its drained Defence, its phase and raid scaling.
- **Party DPS:** in a RuneLite party, each member's damage next to the damage their attacks should have done, so you can see who did the most with luck taken out.
- **Luck for every kill:** how your damage compares with all the ways the same attacks could have rolled, and the seconds the dice saved or cost you.

<img src="docs/images/recorded-party-live.png" alt="The side panel 44 seconds into a duo Yama fight: luck so far bottom 18%, Kill DPS 10.2 against 11.5 expected, the party meter with your row and your partner's estimate, and the damage by weapon" width="286">

A live duo fight at Yama, 44 seconds in: your luck so far, your Kill DPS against expected, and the party meter. Your partner doesn't run the plugin, so their row is an estimate (~8.7). Their name is covered.

<table>
<tr>
<td><img src="docs/images/overlay-loadout.png" alt="The DPS overlay for a Dragon warhammer against General Graardor: DPS, max hit and accuracy, and the special attack's max hit, accuracy and expected damage"></td>
<td><img src="docs/images/panel-party.png" alt="The side panel in a party of three at Zebak after the kill: each member's damage, expected damage and luck, the members without the plugin as others, then your own damage by weapon" width="242"></td>
</tr>
<tr><td>The DPS overlay</td><td>The side panel in a party</td></tr>
</table>

## The DPS overlay
A box over the game with your weapon's **DPS**, **max hit** and **accuracy** against the monster it names, and its special attack's, worked out as the [OSRS Wiki's DPS calculator](https://tools.runescape.wiki/osrs-dps/) does. It follows the fight: the Defence your and your party's specials drain, the boss's phase, and raid scaling in the Chambers of Xeric and the Tombs of Amascut. Turn off **Always show DPS overlay** to show it only in fights.

## Party DPS
In a RuneLite party, the side panel opens with a row for each member in the fight: **damage** (DPS while it runs), **expected** damage and **luck**. Click `dmg`, `exp` or `luck` to rank by it; ranking by expected takes the dice out. Members who don't run the plugin are listed too, with the damage nobody shared as **others**.

## Luck for every kill
After each boss kill, a card shows the time, your **luck** (top N%, average or bottom N% of how the same attacks could have rolled, and the seconds that saved or cost), your **Kill DPS** against expected (per second of the whole kill), and each weapon's, spell's and special's damage against expected, with its DPS while attacking on the row and on hover. It updates as your hits land; every number explains itself in its tooltip.

<img src="docs/images/panel-fight.png" alt="The side panel after a General Graardor kill: time 0:34, average luck, Kill DPS 6.8 against 6.8 expected, and the damage by weapon against expected" width="242">

Only bosses open a fight; the DPS overlay works against any monster. All settings are listed in [docs/SETTINGS.md](docs/SETTINGS.md).

## Privacy
- **One download:** the OSRS Wiki DPS calculator's monster data, from GitHub, at most once a week.
- **Your own numbers go to your RuneLite party,** through RuneLite's party service, only while you're in one. **Share with my RuneLite party** turns it off.
- **Nothing else leaves your computer.** During a fight it shows only your and your party's own output, never the boss's attacks. The details: [docs/PRIVACY.md](docs/PRIVACY.md).

## Known limits
- **Thralls:** a thrall's damage counts as yours, with its expected damage added (about right solo; a little high when a party member's thrall is out too).
- **Recoil, vengeance and cannons:** their damage counts as yours.
- **Drained Defence:** a warhammer or Bandos godsword special by a player outside your RuneLite party is seen; other specials (the elder maul, the arclight) only from party members, whose Special Attack Counter or Better Party Defence must be on.
- **A draining special that misses** isn't counted as bad luck: luck covers the damage dice only.
- **Tombs of Amascut:** the party size is read from the raid's party slots, which was checked on one duo raid.
- **Checked bosses:** the engine was checked against real kills at about 20 bosses; the rest come from the Wiki and the DPS calculator.

The full list: [docs/LIMITS.md](docs/LIMITS.md).

## Changelog
**1.0**, the first release:

- **The DPS overlay:** DPS, max hit and accuracy against the monster you're fighting, following its drained Defence, its phase and raid scaling.
- **Party DPS:** each member's damage, expected damage and luck, ranked by any of the three.
- **Luck for every kill,** in seconds too, with your damage by weapon against expected.

The full notes are in [`CHANGELOG.md`](CHANGELOG.md).

## Planned: features returning from the full version
These are in the full version, and may come back in a later update:

- **Kill history and personal bests:** every kill saved, with your bests and progress at each boss.
- **Skill grading:** how close you came to a perfect fight, graded against your own kills.
- **The in-fight overlay:** damage against expected, luck and the breakdown over the game while you fight.
- **CSV export** of your fights.
- **Thrall and other damage kept apart from yours:** your XP drops show which splats were yours, so a thrall's, recoil's and vengeance's splats themselves stay out of your damage and luck.

## About
Luck vs Skill began as a fork of Arodab's [PvM Performance Tracker](https://github.com/Arodab/pvm-performance-tracker). It's its own plugin, with its own settings and folder, so the two can be installed side by side.

**Credits:** Arodab, the LlemonDuck dps-calculator, the [OSRS Wiki](https://oldschool.runescape.wiki) and its DPS calculator, GearScape, and RuneLite's Special Attack Counter, Better Party Defence and Party Defence Tracker; thanks to Kinomoto and zLost for their feedback. Notices are in [`THIRD-PARTY.md`](THIRD-PARTY.md).

**Feedback:** found something wrong, or want something added? [Open an issue](https://github.com/Kuderic/luck-vs-skill/issues/new/choose).

**More:** [settings](docs/SETTINGS.md) · [privacy](docs/PRIVACY.md) · [known limits](docs/LIMITS.md) · [developing](docs/DEVELOPING.md)
