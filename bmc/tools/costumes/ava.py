"""Ava, drawn from her reference sheet (ref/ava_sheet.png) in its own style: big cubes in flat colours, stepped in
depth, with fine detail only where the sheet has it.

Long black hair with blonde sweeping down her left temple and a blonde lock at her right cheek, square black glasses
over purple eyes, a thin gold crown set round her hair with a post at each corner and an ornament at the front, a
thick purple scarf falling in a bib fastened with a gold ring, steel pauldrons trimmed in gold, a black bodice with
gold filigree, quilted purple sleeves with steel and gold bracers, purple skirt panels edged in gold over black legs,
gold-cuffed boots, and a long purple cape under a short capelet.

Coordinates are in half-pixel voxels; see savior.py for the boxes. Most shapes are whole-pixel cubes (2 voxels). The
costume is then upsampled to quarter-pixel voxels and details() adds the few things finer than that: the ring on
her scarf and the carving on the crown's ornament."""
from voxel import Costume, art, ring, slab, hashed

K = {
    # hair: black (hollow, main, lit) and blonde (shade, main, lit)
    'k': '#16121b', 'h': '#231d2a', 'i': '#352c40',
    'b': '#d3ab7b', 'B': '#e3bf8f', 'N': '#f2d8ae',
    # face and glasses
    'F': '#e8ab85', 'f': '#d99b79', 'L': '#f1b995', 'r': '#e69d84',
    'X': '#131017', 'W': '#f3effa', 'w': '#cfc6e0', 'P': '#8f33cc', 'p': '#4d1378', 'Q': '#c184ee',
    # purple cloth: lit, main, shade, deep
    'R': '#8a2bb2', 'V': '#6c1792', 'v': '#4f1070', 'u': '#370b4f',
    # black armour and steel
    'K': '#231d2a', 'D': '#17131c', 'E': '#372e42', 'T': '#8a8096', 'S': '#685d74', 's': '#4b4156',
    # gold
    'Z': '#e6b468', 'Y': '#c48d47', 'y': '#8f5f2e',
}

# ---------------------------------------------------------------------- head

FACE = [
    'hhhhhhhhhhhhhhhh',
    'hhhhhhhhhhhhhhhh',
    'hhhhhhhhhhhhhhhh',
    'hhhhhhhhhhhhhhhh',
    'hhhhhhhhffffffff',   # the forehead, in the fringe's shadow
    'hhhhhhffFFFLLFFF',
    'ffffFFFFLLLLFFFf',
    'fFFFFFFLLFFFFFFf',
    'FFWWPPFLLFPPWWFF',   # eyes: white outside, purple inside
    'FFWWPPFLLFPPWWFF',
    'FFWWPPFFFFPPWWFF',
    'fFFFFFFFFFFFFFFf',
    'fFrrFFFLLFFFrrFf',   # a little colour in the cheeks, light on the nose
    'fFrrFFFFFFFFrrFf',
    'ffFFFFFFFFFFFFff',
    'fffFFFFFFFFFFfff',   # the jaw in shade
]
# square frames, half a pixel proud of the face, with a bridge and an arm back to each ear
GLASSES = [
    '.XXXXXX..XXXXXX.',
    'XX....XXXX....XX',
    '.X....X..X....X.',
    '.X....X..X....X.',
    '.XXXXXX..XXXXXX.',
]

# The hair: pixel-sized cubes standing one or two pixels out from the head, in clumps. Each map says how far a cube
# stands out (in half pixels); its shade follows from that. The top row of every side is one pixel thick, so the crown
# sits round it. On top (back of the head first, her right at the left), with a ring overhanging all round.
TOP_T = ['0222222220',
         '2222222222',
         '2224422222',
         '2244442222',
         '2244444222',
         '2224444222',
         '2222442222',
         '2222222222',
         '2222222222',
         '0222222220']
TOP_S = ['..........'] * 10
# The fringe (as you face her): swept across from her left to her right, blonde where it starts.
FRINGE_T = ['22222222',
            '44424442',
            '44444022',
            '42200002']
FRINGE_S = ['......BB',
            '......BB',
            '......BB',
            '.......B']
# Her right side and her left: the front of the head at the left of each row, with a column beyond each corner.
RIGHT_T = ['2222222220',
           '4444222222',
           '4442442442',
           '2442442442',
           '2442444242',
           '2442244242',
           '2444244442',
           '0224424420']
RIGHT_S = ['..........',
           '..........',
           '..........',
           '..........',
           'BB........',
           'BBB.......',
           'BBB.......',
           '.BB.......']
LEFT_T = ['2222222220',
          '2444222222',
          '2442442442',
          '4244244442',
          '4424244242',
          '4244244242',
          '2424424442',
          '0224424420']
LEFT_S = ['BBB.......',
          'BBBB......',
          'BBBB......',
          'BBBBB.....',
          'BBBB......',
          'BBBB......',
          'BBB.......',
          '.BB.......']
BACK_T = ['22222222',
          '22222222',
          '44244424',
          '44244424',
          '44424424',
          '24424442',
          '24424442',
          '24442442']
BACK_S = ['........'] * 8


def hair(bone, face, thick, blonde, at=(0, 0), black={'2': 'k', '4': 'h'}):
    gold = {'2': 'b', '4': 'B'}
    colours = [''.join('.' if t == '0' else (gold if s == 'B' else black)[t] for t, s in zip(tr, sr))
               for tr, sr in zip(thick, blonde)]
    slab(bone, face, thick, colours, K, at=at)


def head(c):
    h = c['head']
    h.base(K['h'])
    art(h, 'front', FACE, K)
    rows = ['FFFFFFhhhhhhhhhh'] * 3 + ['FFFFffhhhhhhhhhh'] * 3 + ['FFffffhhhhhhhhhh'] * 2
    art(h, 'right', rows, K, at=(0, 8))
    art(h, 'left', [r[::-1] for r in rows], K, at=(0, 8))
    art(h, 'front', GLASSES, K, depth=1, at=(0, 7))
    art(h, 'right', ['XXXXXX'], K, depth=1, at=(-1, 8))
    art(h, 'left', ['XXXXXX'], K, depth=1, at=(11, 8))
    with h.group('hair'):
        hair(h, 'top', TOP_T, TOP_S, at=(-1, -1), black={'2': 'h', '4': 'i'})
        hair(h, 'front', FRINGE_T, FRINGE_S)
        hair(h, 'right', RIGHT_T, RIGHT_S, at=(-1, 0))
        hair(h, 'left', LEFT_T, LEFT_S, at=(-1, 0))
        hair(h, 'back', BACK_T, BACK_S)
        # and it hangs on down her back, past the shoulders, ragged at the ends
        for y in range(0, 7):
            half = 8 if y < 2 else 7 if y < 4 else 5 if y < 6 else 3
            for x in range(-half, half):
                deep = 4 if (x // 2 + y // 2) % 3 else 2
                if y >= 4 and deep == 2 and abs(x + 0.5) > 3:
                    continue
                for z in range(6, 8 + deep):
                    h.set(x, y, z, K['h'] if z < 10 else K['k'] if deep == 4 else K['h'])
        crown(c)


def crown(c):
    """A thin gold band round her hair at the top of her head, a step lower behind her ears, with a post at each
    corner and a taller ornament at the front."""
    h = c['head']

    def rows(z):
        return (-16, -15) if z < -2 else (-14, -13)
    for x in range(-11, 11):
        for z in range(-11, 11):
            if x not in (-11, 10) and z not in (-11, 10):
                continue
            y0, y1 = rows(z)
            h.set(x, y0, z, K['Z'])
            h.set(x, y1, z, K['Y'])
            if z in (-3, -2):                                 # where the band steps down
                for y in range(-16, -12):
                    h.set(x, y, z, K['Z'] if y == -16 else K['Y'])
    for px in (-11, 9):
        for pz in (-11, 9):
            y0 = rows(pz)[0]
            for x in (px, px + 1):
                for z in (pz, pz + 1):
                    for y in range(y0 - 4, y0 + 2):
                        h.set(x, y, z, K['Z'] if y < y0 - 2 else K['Y'])
    # the ornament: a diamond on the band with a spike above it
    for y, half in ((-22, 1), (-21, 1), (-20, 1), (-19, 1), (-18, 1), (-17, 2), (-16, 2), (-15, 2), (-14, 1)):
        for x in range(-half, half):
            h.set(x, y, -12, K['Z'] if y < -16 else K['Y'] if y < -14 else K['y'])
            h.set(x, y, -11, K['Y'])
    # and a smaller one at the back
    for y, half in ((-17, 1), (-16, 1), (-15, 2), (-14, 2), (-13, 2), (-12, 1)):
        for x in range(-half, half):
            h.set(x, y, 10, K['Y'])
            h.set(x, y, 11, K['Z'] if y < -14 else K['Y'] if y < -12 else K['y'])


# ---------------------------------------------------------------------- body

BODICE = [
    'KKKKKKKKKKKKKKKK',
    'KKKKKKKKKKKKKKKK',
    'KKKKKKKKKKKKKKKK',
    'KKKKKKKKKKKKKKKK',
    'KKKKKKKKKKKKKKKK',
    'YKKKKKKKKKKKKKKY',
    'uYYKKKKKKKKKKYYu',   # gold filigree: a stepped V from the shoulders in to the breastbone
    'uuYYKKKKKKKKYYuu',
    'uuKYYKKKKKKYYKuu',
    'uYKKYYKKKKYYKKYu',   # and a lower line meeting it, over black
    'uYYKKYYKKYYKKYYu',
    'uuYYKKYYYYKKYYuu',
    'uuuYYKvYYvKYYuuu',
    'uuuuYVVYYVVYuuuu',   # the corset: a purple panel between two gold lines, the V's point running down it
    'uuuuYVVYYVVYuuuu',
    'uuuuYVVyyVVYuuuu',
    'uuuYYVVVVVVYYuuu',
    'YYYYVVVVVVVVYYYY',   # the waist: a gold band dipping to a point, the skirt beginning under it
    'yyYYYVVVVVVYYYyy',
    'VVVVYYYVVYYYVVVV',
    'VVVVVVYYYYVVVVVV',
    'VVVVVVvYYvVVVVVV',
    'VVVVVVVVVVVVVVVV',
    'vVVVVVVVVVVVVVVv',
]


def body(c):
    b = c['body']
    b.base(K['K'])
    art(b, 'front', BODICE, K)
    art(b, 'back', ['KKKKKKKKKKKKKKKK'] * 17 + ['YYYYYYYYYYYYYYYY'] + ['VVVVVVVVVVVVVVVV'] * 6, K)
    for side in ('right', 'left'):
        art(b, side, ['YYYYYYYY'] + ['VVVVVVVV'] * 6, K, at=(0, 17))
    scarf(c)


def scarf(c):
    """A thick purple roll under her chin, two pixels proud of the chest and hollow at the top where the neck goes
    in, with a stepped bib below it; and a band of it across the back."""
    b = c['body']
    for x in range(-8, 8):
        for y in range(0, 3):
            hollow = -4 <= x <= 3 and y < 2
            for z in range(-8, -4):
                if hollow and z < -5:
                    continue
                b.set(x, y, z, K['u' if hollow else 'R' if y < 2 else 'V'])
        for z in range(4, 7):
            for y in range(0, 4):
                b.set(x, y, z, K['V' if y < 3 else 'v'])
    b.fill((-4, 3), 2, (-8, -5), K['R'])
    for (x0, x1), (y0, y1) in (((-7, 6), (3, 5)), ((-5, 4), (6, 7)), ((-3, 2), (8, 9))):
        b.fill((x0, x1), (y0, y1), (-6, -5), K['V'])
        b.fill((x0, x0 + 1), y1, (-6, -5), K['v'])
        b.fill((x1 - 1, x1), y1, (-6, -5), K['v'])
    b.fill((-3, 2), 9, (-6, -5), K['v'])


# ---------------------------------------------------------------------- arms

def arm(c, side):
    a = c[side]
    out = -1 if side == 'right_arm' else 1
    xo, xi = (a.x0, a.x1) if out < 0 else (a.x1, a.x0)       # outermost and innermost columns of the arm

    def body_side(x, y, z):
        return (x - xi) * -out > 0

    # a quilted sleeve: pixel-sized patches of deep purple, black and a brighter purple
    for (x, y, z) in a.surface():
        pick = hashed(x // 2, y // 2, z // 2, 5) % 10
        a.set(x, y, z, K['u'] if pick < 5 else K['K'] if pick < 8 else K['v'])
    a.paint(lambda x, y, z: y >= 18, K['D'])                  # the glove
    # pauldron: a steel block a pixel proud of the shoulder, a narrower step under it, then gold
    for x in range(min(xi, xo + 2 * out), max(xi, xo + 2 * out) + 1):
        for z in range(-6, 6):
            for y in range(-5, 5):
                if a.inside(x, y, z):
                    continue
                beyond, far = (x - xo) * out, max(-5 - z, z - 4)
                if y == -5 and (beyond > 1 or far > 0):
                    continue                                  # the top is stepped in
                if y >= 1 and (beyond > 1 or far > 1):
                    continue                                  # so is everything under the block
                if far > 1 and beyond > 1:
                    continue
                col = 'T' if y < -3 else 'S' if y < 1 else 's' if y < 3 else 'Y'
                a.set(x, y, z, K[col])
    # a gold band, a steel bracer and a gold cuff round the forearm
    ring(a, (11, 12), K['Y'], skip=body_side)
    ring(a, (13, 15), K['S'], skip=body_side)
    a.paint(lambda x, y, z: y == 13 and not a.inside(x, y, z), K['T'])
    ring(a, (16, 17), K['Y'], skip=body_side)
    a.paint(lambda x, y, z: y == 11 and not a.inside(x, y, z), K['Z'])


# ---------------------------------------------------------------------- legs

# The skirt over her right leg, as you face her: a purple panel over the hip with a stepped gold edge, and beside it a
# long strip hanging down the inside of the thigh, gold down one edge and at the tip. The black shows between them.
PANEL = [
    'VVVYYVVV',
    'VVVVYVVV',
    'VVVVYVYV',
    'VVVVYVY.',
    'VVVYYVY.',
    'VVVY.VY.',
    'VVYY.VY.',
    'YYY.VVY.',
    'Yy..VVY.',
    'Y...VvY.',
    '....VvY.',
    '....VvY.',
    '....VvY.',
    '....YYY.',
    '....yYy.',
]


def leg(c, side):
    l = c[side]
    out = -1 if side == 'right_leg' else 1
    xo = l.x0 if out < 0 else l.x1
    xin = xo - 7 * out
    l.base(K['K'])
    l.paint(lambda x, y, z: (x // 2 + y // 2 + z // 2) % 5 == 0, K['D'])
    art(l, 'front', PANEL if out < 0 else [r[::-1] for r in PANEL], K, depth=1)
    # the skirt goes on round the outside of the hip and behind
    for y in range(0, 9):
        for z in range(-4, 5):
            if y < (9 if z < 0 else 7 if z < 3 else 5):
                l.set(xo + out, y, z, K['V'] if y < 7 else K['Y'])
    art(l, 'back', ['VVVVVVVV'] * 4 + ['YYYYYYYY'], K)
    # boots: black, a stepped gold cap over the toe, a black sole; a gap is left between the two feet
    for x in range(-5, 5):
        for z in range(-6, 5):
            if l.inside(x, 20, z) or x == xin + out or (x - xo) * out > 1:
                continue
            if x == xin and z > -5:
                continue
            toe = z == -6
            if toe and x in (xin, xo + out):
                continue
            for y in range(17, 24):
                if toe and y < 20:
                    continue
                col = 'D' if y >= 22 else 'E' if y == 17 else 'K'
                if y < 22 and z <= -5:
                    if y >= 19:
                        col = 'Z' if y == 19 or toe and y == 20 else 'Y'
                    elif (x - xo) * out < -2:
                        col = 'Z' if y == 17 else 'Y'
                l.set(x, y, z, K[col])
    l.paint(lambda x, y, z: y >= 22, K['D'])


# ---------------------------------------------------------------------- cape

def cape(c):
    """Seen from behind (column 0 at the viewer's left): long purple in broad folds, lighter down the middle, widening
    as it falls to a ragged hem; over the top of it, the short capelet her scarf makes across the shoulders."""
    fold = 'uvVVvVVRVVVVRVVvVVvu'
    W = c.cape_w
    for row in range(44):
        inset = 3 if row < 10 else 2 if row < 20 else 1 if row < 30 else 0
        for col in range(inset, W - inset):
            edge = min(col, W - 1 - col)
            end = 43 if edge >= 8 else 40 if edge >= 5 else 42 if edge >= 2 else 38
            if row > end:
                continue
            ch = fold[col]
            if col in (inset, W - 1 - inset):
                ch = 'u'
            if row >= end - 1:
                ch = 'v' if ch != 'u' else 'u'
            c.cape(col, row, 0, K['u'])
            c.cape(col, row, 1, K[ch])
    for row in range(0, 8):
        half = 9 if row < 5 else 7 if row < 7 else 4
        for col in range(10 - half, 10 + half):
            last = row in (4, 6, 7) and not (10 - (7 if row == 4 else 4 if row == 6 else 0) <= col < 10 + (7 if row == 4 else 4 if row == 6 else 0))
            c.cape(col, row, 2, K['v'] if last or row == 7 else K['R'] if row < 2 else K['V'])
            if row < 3:
                c.cape(col, row, 3, K['R'] if row < 2 else K['V'])


# ---------------------------------------------------------------------- finer details, at quarter-pixel voxels

CLASP = [
    '...ZZZZ...',
    '.ZZ....ZZ.',
    '.ZY....YZ.',
    'Z..Y..Y..Y',
    'Z...YY...Y',
    'Z...YY...Y',
    'Z..Y..Y..Y',
    '.ZY....YY.',
    '.YY....YY.',
    '...YYYY...',
]
KNOT = [
    '..ZZ..',
    '.ZyyZ.',
    'ZyZZyY',
    'ZyZYyY',
    '.YyyY.',
    '..YY..',
]


def details(c):
    h, b = c['head'], c['body']

    def proud(bone, rows, x0, y0):
        # stand each cell one quarter-pixel proud of whatever is there
        for j, line in enumerate(rows):
            for i, ch in enumerate(line):
                if ch == '.':
                    continue
                x, y = x0 + i, y0 + j
                z = min(p[2] for p in bone.vox if p[0] == x and p[1] == y)
                bone.set(x, y, z - 1, K[ch])
    proud(b, CLASP, -5, 7)
    with h.group('hair'):
        proud(h, KNOT, -3, -35)


def build():
    c = Costume('ava')
    head(c)
    body(c)
    arm(c, 'right_arm')
    arm(c, 'left_arm')
    leg(c, 'right_leg')
    leg(c, 'left_leg')
    cape(c)
    c = c.upsample(2)
    details(c)
    return c
