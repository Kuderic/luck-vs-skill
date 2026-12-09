#!/usr/bin/env python3
"""Tests for oracle_compare.py (T-250), with small logs written in the plugin's line formats.

Run: python3 scripts/test_oracle_compare.py
"""

import importlib.util
import io
import os
import tempfile
import unittest

_HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location("oracle_compare", os.path.join(_HERE, "oracle_compare.py"))
oc = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(oc)


def fight(tick, name, npc, a, e, pct, end=None, reason="target died", unscored=False, expected=None):
    """One fight's lines as the plugin logs them: START, an optional expected vs line, END and LUCK."""
    end = tick + 100 if end is None else end
    lines = ["[%d] fight START %s (npc %d, index 123, maxHp 700) group=null room=%s raid=null world=330"
             % (tick, name, npc, name)]
    if expected is not None:
        acc, avg = expected
        lines.append("[%d] expected vs %s (npc %d, '' def 200, 700 hp left (counted)): ranged, prayer rigour, max 50, "
                     "acc %.3f, avg %.2f (capped at the hp left), gear's dps 7.10" % (tick, name, npc, acc, avg))
    lines.append("[%d] fight END %s (npc %d) %s: attempts=40 made=40 damage=%d thrallDamage=0 cannonDamage=0 hits=30 "
                 "ticksLost=0 combatTicks=100 expDamage=%.1f" % (end, name, npc, reason, a, e))
    lines.append("[%d] LUCK %s (npc %d)%s: A %d, E %.1f, sd 80.0, z +0.10, percentile %s"
                 % (end, name, npc, " (unscored)" if unscored else "", a, e,
                    "unknown" if pct is None else "%.1f%%" % pct))
    return lines


def log(build, *fights):
    lines = ["[0] debug logging to file on, %s" % build]
    for f in fights:
        lines.extend(f)
    return lines


SLIM_BUILD = "build abc1234 (slim, clean, committed 2026-12-09 01:00, built 2026-12-09 02:00)"
FULL_BUILD = "build def5678 (origin/master, clean, committed 2026-12-08 17:47, built 2026-12-09 02:00)"


def run(slim_lines, full_lines, apart=()):
    out = io.StringIO()
    flagged = oc.report(oc.parse(slim_lines, "slim.log"), oc.parse(full_lines, "full.log"), apart, out)
    return flagged, out.getvalue()


class ParseTest(unittest.TestCase):
    def test_a_fight_gets_its_luck_figures_and_the_build(self):
        parsed = oc.parse(log(SLIM_BUILD, fight(100, "Vardorvis", 12223, 700, 690.5, 61.2, expected=(0.612, 9.4))))
        self.assertIn("build abc1234 (slim, clean", parsed.build)
        self.assertEqual(1, len(parsed.fights))
        f = parsed.fights[0]
        self.assertEqual(("Vardorvis", 12223, 100, 200), (f.name, f.npc, f.start, f.end))
        self.assertEqual((700, 690.5, 61.2, True), (f.actual, f.expected, f.percentile, f.scored))
        self.assertTrue(f.is_kill())
        self.assertEqual(1, len(parsed.expected))
        self.assertEqual((100, 12223, 0.612, 9.4), (parsed.expected[0].tick, parsed.expected[0].npc,
                                                    parsed.expected[0].acc, parsed.expected[0].avg))

    def test_unknown_percentile_and_unscored(self):
        f = oc.parse(log(SLIM_BUILD, fight(5, "Zalcano", 9049, 10, 0.0, None, unscored=True))).fights[0]
        self.assertIsNone(f.percentile)
        self.assertFalse(f.scored)

    def test_an_older_expected_vs_line_still_reads(self):
        old = ["[46] expected vs Abyssal Sire (npc 5886, 'Phase 1' def 250, 425 hp left (counted)): max 36, acc 0.572, "
               "avg 10.30, dps 4.29"]
        x = oc.parse(old).expected
        self.assertEqual(1, len(x))
        self.assertEqual((0.572, 10.30), (x[0].acc, x[0].avg))

    def test_a_folder_means_its_newest_stream_log(self):
        with tempfile.TemporaryDirectory() as d:
            for i, name in enumerate(["pvm-debug-20261209-010000.log", "pvm-debug-20261209-020000.log"]):
                path = os.path.join(d, name)
                with open(path, "w", encoding="utf-8") as f:
                    f.write("\n".join(log("build %07d (x)" % i)) + "\n")
                os.utime(path, (1000 + i, 1000 + i))
            self.assertTrue(oc.read(d).path.endswith("020000.log"))


class CompareTest(unittest.TestCase):
    def test_the_same_figures_match(self):
        f = fight(100, "Vardorvis", 12223, 700, 690.5, 61.2, expected=(0.612, 9.4))
        flagged, text = run(log(SLIM_BUILD, f), log(FULL_BUILD, f))
        self.assertEqual(0, flagged, text)
        self.assertIn("1 fights paired (1 kills): 1 match, 0 explained, 0 flagged", text)
        self.assertIn("expected vs lines: 1 paired, 0 flagged", text)
        self.assertIn("all within the bands", text)
        self.assertIn("build def5678", text)

    def test_within_the_bands_is_a_match(self):
        # Expected 1.9% apart, percentile 4.9 points apart.
        slim = log(SLIM_BUILD, fight(100, "Vardorvis", 12223, 700, 1019.0, 55.0))
        full = log(FULL_BUILD, fight(101, "Vardorvis", 12223, 700, 1000.0, 50.1))
        self.assertEqual(0, run(slim, full)[0])

    def test_expected_beyond_two_percent_is_flagged(self):
        slim = log(SLIM_BUILD, fight(100, "Vardorvis", 12223, 700, 1021.0, 50.0))
        full = log(FULL_BUILD, fight(100, "Vardorvis", 12223, 700, 1000.0, 50.0))
        flagged, text = run(slim, full)
        self.assertEqual(1, flagged, text)
        self.assertIn("expected 1021.0 vs 1000.0 (2.1%)", text)

    def test_luck_beyond_five_points_is_flagged(self):
        slim = log(SLIM_BUILD, fight(100, "Vardorvis", 12223, 700, 1000.0, 56.0))
        full = log(FULL_BUILD, fight(100, "Vardorvis", 12223, 700, 1000.0, 50.0))
        flagged, text = run(slim, full)
        self.assertEqual(1, flagged, text)
        self.assertIn("percentile 56.0% vs 50.0%", text)

    def test_a_different_actual_is_flagged(self):
        slim = log(SLIM_BUILD, fight(100, "Vardorvis", 12223, 720, 1000.0, 50.0))
        full = log(FULL_BUILD, fight(100, "Vardorvis", 12223, 700, 1000.0, 50.0))
        flagged, text = run(slim, full)
        self.assertEqual(1, flagged, text)
        self.assertIn("actual 720 vs 700", text)

    def test_an_expected_vs_line_beyond_two_percent_is_flagged(self):
        slim = log(SLIM_BUILD, fight(100, "Vardorvis", 12223, 700, 1000.0, 50.0, expected=(0.60, 9.70)))
        full = log(FULL_BUILD, fight(100, "Vardorvis", 12223, 700, 1000.0, 50.0, expected=(0.60, 9.40)))
        flagged, text = run(slim, full)
        self.assertEqual(1, flagged, text)
        self.assertIn("avg 9.70 vs 9.40 (3.2%)", text)

    def test_non_boss_fights_only_in_the_full_log_are_listed_not_flagged(self):
        boss = fight(100, "Vardorvis", 12223, 700, 1000.0, 50.0)
        slim = log(SLIM_BUILD, boss)
        full = log(FULL_BUILD, fight(10, "Goblin", 3029, 5, 4.0, 60.0), boss, fight(400, "Goblin", 3029, 5, 4.0, 60.0))
        flagged, text = run(slim, full)
        self.assertEqual(0, flagged, text)
        self.assertIn("Only in the full edition", text)
        self.assertIn("Goblin x2", text)

    def test_a_fight_only_in_the_slim_log_is_flagged(self):
        flagged, text = run(log(SLIM_BUILD, fight(100, "Vardorvis", 12223, 700, 1000.0, 50.0)), log(FULL_BUILD))
        self.assertEqual(1, flagged, text)
        self.assertIn("only in the slim edition", text)

    def test_apart_bosses_are_reported_but_not_counted(self):
        slim = log(SLIM_BUILD, fight(100, "Cerberus", 5862, 700, 1100.0, 20.0))
        full = log(FULL_BUILD, fight(100, "Cerberus", 5862, 700, 1000.0, 50.0))
        flagged, text = run(slim, full, ["Cerberus"])
        self.assertEqual(0, flagged, text)
        self.assertIn("Apart", text)
        self.assertIn("0 flagged, 1 apart", text)

    def test_fights_pair_in_order_across_a_relog(self):
        # The client's tick count starts again after a relog: the second Vardorvis at tick 100 pairs with the second.
        a = fight(100, "Vardorvis", 12223, 700, 1000.0, 50.0)
        b = fight(100, "Vardorvis", 12223, 650, 990.0, 40.0)
        flagged, text = run(log(SLIM_BUILD, a, b), log(FULL_BUILD, a, b))
        self.assertEqual(0, flagged, text)
        self.assertIn("2 fights paired", text)

    def test_two_ticks_apart_still_pair_three_do_not(self):
        s = oc.parse(log(SLIM_BUILD, fight(102, "Vardorvis", 12223, 700, 1000.0, 50.0)))
        f = oc.parse(log(FULL_BUILD, fight(100, "Vardorvis", 12223, 700, 1000.0, 50.0)))
        self.assertEqual(1, len(oc.pair_fights(s.fights, f.fights)[0]))
        s = oc.parse(log(SLIM_BUILD, fight(103, "Vardorvis", 12223, 700, 1000.0, 50.0)))
        self.assertEqual(0, len(oc.pair_fights(s.fights, f.fights)[0]))


    def test_specials_averaged_by_the_full_edition_are_explained_not_flagged(self):
        slim = log(SLIM_BUILD, fight(100, "Yama", 14176, 461, 487.2, 38.6))
        full = log(FULL_BUILD, fight(100, "Yama", 14176, 461, 471.9, 45.4)
                   + ["[200] SPEC LUCK Yama: 22 attacks, 2 of them my draining specials, 3 states; expected 487.2 as "
                      "made, 471.9 averaged over the specials (spec luck +15.3, +1.7 s); drain value +44.8 as made"])
        flagged, text = run(slim, full)
        self.assertEqual(0, flagged, text)
        self.assertIn("0 match, 1 explained, 0 flagged", text)
        self.assertIn("487.2 as made", text)

    def test_specials_averaged_still_flag_an_expected_beyond_the_band_as_made(self):
        slim = log(SLIM_BUILD, fight(100, "Yama", 14176, 461, 500.0, 38.6))
        full = log(FULL_BUILD, fight(100, "Yama", 14176, 461, 471.9, 45.4)
                   + ["[200] SPEC LUCK Yama: 22 attacks, 2 of them my draining specials, 3 states; expected 487.2 as "
                      "made, 471.9 averaged over the specials (spec luck +15.3, +1.7 s)"])
        flagged, text = run(slim, full)
        self.assertEqual(1, flagged, text)
        self.assertIn("expected 500.0 vs 487.2 as made (2.6%)", text)

    def test_a_spec_luck_line_with_nothing_averaged_changes_nothing(self):
        slim = log(SLIM_BUILD, fight(100, "Yama", 14176, 461, 428.5, 56.0))
        full = log(FULL_BUILD, fight(100, "Yama", 14176, 461, 428.5, 50.0)
                   + ["[200] SPEC LUCK Yama: 20 attacks, 0 of them my draining specials, 1 states; expected 428.5 as "
                      "made, 428.5 averaged over the specials (spec luck -0.0, -0.0 s)"])
        flagged, text = run(slim, full)
        self.assertEqual(1, flagged, text)
        self.assertIn("percentile 56.0% vs 50.0%", text)

class MainTest(unittest.TestCase):
    def test_exit_status(self):
        with tempfile.TemporaryDirectory() as d:
            same = os.path.join(d, "a.log")
            other = os.path.join(d, "b.log")
            with open(same, "w", encoding="utf-8") as f:
                f.write("\n".join(log(SLIM_BUILD, fight(100, "Vardorvis", 12223, 700, 1000.0, 50.0))) + "\n")
            with open(other, "w", encoding="utf-8") as f:
                f.write("\n".join(log(FULL_BUILD, fight(100, "Vardorvis", 12223, 700, 1000.0, 70.0))) + "\n")
            with open(os.devnull, "w") as quiet:
                import contextlib
                with contextlib.redirect_stdout(quiet):
                    self.assertEqual(0, oc.main([same, same]))
                    self.assertEqual(1, oc.main([same, other]))
                with contextlib.redirect_stderr(quiet):
                    self.assertEqual(2, oc.main([os.path.join(d, "missing"), same]))


if __name__ == "__main__":
    unittest.main(verbosity=1)
