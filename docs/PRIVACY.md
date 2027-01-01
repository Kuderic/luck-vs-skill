# Privacy: what Luck vs Skill sends and shows

## What it sends
One download, your own numbers to your RuneLite party if you're in one, and nothing uploaded anywhere else.
- **Monster stats:**
  - **When:** the plugin starts and its copy is missing or more than 7 days old.
  - **What:** `monsters.json`, the monster data of the [OSRS Wiki's DPS calculator](https://github.com/weirdgloop/osrs-dps-calc), from GitHub (`raw.githubusercontent.com`). It uses RuneLite's own web client and identifies itself only as `RuneLite plugin luck-vs-skill`.
  - **What GitHub sees:** your IP address, as with any download. Nothing about your account goes with it.
  - **The copy** is kept in your data folder. If the download fails, the plugin uses the copy it has.
- **Your RuneLite party** (on by default): only while you're in a party, and only through RuneLite's own party service to that party's members. Turn off **Share with my RuneLite party** and nothing is sent; others' numbers still show.
  - **During a boss fight,** as each of your hits is counted (at most every 2 ticks), every 5 ticks while none lands, and once as the room ends:
    - the room's name and start, and the raid's name if you're in one;
    - your damage and its expected damage, and other damage of yours (burn, poison and the like);
    - your attacks, combat ticks and the kill;
    - your luck (its percentile and seconds);
    - the same figures for the boss alone and for its adds, when the room has adds;
    - up to 8 attack rows, each a weapon or spell by its game id, with its attacks, landings, damage and expected damage. Members can see these: a click on your row in their side panel lists them.
  - **Never sent:** your name (members see it from RuneLite's party, as in any party plugin), your armour, location, stats or account.
  - The plugin also reads the special attacks your party members' clients announce (RuneLite's Special Attack Counter and Better Party Defence send them), to follow the Defence they drain.
- **Everything else stays on your computer,** in `~/.runelite/plugin-data/luck-vs-skill/`:
  - `monsters.json`, the downloaded monster stats;
  - debug logs (`pvm-debug-*.log`), only while **Debug logging** is on or when you press **Save log** or **Save debug log**. A log holds the plugin's version, the gear you wore, the monsters you fought, your prayers, your hits and what was expected of them, your luck, a kill's count or time, and the world number. No player's name goes in it, yours or a party member's, and no chat;
- **Boss icons** come from the game client itself.

## What it never shows during a fight
Only your own output and your party members' own output: your damage, DPS, luck so far and the clock, theirs as they share it, and the Defence your and your party's special attacks took. Of the boss, only its name and the hitpoints it has left. Nothing about its attacks, no timers, and nothing about when to do anything, as Jagex's rules for third-party clients require. Damage changes judged from what the boss does (the Alchemical Hydra's shield, for one) count in a kill's expected damage, but never move the live figures.

[Back to the README](../README.md)
