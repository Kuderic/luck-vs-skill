#!/usr/bin/env python3
"""The Plugin Hub's size count, reproduced (T-234): cl100k tokens of every .java file under src/main/java with
comments removed. Matches the hub's bot within ±5% on four plugins (T-234, claude/specs/slim-edition.md section 2 in
the project). On our code it reads about 5% above the hub, the safe side.
Usage: hub-token-count.py <repo> [--by-file]. Needs `pip install tiktoken`."""
import argparse, os, sys
import tiktoken

def strip_comments(src):
    """Java source without // and /* */ comments; strings, chars and text blocks left alone."""
    out = []; i = 0; n = len(src)
    while i < n:
        c = src[i]
        if src.startswith('"""', i):
            j = src.find('"""', i + 3)
            while j != -1 and src[j - 1] == '\\':
                j = src.find('"""', j + 1)
            j = n if j == -1 else j + 3
            out.append(src[i:j]); i = j
        elif c in '"\'':
            j = i + 1
            while j < n and src[j] != c:
                j += 2 if src[j] == '\\' else 1
            out.append(src[i:j + 1]); i = j + 1
        elif src.startswith('//', i):
            j = src.find('\n', i); i = n if j == -1 else j
        elif src.startswith('/*', i):
            j = src.find('*/', i + 2); i = n if j == -1 else j + 2
            out.append(' ')
        else:
            out.append(c); i += 1
    return ''.join(out)

def count(repo):
    enc = tiktoken.get_encoding('cl100k_base')
    root = os.path.join(repo, 'src', 'main', 'java')
    files = {}
    for d, _, fs in os.walk(root):
        for f in fs:
            if f.endswith('.java'):
                p = os.path.join(d, f)
                text = strip_comments(open(p, encoding='utf-8').read())
                files[os.path.relpath(p, root)] = len(enc.encode(text, disallowed_special=()))
    return files

if __name__ == '__main__':
    a = argparse.ArgumentParser(); a.add_argument('repo'); a.add_argument('--by-file', action='store_true')
    o = a.parse_args()
    files = count(o.repo)
    if o.by_file:
        for f, t in sorted(files.items(), key=lambda x: -x[1]):
            print(f'{t:8d}  {f}')
    print(f'{sum(files.values()):8d}  total, {len(files)} files')
