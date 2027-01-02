# Changelog

## 1.2.0
- **A row for your thrall.** With a thrall out, its damage has a row of its own, so a weapon's row is the weapon alone.
- **Colours on the Damage card:** your thrall, burn, poison and venom each have a colour of their own. They are always under your weapons, by damage. Burn, poison and venom rows show the game's own hitsplat.
- **Weapon rows open.** Click a weapon in the Damage card and its row opens with its attacks and luck, and its hit rate, average hit, damage and biggest hit beside what was expected. Click it again to close it.
- **Luck from your first attack.** It no longer waits for five, so it swings widely over the first few hits.
- **The DPS meter updates as your hit lands,** for you and your party. It could be an attack behind.
- **Party members' figures show as they arrive,** on the meter and in the side panel; in the side panel they could wait for your next hit. A member still on 1.1.1 sends theirs only every 3 seconds.
- **Edges:** the side panel's cards and bars have a thin border and a little shading.
- **Show spec,** a new setting, hides the Spec section of the DPS overlay when you turn it off.
- **Show boss title,** a new setting: turn it off to hide the boss's name, hitpoints and clock on the DPS meter, for a smaller table.
- **The DPS meter's rows are yours to limit:** **Most rows,** a new setting, shows the top so many by DPS with yours always among them; or hold Alt and drag the meter's top or bottom edge. At 190 pixels high or more it shows everyone.
- **Click a party member** in the side panel's table to see their weapons in the Damage card. Click them again, or your own row, for yours.
- **Kalphite Queen:** her second form's hitpoints are counted afresh, so its expected damage and the kill's luck are right. They read far too lucky.
- **Corporeal Beast:** leaving her cave to restore your special attack and coming back is one fight now, however many trips a kill takes, and the hitpoints she heals while you're out are counted. Each trip was a fight of its own, and some read far too lucky. Not seen in a client yet.
- **Save log** is under the Damage card, with a link for feedback. Its hover says that no names or personal information are saved.
- **Three hovers are gone:** the ones on Damage, luck and DPS.
- **Zulrah:** a hit on her is capped at 50 as the game does it (one over 50 becomes 45 to 50), and the hitpoints she regains through the fight are counted. Big hits were expected a little too high, and a kill's last hits too low.
- **Two faults fixed:** a party member's special attack is now handled on the game's own thread, and a monster leaving the scene mid-attack no longer stops the plugin's work for that tick.

## 1.1.1
- **The DPS meter keeps the place you gave it** after a restart. It was lost at every start of the client for anyone who also runs Customizable XP Drops, whose overlay shared an internal name with it. Place it once more after this update.
- **The Nightmare and Phosani's Nightmare.** These changes haven't been seen in a client yet:
  - The Nightmare's next kill no longer has the last one's figures added to it.
  - Damage to the totems counts.
  - Nothing is expected of a hit on her while the totems are up, so luck no longer reads low there.
  - A hit on a parasite at Phosani's Nightmare no longer ends her fight.
- **Akkha:** a melee hit for 0 while he can't be hurt, with a shadow up, expects nothing, as a ranged or magic attack already did.
- **Ocellus's last phase** (from a quarter of his hitpoints down) uses his lower ranged and magic defences, as the OSRS Wiki and its DPS calculator give them. Ranged and magic attacks there were expected to miss too often, so luck read too high. This is worked out from the wiki and not yet checked against a real kill.
- **Bork and Ocellus:** the side panel's warning says which parts of those fights aren't counted yet.
- **The README** says how the plugin is made.

## 1.1.0
**The DPS meter**
- **On the screen in every boss fight,** alone or in a RuneLite party, from your first attack to ten seconds after the fight: damage, DPS, expected DPS and how far ahead of or behind expected (+/-), most DPS first. In a party, each member in the fight has a row; alone, the row carries your own name. **Show DPS meter** turns it off.
- **Leave a boss alive** outside a raid and the meter goes after ten seconds. Come back and it returns, with the fight's figures, at your first attack.
- **Keep DPS meter up** (off by default) leaves the last fight's table up until your next fight's first attack.
- **The boss** is in its title: name, hitpoints with the share left and a health bar, and the fight's clock.
- **The bars** are on one scale, with a mark where expected is: lighter past it, with a faint stretch up to it when you're behind. The background follows RuneLite's **Overlay color**.
- **Put it where you like.** In the lower half of the screen it grows upward, so its bottom edge stays put. Hold Alt and drag an edge to change its width.
- **In a party the side panel has the same table** under the kill card, and it stays there after the fight. It takes the place of the panel's Party section, with its ranking, luck marks and hovers.

**The side panel and settings**
- **One switch:** boss · adds · all on the kill card sets what the card, the DPS meter and the damage rows cover, so their numbers always count the same hits. On the boss or on the adds, the card's clock is the time spent on that side, as the meter's is. It opens on the boss.
- **Simpler:** luck sits beside the clock, sections no longer fold, the text is one size and font, and the panel always updates during fights. **Larger text**, **Smooth font** and **Update during fights** are gone.
- **Settings:** the switches for the DPS overlay, the DPS meter and party sharing are at the top.
- **Weapon rows:** weapons of the same style get different shades. A row no longer has a hover; its DPS is on the row.
- **After a raid** the panel keeps the last room you fought on show. It used to fall back to the room before it.

**Parties**
- **Who is in your fight:** a party member at their own copy of the same boss (each at your own Doom of Mokhaiotl, say) no longer counts as fighting beside you.
- **Openers:** a party member's opening dragon warhammer or Bandos godsword special now counts even when it lands before your own first hit.
- **Arrows and spells:** another player's shot from your tile just after you switch from a melee weapon is no longer counted as yours.
- A member on an older version shows whole-kill numbers marked `~` until they update.

**Luck and DPS**
- **Luck under 1%** reads to a tenth of a percent, down to top or bottom 0.1%.
- **DPS on the boss:** time spent on a boss's boulders, swarms and other small adds no longer lowers your DPS on the boss.
- **The Wardens:** the skull mechanic's damage no longer shows as another player's in the duo and trio raids tested, and phase 2 no longer reads as terrible luck on every kill.
- **Not random:** a fight whose hits can't miss and barely vary now reads "not random" in place of a luck percentage, and has no +/- on the meter.
- **The Eye of Ayak:** its special is counted when it is thrown, so it is no longer skipped when your next cast splashes, and a miss is counted too.
- **Spells:** a spell cast in the middle of a fight that isn't an attack (High Level Alchemy, a teleport) is no longer counted as a missed attack.

## 1.0.3
- **The Moons of Peril:** the Blue, Blood and Eclipse Moons now each get a kill card, luck and a party row, their enraged phase included.
- **Parties:** a party member's dragon warhammer or Bandos godsword special now lowers the boss's Defence in your numbers even when they don't run the Special Attack Counter plugin.
- **The Fractured Archive:** the Smorks, Dreadnoth the Jellied and the Dagon'hai Elder now open a fight.

## 1.0.2
- **Parties:** another member's arrows are no longer counted as your attacks, which made your expected damage read too high (seen at the Wardens).
- **Tombs of Amascut:** a boss you fight after a raid is no longer filed under the raid.
- **The party table:** the column names no longer look like buttons; the switch above them ranks the rows.
- **Hovers:** hovering your luck, a weapon row or a party member says what the number covers.
- **Save debug log:** the chat message names the folder the log was saved in.

## 1.0.1
- **The Doom of Mokhaiotl:** an attack at her shield with a demonbane weapon, or at her burrowed form, can't miss, so luck there no longer reads high. The DPS overlay shows it too.
- **Vorkath:** a hit landing during his acid special does half damage, so luck there no longer reads low.
- **Settings:** "Keep last fight up (s)" and "DPS overlay simplifies after (s)" are one setting, **DPS overlay idle after (s)** (60 by default). With Always show DPS overlay on it works as before. Off, the overlay hides this long after the fight ends, as Keep last fight up did; a value you had set there isn't carried over. Every setting's description is shorter, on up to three lines.
- The README's page is redesigned.

## 1.0: the first release
Luck vs Skill is its own Plugin Hub entry. It began as a fork of Arodab's PvM Performance Tracker (version 0.2 there); its settings are its own, and it leaves that plugin's alone, so the two can be installed side by side.

**The DPS overlay**
- Your weapon's DPS, max hit and accuracy against the monster it names, and its special's max hit, accuracy and expected damage, worked out the way the OSRS Wiki's DPS calculator does: gear and set effects, the slayer helmet on task, golembane weapons, flat armour, bolt procs, boosts and prayers. The max hit shown leaves out a bolt's special effect.
- It follows the fight: the Defence your and your party's specials drain, within each boss's floors and caps and as it comes back; the form or phase a boss is in; Chambers of Xeric and Tombs of Amascut scaling by party size and raid level.
- It works against any monster, and stays up outside fights by default (Always show DPS overlay).

**Party DPS**
- In a RuneLite party, a row for each member in the fight: damage (DPS while it runs), expected damage and luck. Rank by any of the three; by expected, luck is taken out.
- Members who don't run the plugin are listed, with the damage nobody shared as others.
- On by default, through RuneLite's own party service only; turn off "Share with my RuneLite party" to send nothing.

**Luck for every kill**
- A card in the side panel: the kill's time, your luck as top N%, average or bottom N% of how the same attacks could have rolled, with the seconds it saved or cost, and your DPS against expected.
- Damage by weapon, spell and special, each with its DPS against expected; at a boss with adds, the boss, its adds or both.
- The card updates as your hits land.

**What's counted**
- Fights open for bosses only. A boss with parts, phases or adds is one kill; weak adds are swatted in passing. Zalcano, a skilling boss, isn't scored.
- A thrall's, recoil's, vengeance's and a cannon's damage count as yours.
- Boss stats from the DPS calculator's data, the right version picked from the health bar, and the bosses' own mechanics where they change your damage (the Leviathan, the Sire, the Royal Titans, Yama, the Wardens, the Alchemical Hydra's shield and others).
- A draining special that misses isn't counted as bad luck: luck covers the damage dice only.

**Under the hood**
- Nothing is saved but the downloaded monster stats and, when you ask for one, a debug log, in `~/.runelite/plugin-data/luck-vs-skill/`, through RuneLite's file API.
- A debug log names the release it came from.
