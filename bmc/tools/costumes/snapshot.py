"""Snapshot, drawn from her reference sheet (ref/snapshot_sheet.png) in its own style: big cubes in flat colours, stepped
in depth, with fine detail only where the sheet has it.

A mop of pink curls with a bun on top, pink goggles on a black strap that runs round over her hair, a black respirator
with a painted badge on one cheek and a filter on the other, a black jacket with a white collar, white shoulders, a
blue band and white cuffs on each sleeve, a black shirt with a pink and blue X sprayed across it, a black belt with a
square steel buckle, black fingerless gloves, black trousers spattered with pink and blue paint, and white high-top
trainers. No cape.

Coordinates are in half-pixel voxels; see savior.py for the boxes. The costume is then upsampled to quarter-pixel
voxels and details() adds the badge on her mask and the paint on her shirt."""
from voxel import Costume, art, ring, slab, hashed

K = {
    # hair: hollow, main, lit, and the curl that catches the light
    'k': '#bd3b62', 'h': '#d44a72', 'i': '#e45c82', 'j': '#f584ad',
    # face
    'F': '#f0b48e', 'f': '#d99a74',
    # goggles: frame and strap, lens in shade, lens, glint, and the dark middle
    'X': '#17161b', 'p': '#a83a6c', 'P': '#e2608f', 'Q': '#f6bfe0', 'D': '#5c1a3f',
    # respirator, its filter, and the badge's ground
    'M': '#17161b', 'm': '#24232a', 'S': '#a3a3ad', 's': '#6a6a75', 'n': '#3b3a45',
    # paint
    'R': '#ee3f8b', 'r': '#b12a66', 'C': '#3db4e6', 'c': '#2283b6',
    # jacket white: lit, main, shade
    'W': '#f4f1f1', 'w': '#d3ced3', 'v': '#a9a4ad',
    # black cloth
    'U': '#1a191e', 'u': '#111014', 'V': '#27262c',
    # steel
    'B': '#b4b4ba', 'b': '#7d7d86',
}


def cloth(x, y, z):
    """Black cloth, with the odd pixel-sized patch a shade lighter."""
    return K['V'] if hashed(x // 2, y // 2, z // 2, 31) % 7 == 0 else K['U']


# ---------------------------------------------------------------------- head

FACE = [
    'hhhhhhhhhhhhhhhh',
    'hhhhhhhhhhhhhhhh',
    'hhhhhhhhhhhhhhhh',
    'hhhhhhhhhhhhhhhh',
    'hhfFFFFFFFFFFfhh',   # the forehead
    'hfFFFFFFFFFFFFfh',
    'fFFFFFFFFFFFFFFf',   # behind the goggles
    'FFFFFFFFFFFFFFFF',
    'FFFFFFFFFFFFFFFF',
    'FFFFFFFFFFFFFFFF',
    'fFFFFFFFFFFFFFFf',
    'mmmmmmmmmmmmmmmm',   # the respirator
    'MMMMMMMMMMMMMMMM',
    'MMMMMMMMMMMMMMMM',
    'MMMMMMMMMMMMMMMM',
    'MMMMMMMMMMMMMMMM',
]
# The goggles, half a pixel proud of the face: two lenses, each with a pale glint at its outer edge and a dark middle
# where her eye is, a black bridge between them, and her brow and nose bare above and below it. Hair covers the ends.
GOGGLES = [
    '..XXXXX..XXXXX..',
    'XXQQDDpXXpDDQQXX',
    'XXQQDDp..pDDQQXX',
    'XXPPDDp..pDDPPXX',
    'XXPPPPP..PPPPPXX',
]
# their black rims, which shade the lenses from above and stand out half a pixel more
RIMS = ['..XXXXX..XXXXX..']
# the bridge of the respirator, up over her nose
NOSE = ['......mmmm......']
# The respirator's snout, a pixel proud of the mask.
SNOUT = [
    '....mmmmmmmm....',
    '...mMMMMMMMMm...',
    '...MMMMMMMMMM...',
    '....MMMMMMMM....',
]
# its filter, on her left cheek
FILTER = [
    'sSSs',
    'SBBS',
    'SBbS',
    'sSSs',
]

# The hair, as on the sheet's four views: a cap of curls about a pixel thick that leaves a window for the forehead,
# hangs in a lock down each side of the goggles and ends in a ragged edge round the back of the jaw, with the bun on
# the back of the head. Each map says where there is hair ('#') and where it parts over the goggles' strap ('X'). The
# curls are pixel-sized cubes in three close pinks; about a third of them stand half a pixel further out.
# On top (back of the head first, her right at the left):
TOP = ['.######.',
       '########',
       '########',
       '########',
       '########',
       '########',
       '########',
       '.######.']
# The front (as you face her): the fringe, the forehead's window, a lock over each end of the goggles.
FRONT = ['########',
         '########',
         '##....##',
         '#......#',
         '#......#']
# Her right side and her left: the front of the head at the left of each row, with a column beyond each corner.
SIDE = ['.########.',
        '##########',
        '##########',
        '##XXX#####',
        '##..######',
        '.#...#####',
        '.....####.',
        '......#.#.']
BACK = ['########',
        '########',
        '########',
        '########',
        '########',
        '########',
        '########',
        '.#.##.#.']
# The bun, in slices from the head outward (as you face her back): the band it is tied with, then the knot.
BUN = [['.XXX.',
        'XXXXX',
        'XXXXX',
        'XXXXX',
        '.XXX.'],
       ['.###.',
        '#####',
        '#####',
        '#####',
        '.###.'],
       ['.##..',
        '#####',
        '#####',
        '.####',
        '..##.'],
       ['.....',
        '.##..',
        '.###.',
        '..##.',
        '.....']]


def curl(i, j, seed):
    """The shade of one curl and whether it stands proud: (letter, proud)."""
    lock = (j + hashed(i, seed) % 2) // 2                     # two curls long, so it reads as locks hanging down
    roll = hashed(i, lock, seed) % 10
    proud = hashed(i, lock, seed + 3) % 3 == 0
    return ('i' if roll < 2 or (proud and roll < 4) else 'k' if roll > 7 else 'h'), proud


def hair(bone, face, where, at=(0, 0), seed=0):
    thick, colours = [], []
    for j, row in enumerate(where):
        t_line, c_line = '', ''
        for i, ch in enumerate(row):
            if ch == '.':
                t_line, c_line = t_line + '0', c_line + '.'
            elif ch == 'X':
                t_line, c_line = t_line + '1', c_line + 'X'
            else:
                shade, proud = curl(i, j, seed)
                edge = j + 1 == len(where) or where[j + 1][i] == '.'
                if edge and face != 'top':
                    shade, proud = 'k', False                 # the ends of a lock hang in shade
                t_line += '3' if proud else '2'
                c_line += shade
        thick.append(t_line)
        colours.append(c_line)
    slab(bone, face, thick, colours, K, at=at)


def bun(h):
    """The knot on the back of her head: its first slice lies in the back hair, the rest stand out behind it."""
    for layer, rows in enumerate(BUN):
        z = h.z1 + 1 + layer * 2
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch == '.':
                    continue
                x, y = 4 - i * 2, -17 + j * 2                 # as you face her back, her left is at your left
                shade = 'X' if ch == 'X' else 'i' if j == 0 else 'k' if j == 4 else curl(i + layer * 3, j, 40)[0]
                h.fill((x - 1, x), (y, y + 1), (z, z + 1), K[shade])


def head(c):
    h = c['head']
    h.base(K['h'])
    art(h, 'front', FACE, K)
    # the sides: cheek and respirator at the front, hair behind
    for side in ('right', 'left'):
        rows = ['FFFFFFhhhhhhhhhh'] * 3 + ['mmmmmmmmhhhhhhhh'] + ['MMMMMMMMhhhhhhhh'] * 4
        art(h, side, rows if side == 'right' else [r[::-1] for r in rows], K, at=(0, 8))
    art(h, 'front', GOGGLES, K, depth=1, at=(0, 6))
    art(h, 'front', RIMS, K, depth=2, at=(0, 6))
    art(h, 'front', NOSE, K, depth=1, at=(0, 10))
    art(h, 'right', ['XXXXXX'] * 2, K, depth=1, at=(-1, 6))
    art(h, 'left', ['XXXXXX'] * 2, K, depth=1, at=(11, 6))
    art(h, 'front', SNOUT, K, depth=1, at=(0, 12))
    # the badge's block on her right cheek and the filter on her left, each a pixel proud and wrapped round the jaw
    for depth in (1, 2):
        art(h, 'front', ['nnnn'] * 4, K, depth=depth, at=(0, 11))
        art(h, 'front', FILTER, K, depth=depth, at=(12, 11))
    art(h, 'right', ['nnnn'] * 4, K, depth=1, at=(-2, 11))
    art(h, 'left', [r[::-1] for r in FILTER], K, depth=1, at=(14, 11))
    with h.group('hair'):
        hair(h, 'top', TOP, seed=1)
        hair(h, 'front', FRONT, seed=4)
        hair(h, 'right', SIDE, at=(-1, 0), seed=7)
        hair(h, 'left', SIDE, at=(-1, 0), seed=12)
        hair(h, 'back', BACK, seed=16)
        bun(h)


# ---------------------------------------------------------------------- body

def body(c):
    b = c['body']
    for p in b.surface():
        b.set(*p, cloth(*p))
    # the jacket, open: a white lapel down each side of the chest and a white corner at each hip
    for x0, x1 in ((-8, -7), (6, 7)):
        b.fill((x0, x1), (0, 4), -5, K['w'])
        b.fill((x0, x1), 5, -5, K['v'])
        b.fill((x0, x1), (15, 16), -5, K['w'])
        b.fill((x0, x1), 17, -5, K['v'])
    # the jacket's open edge down each side of the shirt, its hem above the belt, and the seam down the hood
    b.paint(lambda x, y, z: z == b.z0 and x in (-6, 5) and 6 <= y <= 14, K['V'])
    b.paint(lambda x, y, z: y == 17 and z > b.z0 and not b.inside(x, y, z), K['u'])
    # the collar: a white roll round the neck, open at the throat, and the hood folded down the back in black
    for x in range(-8, 8):
        for y in range(0, 3):
            for z in range(-6, 6):
                if b.inside(x, y, z) or (z < -4 and -4 <= x <= 3):
                    continue
                if z >= 4:
                    continue
                b.set(x, y, z, K['W'] if y < 2 else K['w'])
    b.fill((-6, 5), (0, 5), (4, 5), K['V'])
    b.fill((-5, 4), (0, 4), 6, K['U'])
    b.fill((-6, 5), 5, (4, 5), K['u'])
    b.fill((-1, 0), (1, 4), 6, K['u'])
    for x0, x1 in ((-8, -7), (6, 7)):
        b.fill((x0, x1), (0, 3), 4, K['W'])
    # the belt: black all round, a square steel buckle with the belt showing through it
    ring(b, (18, 21), K['V'])
    b.paint(lambda x, y, z: y in (20, 21) and not b.inside(x, y, z), K['u'])
    b.fill((-3, 2), (17, 22), -6, K['B'])
    b.fill((-3, 2), 22, -6, K['b'])
    b.fill((-2, 1), (18, 21), -6, K['u'])


# ---------------------------------------------------------------------- arms

def arm(c, side):
    a = c[side]
    out = -1 if side == 'right_arm' else 1
    xo, xi = (a.x0, a.x1) if out < 0 else (a.x1, a.x0)       # outermost and innermost columns of the arm

    def body_side(x, y, z):
        return (x - xi) * -out > 0

    for p in a.surface():
        a.set(*p, cloth(*p))
    a.paint(lambda x, y, z: 14 <= y <= 15, K['F'])            # the forearm, bare below the cuff
    a.paint(lambda x, y, z: y == 15, K['f'])
    a.paint(lambda x, y, z: y >= 16, K['u'])                  # the glove
    a.paint(lambda x, y, z: y == 19, K['F'])                  # fingers out of it
    a.paint(lambda x, y, z: y == 16, K['V'])                  # the glove's cuff
    a.paint(lambda x, y, z: y == 18 and x == xo, K['V'])      # and its knuckles
    a.paint(lambda x, y, z: y in (7, 8) and x == xo and -1 <= z <= 0, K['V'])   # a fold in the sleeve
    # the shoulder: white, a pixel proud all round and two on the outside, the top stepped in
    for x in range(min(xi, xo + out), max(xi, xo + out) + 1):
        for z in range(-5, 5):
            for y in range(-5, 2):
                if a.inside(x, y, z):
                    continue
                if y == -5 and ((x - xo) * out > 0 or z in (-5, 4)):
                    continue                                  # the top is stepped in
                a.set(x, y, z, K['W'] if y < 1 else K['w'])
    # a blue band under it, and the white cuff the sleeve ends in
    ring(a, (2, 4), K['C'], skip=body_side)
    a.paint(lambda x, y, z: y == 4 and not a.inside(x, y, z), K['c'])
    ring(a, (10, 13), K['W'], skip=body_side)
    a.paint(lambda x, y, z: y == 13 and not a.inside(x, y, z), K['v'])
    a.paint(lambda x, y, z: y == 12 and not a.inside(x, y, z), K['w'])


# ---------------------------------------------------------------------- legs

def leg(c, side):
    l = c[side]
    out = -1 if side == 'right_leg' else 1
    xo = l.x0 if out < 0 else l.x1
    xin = xo - 7 * out                                        # the innermost column of this leg

    def paint(x, y, z):
        """Black trousers with paint thrown up them from the hems: thickest low down and on the outside."""
        base = cloth(x, y, z)
        if y >= 16:
            return K['u']                                     # inside the trainers
        if y < 5:
            return base
        seed = 77 if out < 0 else 78
        cell = (x // 2, y // 2, z // 2)
        splash = (x // 4, (y + 1) // 5, z // 4)               # paint lands in splashes of one colour
        outer = 1 if (x - xo) * out >= -3 else 0
        chance = min(9, (y - 4) // 2 + 4 * outer + hashed(*splash, seed + 9) % 4 - 3)
        if hashed(*cell, seed) % 12 >= chance:
            return base
        pink = hashed(*splash, seed + 2) % 2 == 0
        if hashed(*cell, 5) % 7 == 0:
            pink = not pink                                   # a fleck of the other colour in it
        dark = hashed(*cell, 6) % 3 == 0
        return K[('r' if dark else 'R') if pink else ('c' if dark else 'C')]

    for p in l.surface():
        l.set(*p, paint(*p))
    # a pocket's edge on the hip and the crease of the knee, a shade lighter than the cloth
    l.paint(lambda x, y, z: z == l.z0 and y == 2 and (x - xo) * out in (-3, -2, -1, 0), K['V'])
    l.paint(lambda x, y, z: x == xo and y in (1, 2, 3) and z == -1, K['V'])
    l.paint(lambda x, y, z: z == l.z0 and y == 11 and (x - xo) * out in (-5, -4, -3, -2), K['V'])
    # trainers: high-tops a pixel proud of the leg, white with a black collar, a black panel on the outside, blue at
    # the heel, a white tongue with a blue tab, a white midsole on a black sole; a gap is left between the two feet
    for x in range(-5, 5):
        for z in range(-6, 5):
            if l.inside(x, 20, z) or x == xin + out or (x - xo) * out > 1:
                continue
            if x == xin and z > -5:
                continue
            toe = z == -6
            if toe and x in (xin, xo + out):
                continue
            for y in range(16, 24):
                if toe and y < 20:
                    continue
                col = 'U' if y == 16 else 'u' if y == 23 else 'W' if y < 22 else 'w'
                if x == xo + out and 18 <= y <= 20 and -1 <= z <= 1:
                    col = 'U'                                 # the panel
                if z >= 4 and 18 <= y <= 21:
                    col = 'C' if y < 21 else 'c'              # the heel
                if z == -5 and y <= 19:
                    col = 'U' if y == 19 or not -3 <= x <= 2 else 'C' if y >= 17 and -1 <= x <= 0 else 'W'
                l.set(x, y, z, K[col])
    l.paint(lambda x, y, z: y == 23, K['u'])


# ---------------------------------------------------------------------- finer details, at quarter-pixel voxels

# The badge: a pink stroke and a blue one crossed on a grey ground.
BADGE = [
    'nnnnnnnn',
    'nRRnnCCn',
    'nRRRCCCn',
    'nnRRCCnn',
    'nnCCRRnn',
    'nCCCRRRn',
    'nCCnnRRn',
    'nnnnnnnn',
]


def spray(x, y, seed):
    """The X sprayed on her shirt, (x, y) from its middle: pink on her right and blue on her left, running into each
    other where they cross, with rough edges and flecks thrown off the ends. A colour letter, or None."""
    d = min(abs(x - y), abs(x + y)) / 1.4
    far = max(abs(x), abs(y))
    arm = (1 if x > 0 else 0) + (2 if y > 0 else 0)
    side = 'C' if x > 0 or x == 0 and y % 2 else 'R'
    if far < 4 and hashed(x - y, seed + 1) % 3 == 0:
        side = 'R' if side == 'C' else 'C'                    # the two colours streak through each other
    reach = 10 + hashed(int(x + y if x * y < 0 else x - y), arm, seed) % 4
    rough = hashed(far // 2, arm, 1 if abs(x) > abs(y) else 0, seed + 2) % 5 / 2.0
    if far <= reach and d <= 1.6 + rough * (0.5 + far / 14):
        return side.lower() if hashed(x // 2, y // 2, seed + 3) % 6 == 0 else side
    if far >= 5 and d < 6 and far < 14 and hashed(x, y, seed + 4) % 13 == 0:
        return side
    return None


def details(c):
    h, b = c['head'], c['body']
    for x in range(-13, 14):
        for y in range(-13, 14):
            ch = spray(x, y, 5)
            if ch and (x, 20 + y, b.z0 - 1) not in b.vox:
                b.set(x, 20 + y, b.z0, K[ch])
            ch = spray(x, y, 9)
            if ch and 22 + y < 35 and (x, 22 + y, b.z1 + 1) not in b.vox and hashed(x // 2, y // 2, 3) % 6:
                b.set(x, 22 + y, b.z1, K[ch.lower()])         # worn on the back
    for j, line in enumerate(BADGE):
        for i, ch in enumerate(line):
            x, y = h.x0 + i, h.y0 + 22 + j
            z = min(p[2] for p in h.vox if p[0] == x and p[1] == y)
            h.set(x, y, z, K[ch])


def build():
    c = Costume('snapshot')
    head(c)
    body(c)
    arm(c, 'right_arm')
    arm(c, 'left_arm')
    leg(c, 'right_leg')
    leg(c, 'left_leg')
    c = c.upsample(2)
    details(c)
    return c
