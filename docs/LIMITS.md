# Known limits

What Luck vs Skill gets wrong or doesn't cover, and what it was checked against.

- **Thralls:** a thrall's damage has a row of its own, but the fight's damage, DPS and luck still include it, with its expected damage added (about right solo; a little high when a party member's thrall is out too). It is told from yours by its size: with a thrall out, a hit of 1 to 3 is the thrall's unless your experience shows it was yours. So a few small hits of yours can count as your thrall's, and a recoil's or vengeance's can too.
- **Recoil, vengeance and cannons:** their damage still counts as yours.
- **Drained Defence:**
  - a warhammer or Bandos godsword special by a player outside your RuneLite party is seen from their animation and their splat on the boss; other specials (the elder maul, the arclight and the rest) only from party members;
  - a party member's specials are seen only when their client sends them: RuneLite's Special Attack Counter or Better Party Defence must be on for them;
  - a draining special that misses isn't counted as bad luck: luck covers the damage dice only.
- **Checked against real kills:** the expected-damage engine was checked against debug logs, each kill's damage reconciled with the boss's hitpoints, at these bosses:
  - Vardorvis, the Abyssal Sire, the Leviathan, Araxxor, Cerberus, Venenatis, Yama (duo), Hespori, the Great Olm (Chambers of Xeric, solo), the Alchemical Hydra, the Barrows brothers, Sarachnis, the Moons of Peril, Brutus;
  - and in the Tombs of Amascut, Kephri, Ba-Ba, Zebak and the Wardens.

  Vorkath, the Royal Titans, the Hueycoatl, Doom of Mokhaiotl, Akkha, the Kalphite Queen and the Corporeal Beast were fixed from logs and wait for a check. Every other boss comes from the OSRS Wiki and the DPS calculator, not yet from logs.
- **In the Tombs of Amascut,** the party size is read from the raid's party slots, which was checked on one duo raid; a boss's hitpoints also come from its health bar.
- **The Corporeal Beast, over many trips out of her cave:** in her private cave each return is expected to start a new fight (not seen in a client yet). In the shared one, if another team kills her while you're out and you're back within ten minutes, their kill can be joined to yours.
- **Not modelled:**
  - the Awakened Desert Treasure II mechanics beyond their stats;
  - Umbra's and Glacies' Vows (Leagues only) and Defence-lowering spells;
  - burn from burning claws in *expected* damage;
  - the attack a Soulflame horn's Entice makes certain: it's scored at its ordinary chance, so when it lands your luck reads a little high;
  - the Theatre of Blood hasn't been checked; shields and poise there (Verzik's first phase) may count as damage.
- **Guessed, where no source says:** what counts as behind the Leviathan for a back shot, and how its 33% reduction rounds; how fast drained Defence comes back (mostly from a wiki user's measurements).

Found something wrong? [Open an issue](https://github.com/Kuderic/luck-vs-skill/issues/new/choose): the bug form says how to attach a debug log.

[Back to the README](../README.md)
