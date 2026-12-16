#!/usr/bin/env python3
"""Bring loot tables into the 26.3 format.

Minecraft 26.3 renamed the loot-table keys: "conditions" (a list) became
"condition" (one condition; several are wrapped in minecraft:all_of),
"functions" became "modifier", and a condition's or function's own
"condition"/"function" name became "type". The game quietly ignores the old
keys, so an old-format table loads but its conditions and functions do
nothing: a Silk Touch check always passes, a count is always one.

Run with no arguments to convert every loot table under src/; gen_assets.py
also calls modern() on each loot table it writes.
"""
import json, os, sys

NUMBER_FIELDS = {'rolls', 'bonus_rolls', 'count', 'levels', 'damage', 'amplifier', 'duration', 'amount', 'chance'}


def _condition(c):
    if isinstance(c, dict):
        c = dict(c)
        if isinstance(c.get('condition'), str) and 'type' not in c:
            c['type'] = c.pop('condition')
        return {k: modern(v, k) for k, v in c.items()}
    return modern(c)


def modern(node, key=None):
    """Return a copy of a loot-table JSON tree in the 26.3 format."""
    if isinstance(node, list):
        return [modern(v, key) for v in node]
    if not isinstance(node, dict):
        return node
    o = {}
    for k, v in node.items():
        if k == 'function' and isinstance(v, str) and 'type' not in node:
            o['type'] = v
        elif k == 'conditions' and isinstance(v, list) and 'condition' not in node:
            terms = [_condition(c) for c in v]
            if len(terms) == 1:
                o['condition'] = terms[0]
            elif terms:
                o['condition'] = {'type': 'minecraft:all_of', 'terms': terms}
        elif k == 'functions' and 'modifier' not in node:
            o['modifier'] = modern(v, 'modifier')
        elif k in ('term', 'terms'):
            o[k] = [_condition(t) for t in v] if isinstance(v, list) else _condition(v)
        else:
            o[k] = modern(v, k)
    if key in NUMBER_FIELDS and 'min' in o and 'max' in o and 'type' not in o:
        o = {'type': 'minecraft:uniform', **o}
    return o


def main():
    root = os.path.join(os.path.dirname(__file__), '..', 'src')
    changed = 0
    for d, _, files in os.walk(root):
        if os.sep + 'loot_table' not in d:
            continue
        for f in files:
            if not f.endswith('.json'):
                continue
            p = os.path.join(d, f)
            old = json.load(open(p))
            new = modern(old)
            if new != old:
                with open(p, 'w') as fh:
                    json.dump(new, fh, indent=2)
                changed += 1
                print('converted', os.path.relpath(p, root))
    print(changed, 'loot tables converted')


if __name__ == '__main__':
    main()
