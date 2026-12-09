#!/usr/bin/env python3
"""T-250: the side-by-side check. Compares the slim edition's debug log with the full edition's from the same session.

Run both editions in one dev client (`gradlew runOracle`, see the README's "Developing"), with Debug logging on in both,
then give this script the two logs, slim's first:

    python3 scripts/oracle_compare.py <slim log or folder> <full log or folder> [--apart "Name,Name"]

A folder means its newest `pvm-debug-*.log`. Both plugins see the same client ticks, so a fight is paired by its npc id
and its `fight START` tick (within 2 ticks), in order. For each pair it compares the `LUCK` line: actual (A), expected
(E) and the percentile. It flags a fight whose expected differs by more than 2% or whose percentile differs by more than
5 points; a different actual is flagged too, since the XP check and the attribution are meant to match exactly. The
`expected vs` lines (the DPS box's figures, logged when the target or its Defence changes) are paired by tick and npc,
and an average hit more than 2% apart is flagged.

Fights only the full edition logged (non-boss monsters: edition D opens no fight for them) are listed apart, by name.
When the full edition averaged a fight's expected over the player's draining specials (its `SPEC LUCK` line's "as
made" and "averaged" differ), the slim edition's expected is compared with the "as made" figure and the percentile isn't
compared: edition D dropped that averaging on purpose (T-254). Such fights are listed apart as explained, not flagged.
`--apart` names bosses whose rules edition D drops on purpose: their fights are reported, but not counted as failures.
Exit status 0 when nothing is flagged, 1 when something is, 2 when a log can't be read.

Nothing is read but the two files; nothing is written.
"""

import argparse
import glob
import os
import re
import sys
from dataclasses import dataclass, field

EXPECTED_BAND = 0.02
LUCK_BAND = 5.0
TICK_SLACK = 2
LOOKAHEAD = 50

TICK = re.compile(r"^\[(-?\d+)\] (.*)$")
START = re.compile(r"^fight START (.*) \(npc (-?\d+), index (-?\d+), maxHp (-?\d+)\)")
END = re.compile(r"^fight END (.*) \(npc (-?\d+)\) (.*?): attempts=")
LUCK = re.compile(
    r"^LUCK (.*) \(npc (-?\d+)\)( \(unscored\))?: A (-?\d+), E (-?[\d.]+), sd (\S+), z (\S+), percentile ([\d.]+%|unknown)")
EXPECTED_VS = re.compile(r"^expected vs (.*?) \(npc (-?\d+)[,)].*?, acc (-?[\d.]+), avg (-?[\d.]+)")
SPEC_LUCK = re.compile(r"^SPEC LUCK (.*?): \d+ attacks, .*?; expected (-?[\d.]+) as made, (-?[\d.]+) averaged")
KILL_WORDS = ("died", "loot", "beaten", "kill")


@dataclass
class ExpectedLine:
    tick: int
    npc: int
    name: str
    acc: float
    avg: float


@dataclass
class FightRecord:
    name: str
    npc: int
    start: int
    end: int = None
    reason: str = ""
    actual: int = None
    expected: float = None
    percentile: float = None
    scored: bool = True
    order: int = 0
    as_made: float = None

    def specs_averaged(self):
        """True when the full edition's expected was averaged over draining specials (dropped in edition D, T-254)."""
        return self.as_made is not None and self.expected is not None and abs(self.as_made - self.expected) >= 0.05

    def is_kill(self):
        return any(w in self.reason for w in KILL_WORDS)


@dataclass
class Log:
    path: str
    build: str = "unknown"
    fights: list = field(default_factory=list)
    expected: list = field(default_factory=list)


def newest_log(folder):
    logs = [p for p in glob.glob(os.path.join(folder, "pvm-debug-*.log"))]
    if not logs:
        raise FileNotFoundError("no pvm-debug-*.log in " + folder)
    return max(logs, key=os.path.getmtime)


def parse(lines, path="(lines)"):
    """The fights, their LUCK figures and the expected vs lines of one debug log."""
    log = Log(path)
    open_fights = {}
    for i, raw in enumerate(lines):
        line = raw.rstrip("\n")
        if i < 3 and log.build == "unknown":
            m = re.search(r"\b(build [0-9a-f]{7}[^)]*\)|release \S+)", line)
            if m:
                log.build = m.group(1)
        m = TICK.match(line)
        if not m:
            continue
        tick, text = int(m.group(1)), m.group(2)
        s = START.match(text)
        if s:
            fight = FightRecord(s.group(1), int(s.group(2)), tick, order=len(log.fights))
            log.fights.append(fight)
            open_fights[fight.npc] = fight
            continue
        e = END.match(text)
        if e:
            fight = open_fights.pop(int(e.group(2)), None)
            if fight is not None:
                fight.end, fight.reason = tick, e.group(3)
            continue
        k = LUCK.match(text)
        if k:
            npc = int(k.group(2))
            for fight in reversed(log.fights):
                if fight.npc == npc and fight.end is not None and fight.actual is None:
                    fight.actual = int(k.group(4))
                    fight.expected = float(k.group(5))
                    pct = k.group(8)
                    fight.percentile = None if pct == "unknown" else float(pct.rstrip("%"))
                    fight.scored = k.group(3) is None
                    break
            continue
        sl = SPEC_LUCK.match(text)
        if sl:
            for fight in reversed(log.fights):
                if fight.name == sl.group(1) and fight.actual is not None and fight.as_made is None:
                    fight.as_made = float(sl.group(2))
                    break
            continue
        x = EXPECTED_VS.match(text)
        if x:
            log.expected.append(ExpectedLine(tick, int(x.group(2)), x.group(1), float(x.group(3)), float(x.group(4))))
    return log


def read(path):
    if os.path.isdir(path):
        path = newest_log(path)
    with open(path, encoding="utf-8", errors="replace") as f:
        return parse(f.readlines(), path)


def pair_fights(slim, full):
    """Pairs in order: each full-edition fight with the next slim fight on the same npc that started within 2 ticks."""
    pairs, full_only = [], []
    j = 0
    used = set()
    for f in full:
        found = None
        for k in range(j, min(len(slim), j + LOOKAHEAD)):
            s = slim[k]
            if k not in used and s.npc == f.npc and abs(s.start - f.start) <= TICK_SLACK:
                found = k
                break
        if found is None:
            full_only.append(f)
        else:
            used.add(found)
            pairs.append((slim[found], f))
            j = found + 1
    slim_only = [s for k, s in enumerate(slim) if k not in used]
    return pairs, full_only, slim_only


def relative(a, b):
    if a is None or b is None:
        return None
    if a == b:
        return 0.0
    return abs(a - b) / max(abs(b), 1e-9)


def judge(slim, full, expected_band=EXPECTED_BAND, luck_band=LUCK_BAND):
    """What's beyond the bands for one pair, as short reasons; empty when it matches."""
    why = []
    if (slim.actual is None) != (full.actual is None):
        why.append("LUCK line in one log only")
        return why
    if slim.actual is None:
        return why
    if slim.actual != full.actual:
        why.append("actual %d vs %d" % (slim.actual, full.actual))
    averaged = full.specs_averaged()
    target = full.as_made if averaged else full.expected
    d = relative(slim.expected, target)
    if d is not None and d > expected_band:
        why.append("expected %.1f vs %.1f%s (%.1f%%)" % (slim.expected, target, " as made" if averaged else "", 100 * d))
    if averaged:
        return why
    if (slim.percentile is None) != (full.percentile is None):
        why.append("percentile %s vs %s" % (fmt_pct(slim.percentile), fmt_pct(full.percentile)))
    elif slim.percentile is not None and abs(slim.percentile - full.percentile) > luck_band:
        why.append("percentile %s vs %s" % (fmt_pct(slim.percentile), fmt_pct(full.percentile)))
    return why


def fmt_pct(p):
    return "unknown" if p is None else "%.1f%%" % p


def pair_expected(slim, full, band=EXPECTED_BAND):
    """The expected vs lines paired by tick and npc: (paired, flagged as (slim, full, reason), unpaired counts)."""
    index = {}
    for line in slim:
        index.setdefault((line.tick, line.npc), []).append(line)
    paired, flagged, full_alone = 0, [], 0
    for line in full:
        same = index.get((line.tick, line.npc))
        if not same:
            full_alone += 1
            continue
        other = same.pop(0)
        paired += 1
        d = relative(other.avg, line.avg)
        if d is not None and d > band:
            flagged.append((other, line, "avg %.2f vs %.2f (%.1f%%), acc %.3f vs %.3f"
                            % (other.avg, line.avg, 100 * d, other.acc, line.acc)))
    slim_alone = sum(len(v) for v in index.values())
    return paired, flagged, full_alone, slim_alone


def report(slim, full, apart=(), out=None):
    """Writes the report; returns how many fights and lines were flagged (apart ones not counted)."""
    out = sys.stdout if out is None else out
    apart = {a.strip().lower() for a in apart if a.strip()}
    pairs, full_only, slim_only = pair_fights(slim.fights, full.fights)
    p = lambda *a: print(*a, file=out)
    p("Side-by-side check (T-250)")
    p("  slim: %s (%s)" % (slim.path, slim.build))
    p("  full: %s (%s)" % (full.path, full.build))
    p("  bands: expected within %.0f%%, percentile within %.0f points, actual equal" % (100 * EXPECTED_BAND, LUCK_BAND))
    flagged, apart_rows, ok, explained = [], [], [], []
    for s, f in pairs:
        why = judge(s, f)
        row = (s, f, why)
        if f.name.lower() in apart:
            apart_rows.append(row)
        elif why:
            flagged.append(row)
        elif f.specs_averaged():
            explained.append((s, f, ["full averaged over your specials: %.1f as made" % f.as_made]))
        else:
            ok.append(row)
    kills = sum(1 for s, f in pairs if f.is_kill())
    p("")
    p("%d fights paired (%d kills): %d match, %d explained, %d flagged, %d apart"
      % (len(pairs), kills, len(ok), len(explained), len(flagged), len(apart_rows)))

    def table(title, rows):
        if not rows:
            return
        p("")
        p(title)
        for s, f, why in rows:
            p("  [%d] %s (npc %d) %s: A %s/%s, E %s/%s, pct %s/%s%s" % (
                f.start, f.name, f.npc, "kill" if f.is_kill() else (f.reason or "open"),
                s.actual, f.actual, s.expected, f.expected, fmt_pct(s.percentile), fmt_pct(f.percentile),
                (" <- " + "; ".join(why)) if why else ""))

    table("FLAGGED (slim/full):", flagged)
    table("Apart (--apart, rules edition D drops on purpose):", apart_rows)
    table("Explained (the full edition averages expected over your draining specials; edition D doesn't, T-254; "
          "expected compared as made, percentile not compared):", explained)
    table("Matching (slim/full):", ok)

    if full_only:
        p("")
        p("Only in the full edition (edition D opens no fight for non-boss monsters):")
        names = {}
        for f in full_only:
            names[f.name] = names.get(f.name, 0) + 1
        for name, n in sorted(names.items(), key=lambda kv: -kv[1]):
            p("  %s x%d" % (name, n))
    slim_flagged = [s for s in slim_only if s.name.lower() not in apart]
    if slim_only:
        p("")
        p("FLAGGED: only in the slim edition (the full edition opened no fight here):")
        for s in slim_only:
            p("  [%d] %s (npc %d)" % (s.start, s.name, s.npc))

    paired, x_flagged, full_alone, slim_alone = pair_expected(slim.expected, full.expected)
    x_counted = [x for x in x_flagged if x[1].name.lower() not in apart]
    p("")
    p("expected vs lines: %d paired, %d flagged; %d only in the full log, %d only in the slim log"
      % (paired, len(x_counted), full_alone, slim_alone))
    for s, f, why in x_flagged:
        p("  [%d] %s (npc %d): %s%s" % (f.tick, f.name, f.npc, why,
                                      "  (apart)" if f.name.lower() in apart else ""))
    total = len(flagged) + len(slim_flagged) + len(x_counted)
    p("")
    p("Result: " + ("all within the bands" if total == 0 else "%d flagged" % total))
    return total


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("slim", help="the slim edition's debug log, or its data folder")
    ap.add_argument("full", help="the full edition's debug log, or its data folder (luck-vs-skill-oracle)")
    ap.add_argument("--apart", default="", help="comma-separated boss names reported apart, not counted")
    args = ap.parse_args(argv)
    try:
        slim, full = read(args.slim), read(args.full)
    except (OSError, FileNotFoundError) as e:
        print("oracle_compare: %s" % e, file=sys.stderr)
        return 2
    return 1 if report(slim, full, args.apart.split(",")) else 0


if __name__ == "__main__":
    sys.exit(main())
