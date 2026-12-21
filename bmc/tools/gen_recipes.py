#!/usr/bin/env python3
"""Writes every wand and amulet recipe from the tables in WandParts.java.

A wand is a core between two of its base (planks, bones, rods, golden oak logs); an amulet is two string above a core.
Run from bmc/:  python3 tools/gen_recipes.py
"""
import json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = open(os.path.join(ROOT, 'src/main/java/com/omnispell/item/WandParts.java')).read()
OUT = os.path.join(ROOT, 'src/main/resources/data/omnispell/recipe')

woods = []  # (id, label, colour, [items], mod or None)
seen = set()
for m in re.finditer(r'new Wood\("(\w+)", "([^"]+)", 0x([0-9A-Fa-f]{6}), "(?:[^"\\]|\\.)*"\)([^;]*);', SRC):
    wid, label, colour, tail = m.group(1), m.group(2), int(m.group(3), 16), m.group(4)
    if wid in seen:
        continue  # mythwood is written twice (with and without the Aether); its recipe is the same
    seen.add(wid)
    of = re.search(r'\.of\("([^"]+)"\)', tail)
    item = of.group(1) if of else 'minecraft:%s_planks' % wid
    items = [item]
    if item == 'aether:golden_oak_log':
        items.append('aether:golden_oak_wood')
    ns = item.split(':')[0]
    woods.append((wid, label, colour, items, None if ns in ('minecraft', 'omnispell') else ns))

cores = []  # (id, label, colour, item, mod or None)
for m in re.finditer(r'\bcore\("(\w+)", "([^"]+)", 0x([0-9A-Fa-f]{6}),', SRC):
    cid = m.group(1)
    ns = {'warden_heart': 'omnispell', 'ravager_horn': 'takesapillage'}.get(cid, 'minecraft')
    cores.append((cid, m.group(2), int(m.group(3), 16), ns + ':' + cid, None if ns in ('minecraft', 'omnispell') else ns))
for m in re.finditer(r'\bmod\("(\w+)", "(\w+)", "([^"]+)", 0x([0-9A-Fa-f]{6}),', SRC):
    cores.append((m.group(2), m.group(3), int(m.group(4), 16), m.group(1) + ':' + m.group(2), m.group(1)))
assert len({c[0] for c in cores}) == len(cores), 'two cores share a name'


def ingredient(items):
    return {'item': items[0]} if len(items) == 1 else [{'item': i} for i in items]


def write(name, mods, body):
    doc = {}
    if mods:
        doc['fabric:load_conditions'] = [{'condition': 'fabric:all_mods_loaded', 'values': mods}]
    doc.update(body)
    with open(os.path.join(OUT, name + '.json'), 'w') as f:
        json.dump(doc, f, indent=2)
    return name + '.json'


made = set()
for wid, wlabel, wcolour, witems, wmod in woods:
    for cid, clabel, ccolour, citem, cmod in cores:
        made.add(write('wand_%s_%s' % (wid, cid), [x for x in (wmod, cmod) if x], {
            'type': 'minecraft:crafting_shaped', 'category': 'equipment',
            'key': {'W': ingredient(witems), 'C': {'item': citem}},
            'pattern': ['W', 'C', 'W'],
            'result': {'id': 'omnispell:wand', 'components': {
                'minecraft:custom_data': {'omni_wood': wid, 'omni_core': cid},
                'minecraft:item_name': json.dumps({'text': wlabel + ' Wand'}),
                'omnispell:tints': [wcolour, ccolour]}}}))
for cid, clabel, ccolour, citem, cmod in cores:
    made.add(write('amulet_%s' % cid, [cmod] if cmod else [], {
        'type': 'minecraft:crafting_shaped', 'category': 'equipment',
        'key': {'S': {'item': 'minecraft:string'}, 'C': {'item': citem}},
        'pattern': ['S', 'S', 'C'],
        'result': {'id': 'omnispell:amulet', 'components': {
            'minecraft:custom_data': {'omni_core': cid},
            'minecraft:item_name': json.dumps({'text': clabel + ' Amulet'}),
            'omnispell:tints': [ccolour]}}}))
stale = [f for f in os.listdir(OUT) if (f.startswith('wand_') or f.startswith('amulet_')) and f not in made and f != 'wand_bench.json']
print('%d woods, %d cores, %d recipes written' % (len(woods), len(cores), len(made)))
if stale:
    print('not made by this script:', stale[:20])
