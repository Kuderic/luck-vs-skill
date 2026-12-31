# Settings

Every setting of Luck vs Skill, in the order RuneLite's settings panel shows them.

| Section | Setting | Default | What it does |
|---|---|---|---|
| At the top | Show DPS overlay | on | The box itself. Drag it anywhere. |
| | Show DPS meter | on | A table of your damage, DPS and expected DPS at a boss, and how far ahead of or behind expected you are, with the boss's health, from your first attack to ten seconds after the fight, or after you leave the boss outside a raid; coming back, it returns with your first attack. In a RuneLite party, a row for each member in the fight too, `~` marking one who isn't sharing: theirs is estimated. Drag it anywhere; in the lower half of the screen it grows upward, so its bottom edge stays put. Hold Alt and drag its left or right edge to change its width, or its top or bottom edge to change how many rows it shows: under 190 pixels high it shows the rows that fit, the top by DPS with your own always among them; at 190 or more it shows everyone. The bars are on one scale, and the mark on a row is its expected DPS. The background is RuneLite's own **Overlay color** setting. In a party the side panel has the same table under the kill card, with this on or off. |
| | Keep DPS meter up | off | On: between fights the meter stays, with the last fight's table as it ended, until your next fight's first attack. Before any fight it shows your row with no figures, so you can drag it into place. |
| | Show boss title | on | The boss's name, hitpoints and clock above the DPS meter's rows. Off: the meter starts at its column names, so it is shorter, and at a long boss name narrower too, unless you've set its width. |
| | Most rows | 0 | The most rows the DPS meter shows: the top by DPS, your own always among them. 0 shows everyone. If you've also dragged its height, the lower of the two counts. The side panel's table always has everyone. |
| | Share with my RuneLite party | on | Send your own figures to your RuneLite party ([what's sent](PRIVACY.md)). |
| DPS overlay | Always show | on | Keep it up outside fights, against the last monster you fought. |
| | Idle after (s) | 60 | With Always show on: this long after your last attack the box shows only your attack, max hit and spec. Off: the box hides this long after the fight ends. 0: never. |
| | Bosses only | off | On: the box shows only while fighting a boss, or anything in a boss's room. Off: it also works against any monster you hit, though a drain on an ordinary monster isn't followed. Always show (on) keeps the box up either way. |
| | Show spec | on | The box's **Spec** section: your weapon's special attack, with its max hit, and in a fight its accuracy and expected damage. Off: the box leaves it out, in a fight and idle. The side panel still has your specials. |
| Data & debugging | Debug logging | off | Write everything the plugin sees to a file, for chasing a problem. |


[Back to the README](../README.md)
