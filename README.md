# Luck vs Skill

A party DPS meter for bossing that measures every player against what they should have hit. It shows DPS beside an accurate expected DPS, how lucky each kill was, your damage by weapon, and a live DPS and max hit box for the gear you're wearing. Expected damage is worked out from your gear, levels, boosts and prayers against the monster's defence, as the [OSRS Wiki's DPS calculator](https://tools.runescape.wiki/osrs-dps/) does, and it keeps up with the fight. Over 136 solo Araxxor kills, the damage dealt came within 1% of what the plugin expected, and lucky and unlucky kills came as often as it predicted.

The code is written with Claude Code; I design it, test it in my own PvM sessions and maintain it. More under [How it's made](#how-its-made).

## What it shows
### The DPS meter
A table on the screen at every boss: damage, DPS, expected DPS and how far you are ahead of or behind it (+/-). In a RuneLite party each member has a row, most DPS first. Members without the plugin are listed with an estimate.

<img src="docs/images/recorded-dps-meter.webp" alt="The DPS meter through the end of a duo Yama kill: his hitpoints and health bar fall from 30% to nothing, over a row for each player with damage, DPS, expected DPS and the difference. The partner's bar is past its expected mark, yours is short of it" width="584">

The end of a duo Yama kill, sped up. `~` marks an estimate.

### The DPS overlay
Your weapon's DPS, max hit and accuracy against the monster you're fighting, and its special attack's max hit, accuracy and expected damage. The numbers follow the boss's drained Defence and its phase, and include raid scaling. It works against any monster.

<img src="docs/images/overlay-loadout.png" alt="The DPS overlay for a Dragon warhammer against General Graardor: DPS, max hit and accuracy, and the special attack's max hit, accuracy and expected damage" width="246">

### Luck for every kill
After a boss kill, the side panel shows where your damage fell among the ways the same attacks could have rolled (top 5%, average, bottom 5%), how many seconds your luck saved or cost you, and each weapon's DPS against expected. In a party the meter's table is there too; click a member who has the plugin to see their weapons.

<img src="docs/images/recorded-party-kill.webp" alt="The side panel through the end of a duo Yama kill: the clock, your luck and DPS, the party's table and the damage by weapon change as hits land, then the finished kill card reads luck bottom 17%, 18 seconds lost" width="292">

The same kill in the side panel, sped up.

Click a weapon in the Damage card and its row opens with its attacks and luck, and its hit rate, average hit, damage and biggest hit beside what was expected. Settings: [docs/SETTINGS.md](docs/SETTINGS.md).

## How it's made
The code for Luck vs Skill is written with Claude Code. I've put a lot of my own time into designing, testing and improving it: I play OSRS, I use the plugin in my own PvM sessions, and when a number doesn't look right I chase it down.

The project has gone through over 400 pull requests and has a suite of more than 1,500 automated tests. Combat calculations are cross-checked against real in-game debug logs and the OSRS Wiki's DPS calculator.

I take accuracy seriously and I maintain the plugin. If you see a wrong number or something unexpected, please [open an issue](https://github.com/Kuderic/luck-vs-skill/issues/new/choose) with a saved debug log so I can look into it.

## Privacy
- **One download:** the OSRS Wiki DPS calculator's monster data, at most once a week.
- **Your own numbers go to your RuneLite party** while you're in one. **Share with my RuneLite party** turns it off.
- **Nothing else leaves your computer,** and it never shows the boss's attacks. Details: [docs/PRIVACY.md](docs/PRIVACY.md).

## Known limits
- A thrall's damage has a row of its own, told from yours by its size, so a few small hits of yours can count as your thrall's. Recoil's, vengeance's and a cannon's damage still count as yours.
- When someone outside your RuneLite party drains a boss's Defence, only the dragon warhammer and Bandos godsword are counted.
- Only bosses get a kill card.

The full list: [docs/LIMITS.md](docs/LIMITS.md).

## Planned
These features of the full version are planned for later updates: kill history and personal bests, Skill grading, the in-fight overlay and CSV export.

## Changelog
**1.2.0:** your thrall's damage has a row of its own; thrall, burn, poison and venom each have a colour, always under your weapons; clicking a weapon opens its figures beside what was expected; luck shows from your first attack; the DPS meter updates as your hit lands, for you and your party; the side panel has edges; one new setting hides the DPS overlay's Spec section and another the boss title on the DPS meter; a setting or a drag of its height limits the DPS meter's rows; a click on a party member shows their weapons; the Kalphite Queen's second form counts its own hitpoints, and a Corporeal Beast kill made over many trips out of her cave is one fight (neither seen in a client yet); and Save log is under the Damage card, with a link for feedback.

**1.1.1:** the DPS meter keeps its place after a restart, also beside Customizable XP Drops (place it once more after this update); at The Nightmare and Phosani's Nightmare, damage to the totems counts, a hit on her while they're up expects nothing, and The Nightmare's kills no longer run into each other (the Nightmares' changes haven't been seen in a client yet); a melee hit for 0 on Akkha while he can't be hurt expects nothing; Ocellus's last phase uses his lower ranged and magic defences (from the OSRS Wiki, not yet checked against a real kill), so luck there no longer reads too high; the warnings at Bork and Ocellus say what isn't counted yet.

**1.1.0:** a DPS meter on the screen at every boss, alone or in a party (**Show DPS meter** turns it off, **Keep DPS meter up** leaves it up between fights), with its table under the kill card in a party; a simpler side panel that is always live, and fewer settings; one boss · adds · all switch for the card, the meter and the damage rows; time on a boss's small adds no longer lowers your DPS on the boss; a partner's opening warhammer or godsword special now counts; after a raid the last room stays on show; spells that aren't attacks no longer count as misses; and luck under 1% reads to a tenth of a percent. The rest: [CHANGELOG.md](CHANGELOG.md).

**1.0.3:** the Moons of Peril (Blue, Blood and Eclipse) now each get a kill card, luck and a party row, their enraged phase included; a party member's dragon warhammer or Bandos godsword special now lowers the boss's Defence in your numbers even when they don't run the Special Attack Counter plugin; and the Fractured Archive's Smorks, Dreadnoth the Jellied and Dagon'hai Elder now open a fight.

**1.0.2:** in a party, another member's arrows are no longer counted as your attacks, which made expected damage read too high; a boss fought after a Tombs of Amascut raid is no longer filed under the raid; the party table's column names no longer look like buttons; hovering luck, a weapon row or a party member says what the number covers; and the message after Save debug log names the folder.

**1.0.1:** the Doom of Mokhaiotl's shield (with a demonbane weapon) and burrowed form can't be missed, and Vorkath takes half damage during his acid special, so luck reads more accurately. Two overlay timers are now one setting.

**1.0** (first release): the DPS overlay, party DPS and luck for every kill. The full list: [CHANGELOG.md](CHANGELOG.md).

## About
Luck vs Skill began as a fork of Arodab's [PvM Performance Tracker](https://github.com/Arodab/pvm-performance-tracker).

**Credits:** Arodab, the LlemonDuck dps-calculator, the [OSRS Wiki](https://oldschool.runescape.wiki) and its DPS calculator, GearScape, and RuneLite's Special Attack Counter, Better Party Defence and Party Defence Tracker. Notices: [`THIRD-PARTY.md`](THIRD-PARTY.md).

**Feedback:** [open an issue](https://github.com/Kuderic/luck-vs-skill/issues/new/choose). **Developing:** [docs/DEVELOPING.md](docs/DEVELOPING.md).
