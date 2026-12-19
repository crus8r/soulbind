"""Error-driven rewrites for the 1.21.1 port: reads javac output and patches the reported spots.

Usage: python3 tools/fix_errors.py <javac log> <rule>
Rules:
  serverlevel  "Level cannot be converted to ServerLevel" at X.level( -> ((ServerLevel) X.level())
"""
import re, sys, collections

def receiver_start(line, dot):
    """Index where the receiver expression ending just before `dot` begins (identifiers, dots, balanced () and [])."""
    i = dot - 1
    while i >= 0:
        c = line[i]
        if c.isalnum() or c in '_.':
            i -= 1
        elif c in ')]':
            depth, open_c = 0, '(' if c == ')' else '['
            while i >= 0:
                if line[i] == c: depth += 1
                elif line[i] == open_c:
                    depth -= 1
                    if depth == 0: break
                i -= 1
            i -= 1
        else:
            break
    return i + 1

def errors(log, needle):
    lines = open(log).read().split('\n')
    out = []
    for k, l in enumerate(lines):
        m = re.match(r'(/.*?\.java):(\d+): error: (.*)', l)
        if m and needle in m.group(3):
            caret = lines[k + 2].index('^') if k + 2 < len(lines) and '^' in lines[k + 2] else -1
            out.append((m.group(1), int(m.group(2)), caret, lines[k + 1]))
    return out

def serverlevel(log):
    todo = collections.defaultdict(set)
    for f, ln, col, src in errors(log, 'Level cannot be converted to ServerLevel'):
        todo[f].add((ln, col))
    for f, spots in todo.items():
        text = open(f).read().split('\n')
        for ln, col in sorted(spots, key=lambda s: -s[1]):
            line = text[ln - 1]
            # the caret sits on the "(" of .level() (or just after the call)
            m = None
            for mm in re.finditer(r'\.level\(\)', line):
                if mm.start() <= col <= mm.end(): m = mm
            if m is None:
                cands = list(re.finditer(r'\.level\(\)', line))
                if len(cands) == 1: m = cands[0]
            if m is None:
                print('skip', f, ln, line.strip()); continue
            s = receiver_start(line, m.start())
            line = line[:s] + '((net.minecraft.server.level.ServerLevel) ' + line[s:m.end()] + ')' + line[m.end():]
            text[ln - 1] = line
        open(f, 'w').write('\n'.join(text))

if __name__ == '__main__':
    globals()[sys.argv[2]](sys.argv[1])
