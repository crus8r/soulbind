"""Ava, drawn from her reference sheet (ref/ava_sheet.png) as pixel art: half-pixel, with the head at quarter-pixel.

Black hair with blonde sweeping down the side of her face, square black glasses over purple eyes, a black crown with a
gold band, gold corner posts and a gold knot at the front, a thick purple cowl fastened with a gold ring, steel
pauldrons trimmed in gold, a black bodice with gold filigree, purple and gold panels over the legs, gold-cuffed
boots, and a long purple cape.

Coordinates are in half-pixel voxels (voxel.R = 2); see savior.py for the boxes."""
from voxel import Costume, CAPE_W, art, ring, decal, hashed

K = {
    # hair
    'k': '#141119', 'h': '#241e2b', 'H': '#352d3f', 'j': '#4a3f55',
    'b': '#b89668', 'B': '#dcb790', 'N': '#f0d3a9',
    # face and glasses
    'F': '#e5a781', 'f': '#cf8f6b', 'n': '#b9775a',
    'X': '#100d13', 'P': '#8a2fc4', 'p': '#57127f', 'Q': '#b56ee6', 'W': '#f2eef7',
    # purple cloth
    'R': '#7a1fa0', 'V': '#5f0b7d', 'v': '#45115d', 'w': '#2e0a40',
    # black armour and steel
    'K': '#241d2b', 'D': '#16121b', 'E': '#3c3348', 'S': '#53465c', 's': '#3e3447', 'T': '#71667d',
    # gold
    'Z': '#dba65e', 'Y': '#b1763a', 'y': '#80522a',
    # the crown's velvet
    'G': '#5d4c72', 'g': '#44385a',
}


def head(c):
    h = c['head']
    h.base(K['h'])
    art(h, 'front', [
        'hhhhhhhhhhhhhhhh',
        'hhhhhhhhhhhhhhhh',
        'hhhhhhhhhhhhhhhh',
        'hhhhhhhhhBBBBBBB',
        'hhhhhhhhBBBBBNBB',
        'hhhhhhFFFBBBBBBB',
        'hhhFFFFFFFFBBBNB',
        'hhFFFFFFFFFFFBBB',
        'hXXXXXXXXXXXXXXB',
        'hXWQPpXFFXpPQWXB',
        'bXWPPpXFFXpPPWXB',
        'bXQPppXFFXppPQXB',
        'bXXXXXXFFXXXXXXB',
        'bFFFFFFFFFFFFFFb',
        'bFFFFFFnnFFFFFFF',
        'FFFFFFFFFFFFFFFF',
    ], K)
    # the fringe stands out from the brow
    art(h, 'front', [
        'hHhhHhhhhBBNBBBB',
        'hhhHhhhhBBBBBBNB',
        'hhhhhhhhBBNBBBBB',
        'hhhhhhhhhBBBBBBB',
        'hhhhhhhhBBBBBNBB',
        'hHhhhh...BBBBBBB',
        'hhh........BBBNB',
        'hh...........BBB',
    ], K, depth=1)
    # sides: blonde over the front half, black behind; the back and top black
    for side in ('right', 'left'):
        art(h, side, ['hhhhhhhhhhhhhhhh'] * 6 + ['BBBBBhhhhhhhhhhh'] * 8 + ['bbbbhhhhhhhhhhhh'] * 2, K)
    hair(c)
    crown(c)


def hair(c):
    """Black hair over the top and back, falling to the nape; blonde locks hanging beside the face."""
    h = c['head']

    def black(x, y, z):
        n = hashed(x // 2, y // 3, z // 2) % 9
        return K['H'] if n == 0 else K['k'] if n < 3 else K['h']
    for x in range(-8, 8):
        for z in range(-8, 8):
            h.set(x, -17, z, black(x, -17, z))
    for z in range(-8, 10):
        for y in range(-16, 0):
            low = -9 if z < -2 else -1
            if y > low:
                continue
            for xs, side in ((-9, -1), (8, 1)):
                h.set(xs, y, z, black(xs, y, z))
    for x in range(-9, 9):
        for y in range(-17, 0):
            t = 2 if y < -4 else 1
            for k in range(t):
                h.set(x, y, 8 + k, black(x, y, 8 + k))
    # chunky locks over the back
    for (x, y) in ((-7, -10), (-3, -6), (1, -12), (4, -5), (-6, -3), (2, -2)):
        for dx in (0, 1, 2):
            for dy in (0, 1, 2):
                h.set(x + dx, y + dy, 10, black(x + dx, y + dy, 10))
    # blonde: on her right a lock below the black, beside the glasses; on her left a full fall from the crown to the
    # jaw, two voxels thick, in long strands
    def blonde(y, z, edge):
        if edge:
            return K['b']
        return K['N'] if (z + 2 * (y // 3)) % 5 == 0 else K['B']
    for y in range(-7, -1):
        for z in range(-9, -3):
            h.set(-9, y, z, blonde(y, z, y == -2))
            if y > -6:
                h.set(-10, y, z, blonde(y, z, z == -9 or y == -2))
    for y in range(-14, -1):
        for z in range(-9, 0):
            if y > -4 and z > -5:
                continue
            h.set(8, y, z, blonde(y, z, z == 0 or y == -2))
            if y >= -12 and z <= -3:
                h.set(9, y, z, blonde(y, z, z == -3 or y == -2))


def crown(c):
    """A black band with a gold base and rim, gold posts at the corners and a gold knot rising at the front."""
    h = c['head']
    for x in range(-9, 9):
        for z in range(-9, 9):
            if -8 <= x <= 7 and -8 <= z <= 7:
                continue
            h.set(x, -14, z, K['y'])
            h.set(x, -15, z, K['Y'])
            h.set(x, -16, z, K['Z'])
            h.set(x, -17, z, K['K'])
            h.set(x, -18, z, K['E'])
    # gold posts at the corners, rising above the band
    for (x, z) in ((-9, -9), (-8, -9), (-9, -8), (7, -9), (8, -9), (8, -8), (-9, 7), (-9, 8), (-8, 8), (8, 7), (8, 8), (7, 8)):
        for y in range(-21, -16):
            h.set(x, y, z, K['Z'] if y == -21 else K['Y'])
    # lower black points midway along the sides and back, edged in gold
    for (x, z) in ((-9, -1), (-9, 0), (8, -1), (8, 0), (-1, 8), (0, 8)):
        h.set(x, -19, z, K['K'])
        h.set(x, -20, z, K['Y'])
    # the knot at the front
    art(h, 'front', [
        '.......ZZ.......',
        '.......YY.......',
        '......YZZY......',
        '.....YZyyZY.....',
        '......YyyY......',
        '.....YyZZyY.....',
        '......YZZY......',
        '.......YY.......',
        '.......yy.......',
    ], K, depth=2, at=(0, -6))


def cowl(c):
    """The cowl: a thick purple roll round the neck and over the shoulders, falling in a rounded bib at the front,
    fastened with a gold ring crossed by an X."""
    b = c['body']
    for x in range(-10, 10):
        for z in range(-9, 10):
            if -8 <= x <= 7 and -8 <= z <= 7:
                continue
            for y in (-3, -2, -1):
                if z < -5:
                    continue          # nothing beside or across her face: the cowl wraps behind the jaw and the back
                b.set(x, y, z, K['R'] if y == -3 and (x + z) % 3 == 0 else K['V'] if y < -1 else K['v'])
    for x in range(-9, 9):
        for z in range(-5, 5):
            if not b.inside(x, -1, z):
                b.set(x, -1, z, K['V'])
    art(b, 'front', [
        '.vVVVVVVVVVVVVv.',
        '.VVVVVVVVVVVVVV.',
        '.VVVVVVVVVVVVVV.',
        '.RVVVVVVVVVVVVR.',
        '.VVvVVVVVVVVvVV.',
        '..VVvVVVVVVvVV..',
        '..vVVVVVVVVVVv..',
        '....vvVVVVvv....',
    ], K, depth=1, at=(0, 0))
    art(b, 'front', [
        '.....YYYYYY.....',
        '....YZ....ZY....',
        '....Y.Z..Z.Y....',
        '....Y..ZZ..Y....',
        '....Y.Z..Z.Y....',
        '....YZ....ZY....',
        '.....YYYYYY.....',
    ], K, depth=2, at=(0, 1))


def body(c):
    b = c['body']
    b.base(K['K'])
    art(b, 'front', [
        'KKKKKKKKKKKKKKKK',
        'KKKKKKKKKKKKKKKK',
        'KKKKKKKKKKKKKKKK',
        'KKKKKKKKKKKKKKKK',
        'KKKKKKKKKKKKKKKK',
        'KKKKKKKKKKKKKKKK',
        'KKKKKKKKKKKKKKKK',
        'KKEEEKKKKKKEEEKK',
        'KEEEEEKKKKEEEEEK',
        'KEEKKEKKKKEKKEEK',
        'KEKKKKKKKKKKKKEK',
        'KKKKKKKKKKKKKKKK',
        'KKKKKKKKKKKKKKKK',
        'KKKKKKKKKKKKKKKK',
        'KKvvvYKKKKYvvvKK',
        'KKvvvYKKKKYvvvKK',
        'KKvvvYKKKKYvvvKK',
        'KKvvvYKKKKYvvvKK',
        'KKvvvYKKKKYvvvKK',
        'KKYYYYVVVVYYYYKK',
        'KKVVVYYVVYYVVVKK',
        'KKVVVVYVVYVVVVKK',
        'KKVVVVVYYVVVVVKK',
        'KKVVVVVVVVVVVVKK',
    ], K)
    # the bust, rounded, one voxel proud
    art(b, 'front', [
        '..EEEE....EEEE..',
        '.EEKKKE..EKKKEE.',
        '.EKKKKK..KKKKKE.',
        '.KKKKKK..KKKKKK.',
        '..KKKK....KKKK..',
    ], K, depth=1, at=(0, 7))
    # gold filigree: a stepped V from the shoulders to the waist, a crest at the top, curls under the bust
    decal(b, 'front', [
        '..Y..........Y..',
        '...Y...YY...Y...',
        '....Y.YZZY.Y....',
        '.....Y.YY.Y.....',
        '.....YY..YY.....',
        '.Y....Y..Y....Y.',
        '..Y....YY....Y..',
        '.......YY.......',
        '.......YY.......',
        '.......YY.......',
        '.......YY.......',
        '.......YY.......',
    ], K, at=(0, 6))
    cowl(c)


def arm(c, side):
    a = c[side]
    right = side == 'right_arm'
    out = -1 if right else 1
    xo, xi = (a.x0, a.x1) if right else (a.x1, a.x0)
    inner = lambda x, y, z: (x - xi) * -out > 0
    a.base(K['v'])
    # a purple sleeve, lighter down the front, black where it faces the body, behind, and at the hand
    a.paint(lambda x, y, z: z == a.z0 and x == xo - out, K['V'])
    a.paint(lambda x, y, z: x == xi or z == a.z1 or y >= 18, K['K'])
    a.paint(lambda x, y, z: 6 <= y <= 11 and z == a.z0 and x == xi - out * 0, K['K'])
    # steel pauldron with a gold rim, a little wider at the outside
    ring(a, (-4, 1), K['S'], skip=inner)
    for y in range(-4, 2):
        for z in range(a.z0, a.z1 + 1):
            a.set(xo + 2 * out, y, z, K['S'] if y > -4 else K['T'])
    for x in range(min(xo, xi) - 1, max(xo, xi) + 2):
        if inner(x, 0, 0):
            continue
        for z in range(a.z0 - 1, a.z1 + 2):
            a.set(x, -5, z, K['T'])
    a.paint(lambda x, y, z: y == -4 and not a.inside(x, y, z), K['T'])
    a.paint(lambda x, y, z: y == 1 and not a.inside(x, y, z), K['s'])
    ring(a, (2, 3), K['Y'], skip=inner)
    a.paint(lambda x, y, z: y == 3 and not a.inside(x, y, z), K['y'])
    # a gold band at the elbow, a steel guard down the outside of the forearm, gold at the wrist
    ring(a, (13, 15), K['Y'], skip=inner)
    a.paint(lambda x, y, z: y == 13 and not a.inside(x, y, z), K['Z'])
    for y in range(16, 19):
        for z in range(a.z0, a.z1 + 1):
            a.set(xo + out, y, z, K['S'] if y < 18 else K['s'])
    ring(a, (18, 18), K['Y'], skip=inner)


def leg(c, side):
    l = c[side]
    l.base(K['K'])
    right = side == 'right_leg'
    l.paint(lambda x, y, z: z == l.z1 or (x == (l.x1 if right else l.x0)), K['D'])
    # the panels of her skirt hang over the front of each leg: a gold edge outside, purple within, gold tips
    panel = [
        'VVVVVVVV',
        'YYVVVVVV',
        'YYVVVVyK',
        'YYVRVVyK',
        'YYVRVVyK',
        'YYVRVVyK',
        'YYVVVVyK',
        'YYVVVyKK',
        'YYYYyKKK',
        'yyyyyKKK',
        '..VVy...',
        '..VRy...',
        '..VRy...',
        '..VVy...',
        '..VVy...',
        '..VVy...',
        '..YYy...',
        '..YYy...',
        '..yy....',
    ]
    if not right:
        panel = [r[::-1] for r in panel]
    art(l, 'front', panel, K, depth=1)
    # gold-cuffed boots
    ring(l, (19, 21), K['Y'])
    l.paint(lambda x, y, z: y == 19 and not l.inside(x, y, z), K['Z'])
    l.paint(lambda x, y, z: y == 21 and not l.inside(x, y, z), K['y'])
    l.paint(lambda x, y, z: y >= 22, K['D'])
    art(l, 'front', ['DDDDDDDD', 'DDDDDDDD'], K, depth=1, at=(0, 22))


def cape(c):
    """Seen from behind. Long purple, widening to the hem, falling in folds, its hem hanging in a few longer tongues."""
    fold = 'wvVVRVvvVVRRVvvVRVvw'
    for row in range(42):
        for col in range(CAPE_W):
            half = 3 if row < 10 else 2 if row < 20 else 1 if row < 30 else 0
            if col < half or col > CAPE_W - 1 - half:
                continue
            end = 41 if 8 <= col <= 11 else 39 if col in (1, 2, 3, 16, 17, 18) else 37
            if row > end:
                continue
            ch = fold[col]
            if col in (half, CAPE_W - 1 - half):
                ch = 'w'
            if row == end:
                ch = 'v' if ch != 'w' else 'w'
            c.cape(col, row, 0, K['w'])
            c.cape(col, row, 1, K[ch])
    # the cowl lying over the top of the cape
    for col in range(2, 18):
        for row in range(0, 4):
            c.cape(col, row, 2, K['v'] if row == 3 else K['R'] if (col + row) % 5 == 0 else K['V'])


# ---------------------------------------------------------------------- the head at quarter-pixel detail
# After the rest is drawn at half-pixel voxels the costume is upsampled to quarter-pixel voxels (r = 4) and the head is
# redrawn: head box x -16..15, y -32..-1, z -16..15. -z is the front, +x her left.

FACE = [
    # 32 columns, viewer's left = her right. '.' = black hair, b/B/N blonde, F/f/n skin, glasses X, eyes W Q P p.
    '................................',  # 0  (under the crown)
    '................................',
    '................................',
    '................................',
    '................................',
    '................................',
    '................................',
    '.....................BBBBBNBBBBB',
    '......................BBBBBBBBNB',  # 8
    '......................fFBBBBBBBB',
    '.....................fFFFFBBBNBB',
    '....................fFFFFFFBBBBB',
    '..H...........H....fFFFFFFFFBBBB',
    '...........fffffffFFFFFFFFFFFBBB',
    '...ffff...fFFFFFFFFFFFFFFFFFFFBB',
    '...FFFFfffFFFFFFFFFFFFFFFFFFFFBB',
    '...XXXXXXXXXXFFFFFFXXXXXXXXXXFBB',  # 16
    '..XXXXXXXXXXXXFFFFXXXXXXXXXXXXBB',
    '..XXWWWQPPPPXXXXXXXXPPPPQWWWXXBB',
    '..XXWWQPPppPXXFFFFXXPppPPQWWXXBB',
    '..XXQQPPppPPXXFFFFXXPPppPPQQXXbB',
    '..XXPPPPPPPPXXFFFFXXPPPPPPPPXXbB',
    '..XXXXXXXXXXXXFFFFXXXXXXXXXXXXbB',  # 22
    '...XXXXXXXXXXFFFFFFXXXXXXXXXXFbB',
    '...FFFFFFFFFFFFFFFFFFFFFFFFFFFbb',
    '..bFFFFFFFFFFFFFFFFFFFFFFFFFFFFb',
    'bbbFFFFFFFFFFFFFFFFFFFFFFFFFFFFb',
    'BbbFFFFFFFFFFFFFFFFFFFFFFFFFFFFF',
    'BBbFFFFFFFFFFFFnnnnnnFFFFFFFFFFF',  # 28
    'BBbFFFFFFFFFFFFFFFFFFFFFFFFFFFFF',
    'BBbfFFFFFFFFFFFFFFFFFFFFFFFFFFFf',
    'BBBffffffffffffffffffffffffffffb',
]


def black4(x, y, z):
    """Sleek black hair in long strands, lighter where the light catches it."""
    n = hashed((z if x <= -16 or x >= 15 else x) // 2, (y + 64) // 10) % 7
    return K['j'] if n == 0 else K['H'] if n < 2 else K['k'] if n < 4 else K['h']


def blonde4(x, y, z):
    a = (z if x <= -16 or x >= 15 else x) // 2
    n = hashed(a, (y + 64) // 8, 3) % 6
    col = K['N'] if n == 0 else K['b'] if n == 1 else K['B']
    # strands alternate lighter and darker, with a little wave down their length
    from voxel import mix
    t = ((a + (y // 6) % 2) % 3 - 1) * 0.07
    return mix(col, '#ffffff' if t > 0 else '#000000', abs(t))


def head4(c):
    h = c['head']
    h.vox.clear()
    hair = {}

    def blondish(x, y, z):
        if x > 0:
            return z < -2 and y >= -25                       # her left: the fall from the crown to the jaw
        return z < -8 and y >= -12                           # her right: a lock beside the glasses

    # The box, then a shell of hair: 2 voxels round the sides and back, longer and fuller over her left.
    for x in range(-19, 22):
        for y in range(-32, 0):
            for z in range(-16, 19):
                inside = h.inside(x, y, z)
                if inside and not any(h.edge(x, y, z)):
                    continue
                if not inside:
                    ox, oz = max(-16 - x, x - 15, 0), max(z - 15, 0)
                    if z < -16 or (ox and oz):
                        continue
                    wave = hashed(z // 2, 21) % 3                 # each strand its own fullness and length
                    if x > 15:
                        lim = 3 + wave if (z < -4 and y >= -22) else 2
                        if ox > lim or (ox > 2 and y > -1 - wave):
                            continue
                    elif x < -16:
                        lim = 2 + wave if (z < -8 and y >= -12) else 2
                        if ox > lim or (y > -4 and z > -8) or (z < -8 and y > -1 - wave):
                            continue
                    if oz > 2 or (oz and y > -1):
                        continue
                if inside and z == -16:
                    continue                                 # the face is drawn below
                hair[(x, y, z)] = blonde4(x, y, z) if blondish(x, y, z) else black4(x, y, z)
    for p, col in hair.items():
        h.set(*p, col)
    for row, line in enumerate(FACE):
        for col, ch in enumerate(line):
            x, y = -16 + col, -32 + row
            h.set(x, y, -16, black4(x, y, -16) if ch == '.' else blonde4(x, y, -16) if ch in 'bBN' and ch == 'B' else K[ch])
    # the blonde shell in front of her left cheek and the lock on her right, as the front shows them
    for (x, y, z), col in list(h.vox.items()):
        pass
    crown4(c)


def crown4(c):
    """A gold band with a black one beneath it, round her head; a dusky velvet cap rising inside it; gold posts at the
    four corners; and an ornate gold knot at the front."""
    h = c['head']
    for x in range(-17, 17):
        for z in range(-17, 17):
            if h.inside(x, -24, z):
                continue
            for y in range(-32, -24):
                if y <= -30:
                    col = 'Z' if y == -32 else 'Y' if y == -31 else 'y'
                else:
                    col = 'K' if y < -25 else 'D'
                # at the sides the gold dips down to the posts
                if y > -30 and (abs(x + 0.5) > 12.5 if abs(z + 0.5) > 15 else abs(z + 0.5) > 12.5 if abs(x + 0.5) > 15 else False):
                    col = 'Y' if y < -25 else 'y'
                h.set(x, y, z, K[col])
    # the velvet cap, a little above the head
    for x in range(-15, 15):
        for z in range(-15, 15):
            for y in (-34, -33):
                if y == -34 and (x in (-15, 14) or z in (-15, 14)):
                    continue
                h.set(x, y, z, K['G'] if y == -34 or z == -15 else K['g'])
    # the corner posts
    for sx in (-1, 1):
        for sz in (-1, 1):
            xs = range(-20, -16) if sx < 0 else range(16, 20)
            zs = range(-20, -16) if sz < 0 else range(16, 20)
            for x in xs:
                for z in zs:
                    for y in range(-36, -23):
                        top = y == -36
                        edge = (x == xs[0] or z == zs[0]) if sx < 0 else (x == xs[-1] or z == zs[-1])
                        h.set(x, y, z, K['Z'] if top else K['y'] if y == -24 else K['Z'] if edge and y < -32 else K['Y'])
    # the knot at the front centre, standing out from the band
    art(h, 'front', [
        '..............ZZ................',
        '..............ZY................',
        '.............ZZYY...............',
        '............ZZYYYY..............',
        '............ZYYYYy..............',
        '.............YYYy...............',
        '..............Yy................',
        '.............ZYYy...............',
        '............ZZYYYy..............',
        '...........ZZYyyYYy.............',
        '..........ZZYYyyYYYy............',
        '...........ZYYyyYYy.............',
        '............ZYYYYy..............',
        '.............ZYYy...............',
        '..............Yy................',
    ], K, depth=2, at=(0, -7))


def build():
    c = Costume('ava')
    head(c)
    body(c)
    arm(c, 'right_arm'); arm(c, 'left_arm')
    leg(c, 'right_leg'); leg(c, 'left_leg')
    cape(c)
    c = c.upsample(2)
    head4(c)
    return c
