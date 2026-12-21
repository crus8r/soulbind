"""Exodus, drawn from his reference sheet (ref/exodus_sheet.png) in its own style: big cubes in flat colours, stepped in
depth, with fine detail only where the sheet has it.

Messy black hair (the sheet gave him Savior's brown mop by mistake), turquoise eyes that glow out of shadowed sockets,
a black mask from the eyes down, and a black suit: camouflage-green pauldrons with a steel bar, a green chest piece
that narrows to a point under a slim pale star, turquoise lines down the sides of the chest and across the thighs, a
dark belt with pouches and a steel buckle, green bands and steel guards on the forearms, steel knee pads, and black
boots capped in steel. No cape.

Coordinates are in half-pixel voxels; see savior.py for the boxes. The costume is then upsampled to quarter-pixel
voxels and details() adds the star's thin rays."""
from voxel import Costume, art, ring, slab, hashed

K = {
    # hair: hollow, main, lit, and the odd strand that catches the light
    'k': '#121115', 'h': '#1d1c21', 'i': '#2b2930', 'j': '#3d3a45',
    # face
    'F': '#d79d73', 'f': '#b98157', 'x': '#2c1f1a',
    'E': '#2fe0cd', 'e': '#1ba99c', 'Q': '#b4fff3',
    'M': '#111013', 'm': '#1b1a1e',
    # suit
    'U': '#17161a', 'u': '#0f0e11', 'V': '#232127',
    # greens: lit, main, shade, deep; and the camouflage's khaki
    'q': '#2f7350', 'G': '#215a3d', 'g': '#17422c', 'd': '#102c1e', 'T': '#8c8a66',
    # turquoise lines
    'A': '#2fbf9f', 'a': '#1c8a73',
    # steel
    'B': '#a3a3a3', 'b': '#777676', 'c': '#525152',
    # belt
    'L': '#3b3632', 'l': '#2a2623',
    # the star
    'W': '#f0faf6', 'w': '#a9e6da',
}


def suit(x, y, z):
    """The suit: black, with the odd pixel-sized patch a shade lighter."""
    return K['V'] if hashed(x // 2, y // 2, z // 2, 23) % 7 == 0 else K['U']


def camo(x, y, z):
    """Camouflage: pixel-sized patches of three greens, with the odd khaki one."""
    pick = hashed(x // 2, y // 2, z // 2, 41) % 12
    return K['G'] if pick < 5 else K['g'] if pick < 8 else K['q'] if pick < 11 else K['T']


# ---------------------------------------------------------------------- head

FACE = [
    'hhhhhhhhhhhhhhhh',
    'hhhhhhhhhhhhhhhh',
    'hhhhhhhhhhhhhhhh',
    'hhhhhhhhhhhhhhhh',
    'kfffFFFFFFFFfffk',   # the forehead
    'fFFFFFFFFFFFFFFf',
    'fFxxxxFFFFxxxxFf',   # the brows
    'FFQExxFFFFxxEQFF',   # eyes: turquoise outside, the socket dark inside
    'FFEExxFFFFxxEEFF',
    'FFEexxFFFFxxeEFF',
    'mmmmmmmmmmmmmmmm',   # the mask, from the eyes down
    'MMMMMMMMMMMMMMMM',
    'MMMMMMMMMMMMMMMM',
    'MMMMMMMMMMMMMMMM',
    'MMMMMMMMMMMMMMMM',
    'MMMMMMMMMMMMMMMM',
]

# The hair: pixel-sized cubes standing one to three pixels out from the head, in ragged clumps. Each map says how far
# a cube stands out (in half pixels); its shade follows from that. On top (back of the head first, his right at the
# left), with a ring one cube wide overhanging all round.
TOP_T = ['0022422000',
         '0242244220',
         '2442262442',
         '2264422242',
         '2244244422',
         '4224462242',
         '2442244422',
         '2264224462',
         '0244422420',
         '0024224200']
# The fringe (as you face him): thick over the forehead, falling in uneven locks to the brows, one between the eyes.
FRINGE_T = ['44624424',
            '24442462',
            '40040004',
            '20000002',
            '20000002']
# His right side and his left: the front of the head at the left of each row, with a column beyond each corner.
RIGHT_T = ['2244244220',
           '2462442442',
           '2424426442',
           '2244244242',
           '0224462442',
           '0024442262',
           '0002244420',
           '0000242200']
LEFT_T = ['2442264220',
          '2244424442',
          '2462442242',
          '2244246442',
          '0224422462',
          '0042442242',
          '0006244220',
          '0000222400']
BACK_T = ['24422462',
          '44264244',
          '42442442',
          '26424424',
          '44244262',
          '24622442',
          '42442422',
          '02242240']


def hair(bone, face, thick, at=(0, 0)):
    shade = {'2': 'k', '4': 'h', '6': 'i'}
    colours = []
    for j, row in enumerate(thick):
        line = ''
        for i, t in enumerate(row):
            ch = '.' if t == '0' else shade[t]
            if t != '0' and hashed(i, j, len(thick), ord(face[0])) % 7 == 0:
                ch = 'j' if t == '6' else 'i'                 # a strand that catches the light
            line += ch
        colours.append(line)
    slab(bone, face, thick, colours, K, at=at)


def head(c):
    h = c['head']
    h.base(K['h'])
    art(h, 'front', FACE, K)
    # the sides: cheek and mask at the front, hair behind
    for side in ('right', 'left'):
        rows = ['FFFFFFhhhhhhhhhh'] * 2 + ['mmmmmmmmhhhhhhhh'] + ['MMMMMMMMhhhhhhhh'] * 5
        art(h, side, rows if side == 'right' else [r[::-1] for r in rows], K, at=(0, 8))
    art(h, 'back', ['hhhhhhhhhhhhhhhh'] * 12 + ['MMMMMMMMMMMMMMMM'] * 4, K)
    with h.group('hair'):
        hair(h, 'top', TOP_T, at=(-1, -1))
        hair(h, 'front', FRINGE_T)
        hair(h, 'right', RIGHT_T, at=(-1, 0))
        hair(h, 'left', LEFT_T, at=(-1, 0))
        hair(h, 'back', BACK_T)


# ---------------------------------------------------------------------- body

# The chest piece, a pixel proud of the suit: wide across the collarbones, open at the throat, stepping in to a point.
CHEST = [
    'qqGGG......GGGqq',
    'GGGGGG....GGGGGG',
    'gGGGGGG..GGGGGGg',
    '.gGGGGGGGGGGGGg.',
    '..gGGGGGGGGGGg..',
    '...gGGGGGGGGg...',
    '....gGGGGGGg....',
    '....gGGGGGGg....',
    '.....gGGGGg.....',
    '.....gGGGGg.....',
    '......gGGg......',
    '......gGGg......',
    '.......gg.......',
    '.......dd.......',
]
# Turquoise lines on the suit: in from each side under the chest piece and down to the belt.
LINES = [
    'A..............A',
    'AA............AA',
    'aAA..........AAa',
    '.aAA........AAa.',
    '..aA........Aa..',
    '...A........A...',
    '...a........a...',
]
# The back: a green yoke across the shoulders with a point between the shoulder blades, and a line down each side.
YOKE = [
    'qqGGGGGGGGGGGGqq',
    'GGGGGGGGGGGGGGGG',
    'gGGGGGGGGGGGGGGg',
    '.gGGGGGGGGGGGGg.',
    '..ggGGGGGGGGgg..',
    '....ggGGGGgg....',
    '......gGGg......',
    '.......gg.......',
]
BACK_LINES = [
    '..AAA......AAA..',
    '..A..........A..',
    '..A..........A..',
    '..A..........A..',
    '..A..........A..',
    '..A..........A..',
    '..a..........a..',
    '..a..........a..',
    '..a..........a..',
    '..a..........a..',
]


def body(c):
    b = c['body']
    for p in b.surface():
        b.set(*p, suit(*p))
    art(b, 'front', LINES, K, at=(0, 10))
    art(b, 'front', CHEST, K, depth=1)
    art(b, 'back', YOKE, K, depth=1)
    art(b, 'back', BACK_LINES, K, at=(0, 7))
    # the belt: dark all round, a pouch either side, a steel buckle
    ring(b, (18, 21), K['L'])
    b.paint(lambda x, y, z: y in (20, 21) and not b.inside(x, y, z), K['l'])
    for xs in ((-8, -5), (4, 7)):
        b.fill(xs, (17, 22), -6, K['L'])
        b.fill(xs, (21, 22), -6, K['l'])
        b.fill(xs, 17, -6, K['V'])
    b.fill((-3, 2), (18, 21), -6, K['B'])
    b.fill((-3, 2), (20, 21), -6, K['b'])
    b.fill((-2, 1), 18, -6, K['B'])


# ---------------------------------------------------------------------- arms

def arm(c, side):
    a = c[side]
    out = -1 if side == 'right_arm' else 1
    xo, xi = (a.x0, a.x1) if out < 0 else (a.x1, a.x0)       # outermost and innermost columns of the arm

    def body_side(x, y, z):
        return (x - xi) * -out > 0

    for p in a.surface():
        a.set(*p, suit(*p))
    a.paint(lambda x, y, z: 15 <= y <= 16, K['F'])            # the wrist, bare between sleeve and glove
    a.paint(lambda x, y, z: y == 16, K['f'])
    a.paint(lambda x, y, z: y >= 17, K['u'])                  # the glove
    # pauldron: a camouflage block overhanging the shoulder, a narrower step under it, a steel bar across its face
    for x in range(min(xi, xo + 2 * out), max(xi, xo + 2 * out) + 1):
        for z in range(-6, 6):
            for y in range(-6, 4):
                if a.inside(x, y, z):
                    continue
                beyond, far = (x - xo) * out, max(-5 - z, z - 4)
                if y == -6 and (beyond > 1 or far > 0):
                    continue                                  # the top is stepped in
                if y >= 0 and (beyond > 1 or far > 0):
                    continue                                  # so is the lower step
                if far > 0 and beyond > 1:
                    continue
                col = camo(x, y, z)
                if y == -6:
                    col = K['q']
                if y in (-1, 0) and (beyond >= 1 or far >= 0):
                    col = K['B'] if y == -1 else K['b']       # the steel bar
                if y == 3:
                    col = K['d']
                a.set(x, y, z, col)
    # a camouflage band round the forearm with a steel guard on its outer side
    for y in range(10, 14):
        for x in range(a.x0 - 1, a.x1 + 2):
            for z in range(a.z0 - 1, a.z1 + 2):
                if a.inside(x, y, z) or body_side(x, y, z):
                    continue
                a.set(x, y, z, camo(x, y + 40, z) if y < 13 else K['d'])
    for y in range(9, 13):
        for z in range(-2, 2):
            a.set(xo + 2 * out, y, z, K['B'] if y < 11 else K['b'])
    a.fill(xo + out, (8, 9), (-3, 2), K['b'])


# ---------------------------------------------------------------------- legs

# The front of his right leg, as you face him (his outer side at the left): a turquoise slash across the thigh, and
# camouflage on the shin under the knee pad.
SHIN = [
    '........',
    'A.......',
    'AA......',
    'aAA.....',
    '.aAA....',
    '..aAA...',
    '...aA...',
    '........',
    '........',
    '........',
    '........',
    '........',
    '........',
    '........',
    'GGq.....',
    'gGGG....',
    'GgGGg...',
    'gGGgG...',
    'GGgG....',
    'dGG.....',
]


def leg(c, side):
    l = c[side]
    out = -1 if side == 'right_leg' else 1
    xo = l.x0 if out < 0 else l.x1
    xin = xo - 7 * out                                        # the innermost column of this leg
    for p in l.surface():
        l.set(*p, suit(*p))
    art(l, 'front', SHIN if out < 0 else [r[::-1] for r in SHIN], K)
    # a camouflage band across the back of the knee and round the outside
    for y in range(12, 16):
        for z in range(-1, 4):
            l.set(xo, y, z, camo(xo, y, z))
        for x in range(-4, 4):
            l.set(x, y, 3, camo(x, y, 3))
    # a green slash down the outside of the thigh, and a patch behind the hip
    for y in range(0, 9):
        for z in range(-3, 4):
            if 1 <= y - (3 - z) // 2 <= 4:
                l.set(xo, y, z, K['G' if (y + z) % 5 else 'q'])
        if 1 <= y <= 6:
            for i in range(3 if y < 4 else 2):
                l.set(xo - i * out, y, 3, K['A' if y < 3 else 'G'])
    # knee pad: a steel block two voxels proud, broad over the knee and narrow down the shin, its corners cut
    for y, half in ((7, 2), (8, 3), (9, 3), (10, 3), (11, 3), (12, 2), (13, 2), (14, 2)):
        for x in range(-half, half):
            l.set(x, y, -5, K['b'])
            if y in (7, 14) or x in (-3, 2):
                continue
            l.set(x, y, -6, K['B'] if y < 11 else K['b'])
    # boots: black, with a steel cap over the toe and a dark sole; a gap is left between the two feet
    for x in range(-5, 5):
        for z in range(-6, 5):
            if l.inside(x, 20, z) or x == xin + out or (x - xo) * out > 1:
                continue
            if x == xin and z > -5:
                continue
            toe = z == -6
            if toe and x in (xin, xo + out):
                continue
            for y in range(18, 24):
                if toe and y < 20:
                    continue
                col = 'u' if y >= 22 else 'V' if y == 18 else 'U'
                if z <= -5 and 20 <= y < 22:
                    col = 'B' if y == 20 else 'b'             # the steel cap
                l.set(x, y, z, K[col])
    l.paint(lambda x, y, z: y >= 22, K['u'])


# ---------------------------------------------------------------------- finer details, at quarter-pixel voxels

def star(put, cx, cy, up, down, across):
    """A slim four-point star centred on column cx: a long ray down, a shorter one up, one to each side, each
    tapering to a point. put(x, y, colour letter)."""
    for y in range(cy - up, cy + down + 1):
        d = abs(y - cy)
        half = 2 if d < 3 else 1 if d < 6 else 0
        for x in range(cx - half, cx + half + 1):
            put(x, y, 'W' if x == cx else 'A' if x < cx else 'a')    # a white ridge between two turquoise faces
    for x in range(cx - across, cx + across + 1):
        d = abs(x - cx)
        half = 1 if d < 4 else 0
        for y in range(cy - half, cy + half + 1):
            if d > 2:
                put(x, y, 'A' if y < cy or y == cy and x < cx else 'a')
    for x in (cx - 1, cx + 1):
        put(x, cy, 'w')


def details(c):
    b = c['body']

    def on_chest(x, y, ch):
        z = min(p[2] for p in b.vox if p[0] == x and p[1] == y)
        b.set(x, y, z - 1, K[ch])

    def on_back(x, y, ch):
        z = max(p[2] for p in b.vox if p[0] == x and p[1] == y)
        b.set(x, y, z + 1, K[ch])
    star(on_chest, 0, 13, 8, 14, 7)
    star(on_back, 0, 11, 7, 16, 7)


def build():
    c = Costume('exodus')
    head(c)
    body(c)
    arm(c, 'right_arm')
    arm(c, 'left_arm')
    leg(c, 'right_leg')
    leg(c, 'left_leg')
    c = c.upsample(2)
    details(c)
    return c
