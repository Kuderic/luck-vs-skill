#!/usr/bin/env python3
"""The token gate (T-235): the hub-style count of src/main/java in CI's job summary, and on the `slim` line a ceiling.

  token_gate.py report [--base DIR] [--top N]
      Writes the count, the change against --base (the PR's base, checked out in DIR) and the top N files to the job
      summary ($GITHUB_STEP_SUMMARY, else stdout). Never fails: on master the plugin is 531k and that's expected.

  token_gate.py check --budget FILE
      The ceiling, for `slim` and PRs into it. Fails (exit 1) only if the count is above the budget in FILE
      (scripts/token-budget.txt), which the Orchestrator sets. A PR may raise the count under it (Eric, 2026-12-28).

The count is scripts/hub-token-count.py's: cl100k tokens of every .java file under src/main/java, comments removed.
"""
import argparse
import importlib.util
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(HERE)
HUB_LIMIT = 200_000
# On our code the script reads about 5% above the hub's bot (T-234): 531,397 against the bot's 506k on 5d1123b.
HUB_RATIO = 506_000 / 531_397


def _counter():
    spec = importlib.util.spec_from_file_location('hub_token_count', os.path.join(HERE, 'hub-token-count.py'))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def read_budget(path):
    """The first line of the budget file that isn't a comment, as an int (commas and underscores allowed)."""
    with open(path, encoding='utf-8') as f:
        for line in f:
            line = line.split('#', 1)[0].strip().replace(',', '').replace('_', '')
            if line:
                return int(line)
    raise ValueError(f'no budget in {path}')


def summary(files, base_files, top, budget=None):
    """The job summary's markdown."""
    total = sum(files.values())
    out = ['## Plugin Hub token count', '',
           f'**{total:,}** tokens in {len(files)} files (cl100k, `src/main/java`, comments removed), '
           f'about {total * HUB_RATIO:,.0f} by the hub\'s bot. The hub reviews automatically under {HUB_LIMIT:,}.']
    if base_files is not None:
        base = sum(base_files.values())
        out.append(f'Against the base: {base:,} → {total:,} (**{total - base:+,}**).')
    if budget is not None:
        out.append(f'Budget (`scripts/token-budget.txt`): {budget:,}, room {budget - total:+,}.')
    out += ['', f'| Tokens | File |' + (' Change |' if base_files is not None else ''),
            '|---:|---|' + ('---:|' if base_files is not None else '')]
    for f, t in sorted(files.items(), key=lambda x: (-x[1], x[0]))[:top]:
        row = f'| {t:,} | `{f}` |'
        if base_files is not None:
            row += f' {t - base_files.get(f, 0):+,} |'
        out.append(row)
    if base_files is not None:
        moved = {f: files.get(f, 0) - base_files.get(f, 0) for f in set(files) | set(base_files)}
        moved = {f: d for f, d in moved.items() if d}
        if moved:
            out += ['', 'Changed files:', '', '| Change | File |', '|---:|---|']
            for f, d in sorted(moved.items(), key=lambda x: (-abs(x[1]), x[0]))[:top]:
                out.append(f'| {d:+,} | `{f}` |')
    return '\n'.join(out) + '\n'


def check(total, budget):
    """The ceiling's verdict: a list of failures, empty when the count may go in."""
    if total <= budget:
        return []
    return [f'the count {total:,} is over the budget {budget:,} in scripts/token-budget.txt by {total - budget:,}.']


def main(argv=None):
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('mode', choices=['report', 'check'])
    a.add_argument('--repo', default=REPO, help='the checkout to count (default: this one)')
    a.add_argument('--base', help="report: a checkout of the PR's base, to compare with")
    a.add_argument('--budget', help='the budget file (check needs it; shown in report when given)')
    a.add_argument('--top', type=int, default=15)
    o = a.parse_args(argv)
    if o.mode == 'check' and not o.budget:
        a.error('check needs --budget')
    counter = _counter()
    files = counter.count(o.repo)
    base_files = counter.count(o.base) if o.base else None
    budget = read_budget(o.budget) if o.budget else None
    total = sum(files.values())
    if o.mode == 'report':
        text = summary(files, base_files, o.top, budget)
        path = os.environ.get('GITHUB_STEP_SUMMARY')
        if path:
            with open(path, 'a', encoding='utf-8') as f:
                f.write(text)
        print(text)
        return 0
    failures = check(total, budget)
    for f in failures:
        print(f'::error title=Token gate::{f}')
    if not failures:
        print(f'Token gate passed: {total:,} (budget {budget:,})')
    return 1 if failures else 0


if __name__ == '__main__':
    sys.exit(main())
