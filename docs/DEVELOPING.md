# Developing Luck vs Skill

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
5. **Capture a debug log:** turn on **Debug logging** in the plugin's settings, and everything from then on goes to a file. Or press **Save log** under the Damage card in the side panel, or **Save debug log** on a boss-data warning, for the last few thousand lines.
6. **Find the files** in `%USERPROFILE%\.runelite\plugin-data\luck-vs-skill\`: `pvm-debug-recent-*.log` (the button) and `pvm-debug-*.log` (the setting).

**Party echo (testing the party meter alone):** set `LUCKVSSKILL_PARTY_ECHO=true` before `run` (PowerShell: `$env:LUCKVSSKILL_PARTY_ECHO="true"`) to see your own figures back as "You (echo)". Off by default, since in a real party it shows your damage twice.

**Side by side with the full edition:** the full plugin is on the `master` branch. It also has kill history and personal bests, Skill grading, the in-fight overlay and CSV export.
- **Run both:** `.\gradlew.bat runOracle` (or `./gradlew runOracle`) starts the dev client with this edition and the full one loaded together, so both see the same fights. Run `git fetch` first; `-PoracleRef=<branch or commit>` loads another one.
- **The full one** shows as **Luck vs Skill (master)**, with its own settings and its own folder, `plugin-data\luck-vs-skill-oracle\`.
- **Compare:** turn on **Debug logging** in both plugins' settings, play, then compare the two logs:
  ```
  python scripts/oracle_compare.py "%USERPROFILE%\.runelite\plugin-data\luck-vs-skill" "%USERPROFILE%\.runelite\plugin-data\luck-vs-skill-oracle"
  ```
  It pairs the fights and flags any whose expected damage is more than 2% apart or whose luck percentile is more than 5 points apart (a folder means its newest `pvm-debug-*.log`).

**Tests:** `.\gradlew.bat test` on Windows, or `./gradlew test` on Linux and macOS (JDK 11 or newer). CI runs them on every push and pull request, and counts the plugin's size the way the Plugin Hub's review does (`scripts/hub-token-count.py`).

**README pictures,** in `docs/images/`:
- **The side panel** (`sidebar-kill.png`, `sidebar-party-member.png`): screenshots from Eric's client, cropped to the panel, with the party member's name replaced by "Partner". Take them again when the panel's look changes.
- **The DPS meter** (`recorded-dps-meter.webp`): cut from a recording of a kill.
- **The DPS overlay** (`overlay-loadout.png`): drawn by `ReadmePictures` (test code) with the plugin's own overlay code. Run it again whenever the look changes; the same code gives the same file.

```
./gradlew shadowJar
java -Djava.awt.headless=true -cp build/libs/pvm-logs-unspecified-all.jar com.pvmlogs.ReadmePictures
```
On Windows (PowerShell needs the quotes):
```powershell
.\gradlew.bat shadowJar
java "-Djava.awt.headless=true" -cp build\libs\pvm-logs-unspecified-all.jar com.pvmlogs.ReadmePictures
```

[`CLAUDE.md`](../CLAUDE.md) covers how Claude sessions work on this repo. [`HANDOFF.md`](HANDOFF.md) records what is known about thrall damage and other damage that isn't the player's attack.

[Back to the README](../README.md)
