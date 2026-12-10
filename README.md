# Luck vs Skill

A RuneLite plugin for bossing. It works out what each of your attacks should do, from your gear, levels, boosts and prayers against the monster's defence, and shows you three things with it:

- **An accurate DPS box:** your weapon's DPS, max hit and accuracy against the monster you're fighting, following its drained Defence, its phase and raid scaling.
- **Party DPS:** in a RuneLite party, each member's damage next to the damage their attacks should have done, so you can see who did the most with luck taken out.
- **Luck for every kill:** how your damage compares with all the ways the same attacks could have rolled, and the seconds the dice saved or cost you.

There's no account to make, and nothing about you is uploaded; in a RuneLite party, only your own numbers go to its members (see [What it sends](#what-it-sends)).

<img src="docs/images/recorded-party-yama.webp" alt="Video: the side panel through the end of a duo Yama kill: the card, the party meter and the damage by weapon update as the hits land, then the kill at 3:16 with average luck" width="242">

A duo Yama kill on the side panel: the last ten seconds of hits (at double speed), then the kill at 3:16, luck average, the dice costing five seconds. The partner's name is covered (<a href="docs/images/recorded-party-yama.gif">GIF</a>).

<table>
<tr>
<td><img src="docs/images/overlay-loadout.png" alt="The DPS overlay for a Dragon warhammer against General Graardor: DPS, max hit and accuracy, and the special attack's max hit, accuracy and expected damage"></td>
<td><img src="docs/images/panel-party.png" alt="The side panel in a party of three at Zebak after the kill: each member's damage, expected damage and luck, the members without the plugin as others, then your own damage by weapon" width="242"></td>
</tr>
<tr><td>The DPS overlay</td><td>The side panel in a party</td></tr>
</table>

## The DPS overlay
A box over the game with your current weapon's **DPS**, **max hit** and **accuracy** against the monster it names, and its special attack's max hit, accuracy and expected damage.

- **It's worked out the way the [OSRS Wiki's DPS calculator](https://tools.runescape.wiki/osrs-dps/) does it:** your gear and set effects, the slayer helmet on task, golembane weapons against golems, flat armour, bolt procs, your boosts and prayers.
- **It follows the fight:**
  - **Drained Defence:** your special attacks and your party's (a warhammer, a godsword, an arclight) lower the target's Defence, and the box follows, within each boss's floors and caps, and as the Defence comes back.
  - **The boss's phase:** a boss whose stats change between forms or phases is read as the form it's in.
  - **Raid scaling:** bosses in the Chambers of Xeric and the Tombs of Amascut are scaled for party size and raid level.
- **It stays up outside fights,** against the last monster you fought. After a minute without an attack it shrinks to what needs no monster: the max hit and the special's. To show it only in fights, turn off **Always show DPS overlay**.

<img src="docs/images/overlay-mid-fight.png" alt="The DPS overlay for an Abyssal tentacle against General Graardor">

## Party DPS
In a RuneLite party, the side panel opens on a **Party** section above your own figures.

- **A row for each member in the fight,** with their **damage** (DPS while the fight runs), their **expected** damage and their **luck** on a small track. Click `dmg`, `exp` or `luck` to rank by that figure: ranking by expected shows who played the strongest attacks, whatever the dice did.
- **Members who don't run the plugin** are listed too. The damage nobody shared goes to **others**, as an estimate.
- **How sharing works:** each member's plugin sends only their own figures, through RuneLite's own party service, to the party they joined. It's on by default; **Share with my RuneLite party** turns it off. Exactly what's sent is under [What it sends](#what-it-sends).

Discord pictures show when RuneLite's Discord plugin provides them. The party picture is drawn by the plugin's own code from a made-up room with invented names.

## Luck for every kill
Below the party, the side panel shows the kill on a card:

<table>
<tr>
<td><img src="docs/images/panel-fight.png" alt="The side panel after a General Graardor kill: time 0:34, average luck, DPS 6.8 against 6.8 expected, and the damage by weapon" width="242"></td>
<td><img src="docs/images/panel-fight-live.png" alt="The side panel during the same kill: the clock at 0:22, luck so far, and the damage by weapon so far" width="242"></td>
</tr>
<tr><td>After the kill</td><td>During the fight (<a href="docs/images/panel-fight-live.gif">animated</a>)</td></tr>
</table>

- **Time:** the kill's clock.
- **Luck:** where your damage falls among all the ways the same attacks could have rolled: **top N%** when the dice were kind, **bottom N%** when they weren't, **average** for the middle half. A marker on the track shows where, and the seconds it saved or cost.
- **DPS against expected** (`DPS 6.8 · exp 6.8`), counted over the time your attacks took.
- **Damage:** your damage against expected (`234 · exp 234`), then each weapon, spell and special with its DPS against expected, to judge which does best against a boss or its adds. At a boss with adds, switch between the boss, its adds or both.

The card updates as your hits land. Every number explains itself in its tooltip.

Bosses with parts, phases or adds are one kill each; weak adds are swatted in passing without opening a fight. Only bosses open a fight; the DPS overlay works against any monster.

## Settings
| Section | Setting | Default | What it does |
|---|---|---|---|
| DPS overlay | Show DPS overlay | on | The box itself. Drag it anywhere. |
| | Always show DPS overlay | on | Keep it up outside fights, against the last monster you fought. |
| | DPS overlay simplifies after (s) | 60 | With Always show on: after this long without an attack, only the max hits. 0 never simplifies. |
| | Bosses only | on | Show the box only while fighting a boss, or anything in a boss's room. |
| | Keep last fight up (s) | 60 | How long a finished fight stays on the box. 0 keeps it until your next fight. |
| Side panel | Update during fights | on | Update every tick while you fight. Off: the panel fills in when the fight ends, for slower PCs. |
| | Larger text | on | Bigger text in the side panel. |
| | Smooth font | on | Your system's font, sharp at Windows' 125% and 150% scaling. Off: the game's own font. |
| | Share with my RuneLite party | on | Send your own figures to your RuneLite party (below). |
| Data & debugging | Debug logging | off | Write everything the plugin sees to a file, for chasing a problem. |

The drawn pictures here use the game's own font at its usual size (Larger text and Smooth font off).

## What it sends
One download, your own numbers to your RuneLite party if you're in one, and nothing uploaded anywhere else.
- **Monster stats:**
  - **When:** the plugin starts and its copy is missing or more than 7 days old.
  - **What:** `monsters.json`, the monster data of the [OSRS Wiki's DPS calculator](https://github.com/weirdgloop/osrs-dps-calc), from GitHub (`raw.githubusercontent.com`). It uses RuneLite's own web client and identifies itself only as `RuneLite plugin luck-vs-skill`.
  - **What GitHub sees:** your IP address, as with any download. Nothing about your account goes with it.
  - **The copy** is kept in your data folder. If the download fails, the plugin uses the copy it has.
- **Your RuneLite party** (on by default): only while you're in a party, and only through RuneLite's own party service to that party's members. Turn off **Share with my RuneLite party** and nothing is sent; others' numbers still show.
  - **During a boss fight,** at most every 5 ticks, and once as the room ends:
    - the room's name and start, and the raid's name if you're in one;
    - your damage and its expected damage, and other damage of yours (burn, poison and the like);
    - your attacks, combat ticks and the kill;
    - your luck (its percentile and seconds);
    - up to 8 attack rows, each a weapon or spell by its game id, with its attacks, landings, damage and expected damage.
  - **Never sent:** your name (members see it from RuneLite's party, as in any party plugin), your armour, location, stats or account.
  - The plugin also reads the special attacks your party members' clients announce (RuneLite's Special Attack Counter and Better Party Defence send them), to follow the Defence they drain.
- **Everything else stays on your computer,** in `~/.runelite/plugin-data/luck-vs-skill/`:
  - `monsters.json`, the downloaded monster stats;
  - debug logs (`pvm-debug-*.log`), only while **Debug logging** is on or when you press **Save log** or **Save debug log**.
  - Boss icons come from the game client itself.

## What it never shows during a fight
Only your own output and your party members' own output: your damage, DPS, luck so far and the clock, theirs as they share it, and the Defence your and your party's special attacks took. Nothing about the boss's attacks, no timers, and nothing about when to do anything, as Jagex's rules for third-party clients require. Damage changes judged from what the boss does (the Alchemical Hydra's shield, for one) count in a kill's expected damage, but never move the live figures.

## Known limits
- **Thralls:** a thrall's damage counts as yours, with its expected damage added (about right solo; a little high when a party member's thrall is out too).
- **Recoil, vengeance and cannons:** their damage counts as yours.
- **Drained Defence:**
  - specials by players outside your party aren't seen;
  - a party member's specials are seen only when their client sends them: RuneLite's Special Attack Counter or Better Party Defence must be on for them;
  - a draining special that misses isn't counted as bad luck: luck covers the damage dice only.
- **Checked against real kills:** the expected-damage engine was checked against debug logs, each kill's damage reconciled with the boss's hitpoints, at these bosses:
  - Vardorvis, the Abyssal Sire, the Leviathan, Araxxor, Cerberus, Venenatis, Yama (duo), Hespori, the Great Olm (Chambers of Xeric, solo), the Alchemical Hydra, the Barrows brothers, Sarachnis, the Moons of Peril, Brutus;
  - and in the Tombs of Amascut, Kephri, Ba-Ba, Zebak and the Wardens.

  Vorkath, the Royal Titans, the Hueycoatl, Doom of Mokhaiotl and Akkha were fixed from logs and wait for a check. Every other boss comes from the OSRS Wiki and the DPS calculator, not yet from logs.
- **In the Tombs with a party,** a boss's hitpoints are read from its health bar; a monster without one is counted at its one-player hitpoints.
- **Not modelled:**
  - the Awakened Desert Treasure II mechanics beyond their stats;
  - Umbra's and Glacies' Vows (Leagues only) and Defence-lowering spells;
  - burn from burning claws in *expected* damage;
  - the Theatre of Blood hasn't been checked; shields and poise there (Verzik's first phase) may count as damage.
- **Guessed, where no source says:** what counts as behind the Leviathan for a back shot, and how its 33% reduction rounds; how fast drained Defence comes back (mostly from a wiki user's measurements).

Found something wrong, or want something added? [Open an issue](https://github.com/Kuderic/luck-vs-skill/issues/new/choose): the bug form says how to attach a debug log.

## Where it came from
Luck vs Skill began as a fork of Arodab's [PvM Performance Tracker](https://github.com/Arodab/pvm-performance-tracker), and builds on his combat model. It fixed the build against current RuneLite, and its full version counts thrall hits apart from your own ([Arodab's issue #1](https://github.com/Arodab/pvm-performance-tracker/issues/1)).

It's its own plugin, with its own settings and its own folder. Nothing it does reads, moves or changes PvM Performance Tracker's settings or fight history, so the two can be installed side by side.

## Changelog
**1.0**, the first release:
- **The DPS overlay:** DPS, max hit and accuracy against the monster you're fighting, following its drained Defence, its phase and raid scaling.
- **Party DPS:** each member's damage, expected damage and luck, ranked by any of the three.
- **Luck for every kill,** in seconds too, with your damage by weapon against expected.

The full notes are in [`CHANGELOG.md`](CHANGELOG.md).

## Developing
These are the steps that work on Windows. Run them in PowerShell, from the repo folder.

1. **Install JDK 11** (once):
   ```powershell
   winget install EclipseAdoptium.Temurin.11.JDK
   ```
2. **Point `JAVA_HOME` at it** (in every new PowerShell window):
   ```powershell
   $env:JAVA_HOME = (Get-ChildItem "C:\Program Files\Eclipse Adoptium" -Directory -Filter "jdk-11*" | Select-Object -First 1).FullName
   ```
   Or paste the exact folder, e.g. `$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-11.0.x-hotspot"`.
3. **Start the dev client** with the plugin loaded (developer mode):
   ```powershell
   .\gradlew.bat run
   ```
4. **Log in:** in the client's sidebar, open the Jagex account panel → **Add Jagex Account** → sign in → pick your character → **Play Now**. If an old `.runelite\credentials.properties` exists, delete it first.
5. **Capture a debug log:** turn on **Debug logging** in the plugin's settings, and everything from then on goes to a file. Or press **Save log** under the side panel's Tools, or **Save debug log** on a boss-data warning, for the last few thousand lines.
6. **Find the files** in `%USERPROFILE%\.runelite\plugin-data\luck-vs-skill\`: `pvm-debug-recent-*.log` (the button) and `pvm-debug-*.log` (the setting).

**Party echo (testing the party meter alone):** set `LUCKVSSKILL_PARTY_ECHO=true` before `run` (PowerShell: `$env:LUCKVSSKILL_PARTY_ECHO="true"`) to see your own figures back as "You (echo)". Off by default, since in a real party it shows your damage twice.

**Side by side with the full edition:** the full plugin, with the features under [Planned](#planned-features-returning-from-the-full-version), is on the `master` branch.
- **Run both:** `.\gradlew.bat runOracle` (or `./gradlew runOracle`) starts the dev client with this edition and the full one loaded together, so both see the same fights. Run `git fetch` first; `-PoracleRef=<branch or commit>` loads another one.
- **The full one** shows as **Luck vs Skill (master)**, with its own settings and its own folder, `plugin-data\luck-vs-skill-oracle\`.
- **Compare:** turn on **Debug logging** in both plugins' settings, play, then compare the two logs:
  ```
  python scripts/oracle_compare.py "%USERPROFILE%\.runelite\plugin-data\luck-vs-skill" "%USERPROFILE%\.runelite\plugin-data\luck-vs-skill-oracle"
  ```
  It pairs the fights and flags any whose expected damage is more than 2% apart or whose luck percentile is more than 5 points apart (a folder means its newest `pvm-debug-*.log`).

**Tests:** `.\gradlew.bat test` on Windows, or `./gradlew test` on Linux and macOS (JDK 11 or newer). CI runs them on every push and pull request, and counts the plugin's size the way the Plugin Hub's review does (`scripts/hub-token-count.py`).

**README pictures:** the ones in `docs/images/` come from one generator, `ReadmePictures` (test code), which draws with the plugin's own overlay and panel code. Run it again whenever the look changes; the same code gives the same files.
```
./gradlew shadowJar
java -Djava.awt.headless=true -cp build/libs/pvm-logs-unspecified-all.jar com.pvmlogs.ReadmePictures
```
On Windows (PowerShell needs the quotes):
```powershell
.\gradlew.bat shadowJar
java "-Djava.awt.headless=true" -cp build\libs\pvm-logs-unspecified-all.jar com.pvmlogs.ReadmePictures
```

`CLAUDE.md` covers how Claude sessions work on this repo. `docs/HANDOFF.md` records what is known about thrall damage and other damage that isn't the player's attack.

## Credits
- Arodab, for PvM Performance Tracker, which Luck vs Skill began as a fork of;
- Special thanks to Kinomoto and zLost for a ton of valuable feedback and ideas for the plugin;
- Portions of the combat math were ported from the LlemonDuck dps-calculator (BSD-2);
- Monster stats come from the [OSRS Wiki](https://oldschool.runescape.wiki)'s [DPS calculator](https://github.com/weirdgloop/osrs-dps-calc) and its contributors (downloaded at runtime, never bundled), and game facts from the Wiki;
- Chambers of Xeric scaling math taken from **GearScape**;
- Defence drain tracking follows RuneLite's Special Attack Counter and was checked against Better Party Defence (with OSParty) and Party Defence Tracker, all BSD-2; notices in `THIRD-PARTY.md`.

## Planned: features returning from the full version
These are in the full version, and may come back in a later update:
- **Kill history and personal bests:** every kill saved, with your bests and progress at each boss.
- **Skill grading:** how close you came to a perfect fight, graded against your own kills.
- **The in-fight overlay:** damage against expected, luck and the breakdown over the game while you fight.
- **CSV export** of your fights.
- **Thrall and other damage kept apart from yours:** your XP drops show which splats were yours, so a thrall's, recoil's and vengeance's splats themselves stay out of your damage and luck.
