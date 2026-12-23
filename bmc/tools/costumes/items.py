"""The characters' items, drawn here: python3 bmc/tools/costumes/items.py [preview.png]

  - aegis_blade, nightborn_blade (32x32): what Savior's and Ava's held weapons and tools are drawn as,
  - spray_can (16x16): what Snapshot's are drawn as,
  - owl_totem (16x16): Ava's totem.

A blade is described along its length (0 at the pommel) by the colours from its middle line out to its edge, and drawn the
same on both sides of that line. It lies on the diagonal the way the game holds swords: pommel bottom left, point top right.
"""
import os
import sys

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
TEX = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'omnispell', 'textures', 'item')


def rgb(c):
    c = c.lstrip('#')
    return (int(c[0:2], 16), int(c[2:4], 16), int(c[4:6], 16), 255)


def blade(sections, size=32):
    """sections: (length, colours from the middle line out to the edge), mirrored across the diagonal.

    Along the diagonal a step is half a pixel's worth: along = x + (size - 1 - y), off the line = |x - (size - 1 - y)|.
    Every other step has a pixel on the line itself, the ones between have one to each side of it."""
    img = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    px = img.load()
    table = []
    for length, cols in sections:
        table += [cols] * length
    start = (2 * (size - 1) - len(table)) // 2 + 1
    for x in range(size):
        for y in range(size):
            along = x + (size - 1 - y) - start
            if not 0 <= along < len(table):
                continue
            cols = table[along]
            i = abs(x - (size - 1 - y)) // 2
            if i < len(cols) and cols[i] != '.':
                px[x, y] = rgb(PAL[cols[i]])
    return img


PAL = {}

AEGIS = {
    'W': '#ffffff', 'L': '#dfeaff', 'B': '#aec4ee', 'b': '#7f97cf', 'n': '#4f6096', 'G': '#8fd0ff',
    'S': '#d6d8de', 's': '#9a9da8', 'H': '#6b4a2f', 'h': '#4a321f', 'k': '#2c2f3d',
}
# pommel, wrapped grip, collar, the flared base of the blade, the long blade with its bright line, the point
AEGIS_SECTIONS = (
    [(1, 's'), (3, 'Ss'), (1, 's')]
    + [(2, 'Hh'), (2, 'hH')] * 2 + [(3, 'Hh')]
    + [(1, 'S'), (2, 'Ss'), (2, 'Sss')]
    + [(2, 'GLBb'), (2, 'GLBbn'), (2, 'GLBBbn'), (2, 'GLBbn'), (3, 'GLBn')]
    + [(22, 'GLb')]
    + [(4, 'GL'), (2, 'L'), (2, 'W')]
)

NIGHT = {
    'W': '#f2f2f8', 'L': '#cfd0dc', 'S': '#9c9eae', 's': '#6b6d7d', 'k': '#2b2a36', 'K': '#15141c',
    'P': '#a93cff', 'p': '#6a1fb8', 'V': '#d79bff',
}
# spiked pommel with its gem, dark grip, the cross-guard with its gem and spikes, a notched blade with a dark, purple-lit fuller
NIGHT_SECTIONS = (
    [(1, 's'), (2, 'Ss'), (2, 'Ps'), (2, 's')]
    + [(2, 'Kk'), (2, 'kK')] * 2 + [(2, 'K')]
    + [(2, 'Ss'), (2, 'PSs'), (2, 'VPSsW'), (2, 'PSs')]
    + [(6, 'PL'), (2, 'PLs'), (8, 'PL'), (2, 'KLs'), (9, 'KL')]
    + [(3, 'L'), (2, 'W')]
)

TOTEM = {
    'D': '#1e1b26', 'd': '#3d3650', 'C': '#ecdcb4', 'c': '#c9b382', 'P': '#a93cff', 'W': '#f6f4fb', 'Y': '#dba95f', 'y': '#a87838',
    'G': '#f0c56a', 'g': '#b8862f',
}
TOTEM_ROWS = [
    '................',
    '...D........D...',
    '...DD......DD...',
    '...DDDDDDDDDD...',
    '..DDCCCDDCCCDD..',
    '..DCWPPCCWPPCD..',
    '..DCPPPCCPPPCD..',
    '..DDCCCYYCCCDD..',
    '..DdDCCyyCCDdD..',
    '..DdDCcCCcCDdD..',
    '..DdDCCcCCCDdD..',
    '..DdDCcCCcCDdD..',
    '...DDCCCCCCDD...',
    '...gGGGGGGGGg...',
    '..gGGGGGGGGGGg..',
    '................',
]


# Snapshot's can: a pink body with a white flash, a steel shoulder and foot, a black nozzle.
CAN = {
    'k': '#17161b', 'K': '#2b2a33', 'S': '#c2c2ca', 's': '#84848f', 'd': '#55555f',
    'R': '#ee3f8b', 'r': '#b12a66', 'P': '#f777ad', 'W': '#fbf6f8',
}
CAN_ROWS = [
    '................',
    '.......kK.......',
    '......kkKK......',
    '.....sSSSSs.....',
    '....sSSSSSSd....',
    '....kkkkkkkk....',
    '....PRRRRRRr....',
    '....PRRRWWRr....',
    '....PRRWWRRr....',
    '....PRWWWWRr....',
    '....PRRRWWRr....',
    '....PRRWWRRr....',
    '....PRRRRRRr....',
    '....kkkkkkkk....',
    '....sSSSSSSd....',
    '................',
]


def rows(art, pal):
    img = Image.new('RGBA', (len(art[0]), len(art)), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(art):
        for x, ch in enumerate(row):
            if ch != '.':
                px[x, y] = rgb(pal[ch])
    return img


def build():
    out = {}
    PAL.clear()
    PAL.update(AEGIS)
    out['aegis_blade'] = blade(AEGIS_SECTIONS)
    PAL.clear()
    PAL.update(NIGHT)
    out['nightborn_blade'] = blade(NIGHT_SECTIONS)
    out['owl_totem'] = rows(TOTEM_ROWS, TOTEM)
    out['spray_can'] = rows(CAN_ROWS, CAN)
    return out


if __name__ == '__main__':
    made = build()
    os.makedirs(TEX, exist_ok=True)
    for name, img in made.items():
        img.save(os.path.join(TEX, name + '.png'))
        print(name, img.size)
    if len(sys.argv) > 1:
        sheet = Image.new('RGB', (len(made) * 340, 340), (40, 44, 48))
        for i, img in enumerate(made.values()):
            big = img.resize((320, 320), Image.NEAREST)
            sheet.paste(big, (i * 340 + 10, 10), big)
        sheet.save(sys.argv[1])
