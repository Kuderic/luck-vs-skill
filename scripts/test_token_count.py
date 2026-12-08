#!/usr/bin/env python3
"""Tests for the token count and gate (T-235): python3 scripts/test_token_count.py

The fixture's count is pinned, so a tiktoken upgrade (or a change to the comment stripper) that would move the gate
fails here first instead of shifting every number quietly. If it fails after an intended upgrade, re-pin FIXTURE_TOKENS
and say in the PR what master's count became.
"""
import importlib.util
import os
import sys
import tempfile
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))


def _load(name, file):
    spec = importlib.util.spec_from_file_location(name, os.path.join(HERE, file))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


counter = _load('hub_token_count', 'hub-token-count.py')
gate = _load('token_gate', 'token_gate.py')

FIXTURE = '''package com.example;

import java.util.List;

/**
 * A javadoc that must not count.
 */
public final class Fixture
{
	// a line comment
	private static final String URL = "https://example.com/a//b"; /* a block */
	private static final char Q = '"';

	int sum(List<Integer> xs)
	{
		int t = 0; // trailing
		for (int x : xs)
		{
			t += x;
		}
		return t; /* "not a string" */
	}
}
'''
# cl100k_base, tiktoken 0.14.0 (the version CI pins), 2026-12-08.
FIXTURE_TOKENS = 85


def write_repo(root, files):
    for rel, text in files.items():
        path = os.path.join(root, 'src', 'main', 'java', rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, 'w', encoding='utf-8') as f:
            f.write(text)


class StripComments(unittest.TestCase):
    def test_comments_go_and_strings_stay(self):
        s = counter.strip_comments(FIXTURE)
        self.assertNotIn('javadoc', s)
        self.assertNotIn('a line comment', s)
        self.assertNotIn('trailing', s)
        self.assertNotIn('not a string', s)
        self.assertIn('"https://example.com/a//b"', s)
        self.assertIn("'\"'", s)

    def test_escaped_quote_in_a_string(self):
        self.assertEqual('x = "a\\"//b"; ', counter.strip_comments('x = "a\\"//b"; // gone'))


class Count(unittest.TestCase):
    def test_the_fixtures_count_is_pinned(self):
        with tempfile.TemporaryDirectory() as root:
            write_repo(root, {'com/example/Fixture.java': FIXTURE})
            self.assertEqual({os.path.join('com', 'example', 'Fixture.java'): FIXTURE_TOKENS}, counter.count(root))

    def test_only_java_under_src_main_java_counts(self):
        with tempfile.TemporaryDirectory() as root:
            write_repo(root, {'A.java': 'class A {}', 'notes.txt': 'many words here'})
            for other in ('src/test/java/B.java', 'src/main/resources/C.java'):
                path = os.path.join(root, other)
                os.makedirs(os.path.dirname(path), exist_ok=True)
                with open(path, 'w') as f:
                    f.write('class B { int a, b, c, d, e; }')
            self.assertEqual(['A.java'], list(counter.count(root)))


class Gate(unittest.TestCase):
    def test_a_rise_fails(self):
        self.assertEqual(1, len(gate.check(1001, 1000, None)))

    def test_the_same_or_lower_passes(self):
        self.assertEqual([], gate.check(1000, 1000, 2000))
        self.assertEqual([], gate.check(999, 1000, 2000))

    def test_over_the_budget_fails_even_when_it_fell(self):
        failures = gate.check(1500, 1600, 1400)
        self.assertEqual(1, len(failures))
        self.assertIn('budget', failures[0])

    def test_no_base_only_the_budget(self):
        self.assertEqual([], gate.check(1000, None, 1000))
        self.assertEqual(1, len(gate.check(1001, None, 1000)))

    def test_the_budget_file_reads_its_number(self):
        with tempfile.NamedTemporaryFile('w', suffix='.txt', delete=False) as f:
            f.write('# comment\n# 999\n180,000\n')
        try:
            self.assertEqual(180000, gate.read_budget(f.name))
        finally:
            os.unlink(f.name)

    def test_the_repos_budget_file_reads(self):
        self.assertGreater(gate.read_budget(os.path.join(HERE, 'token-budget.txt')), 0)

    def test_the_summary_shows_the_total_the_change_and_the_files(self):
        text = gate.summary({'A.java': 300, 'B.java': 100}, {'A.java': 250, 'C.java': 40}, top=15, budget=1000)
        self.assertIn('**400**', text)
        self.assertIn('290 → 400 (**+110**)', text)
        self.assertIn('| 300 | `A.java` | +50 |', text)
        self.assertIn('| -40 | `C.java` |', text)
        self.assertIn('room +600', text)

    def test_the_cli_fails_on_a_rise(self):
        with tempfile.TemporaryDirectory() as head, tempfile.TemporaryDirectory() as base:
            write_repo(head, {'A.java': 'class A { int a, b, c; }'})
            write_repo(base, {'A.java': 'class A {}'})
            self.assertEqual(1, gate.main(['check', '--repo', head, '--base', base]))
            self.assertEqual(0, gate.main(['check', '--repo', base, '--base', head]))


if __name__ == '__main__':
    unittest.main(argv=sys.argv[:1] + sys.argv[1:], verbosity=1)
