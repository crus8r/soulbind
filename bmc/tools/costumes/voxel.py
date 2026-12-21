"""
Voxel costumes for the player model.

A costume is a set of bones, matching the player model's parts. Each bone holds voxels in that part's own space
(model units = skin pixels, y down, -z is the front, +x is the character's left). A bone that is a body part
(head, body, arms, legs) has its box: voxels inside the box are what the skin texture shows (only the outer layer
matters), voxels outside the box are extra 3D geometry. The cape bone has no box: it is all geometry.

From one design this makes:
  - the slim skin (the box surfaces), 64R pixels square,
  - the geometry: per bone, the visible faces of the 3D pieces, merged into rectangles of one colour,
  - preview renders of the whole figure (compare.py sets them beside the reference sheets),
  - a plain 64x64 skin and cape, for wearing without the mod.
"""
import json
import math
from PIL import Image, ImageDraw


def rgb(c):
    if isinstance(c, tuple):
        return c
    c = c.lstrip('#')
    return (int(c[0:2], 16), int(c[2:4], 16), int(c[4:6], 16))


def mix(a, b, t):
    a, b = rgb(a), rgb(b)
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


# Resolution: voxels per skin pixel. At 2 the skin is 128x128 and the 3D pieces are built from half-pixel voxels.
# All coordinates below and in the designs are in these voxels.
R = 2

# name: (box min x, y, z), box size (w, h, d), skin uv of the box, offset in the standing preview (in skin pixels)
_PARTS_PX = {
    'head': ((-4, -8, -4), (8, 8, 8), (0, 0), (0, 0, 0)),
    'body': ((-4, 0, -2), (8, 12, 4), (16, 16), (0, 0, 0)),
    'right_arm': ((-2, -2, -2), (3, 12, 4), (40, 16), (-5, 2, 0)),
    'left_arm': ((-1, -2, -2), (3, 12, 4), (32, 48), (5, 2, 0)),
    'right_leg': ((-2, 0, -2), (4, 12, 4), (0, 16), (-2, 12, 0)),
    'left_leg': ((-2, 0, -2), (4, 12, 4), (16, 48), (2, 12, 0)),
}
def parts(r):
    """The part boxes in voxels at r voxels per skin pixel."""
    return {k: tuple(tuple(r * v for v in t) for t in val) for k, val in _PARTS_PX.items()}


PARTS = parts(R)
BONES = list(PARTS) + ['cape']

CAPE_W = 10 * R  # the cape is drawn as seen from behind: column 0 is the viewer's left


class Bone:
    def __init__(self, name, r=R):
        self.name = name
        self.r = r
        self.vox = {}
        self.tag = None    # the group pieces set now belong to (see group), written out as a bone of their own
        self.tags = {}
        if name in PARTS:
            (x0, y0, z0), (w, h, d), uv, off = parts(r)[name]
            self.x0, self.y0, self.z0, self.w, self.h, self.d = x0, y0, z0, w, h, d
            self.x1, self.y1, self.z1 = x0 + w - 1, y0 + h - 1, z0 + d - 1
            self.uv = uv
            self.off = off

    # ---- the box
    def edge(self, x, y, z):
        return (x in (self.x0, self.x1), y in (self.y0, self.y1), z in (self.z0, self.z1))

    def inside(self, x, y, z):
        return self.name in PARTS and self.x0 <= x <= self.x1 and self.y0 <= y <= self.y1 and self.z0 <= z <= self.z1

    def surface(self):
        for x in range(self.x0, self.x1 + 1):
            for y in range(self.y0, self.y1 + 1):
                for z in range(self.z0, self.z1 + 1):
                    if x in (self.x0, self.x1) or y in (self.y0, self.y1) or z in (self.z0, self.z1):
                        yield x, y, z

    def base(self, color):
        """Paints the whole box surface one colour."""
        for p in self.surface():
            self.vox[p] = rgb(color)

    # ---- painting
    def set(self, x, y, z, color):
        if color is None:
            self.vox.pop((x, y, z), None)
            self.tags.pop((x, y, z), None)
        else:
            self.vox[(x, y, z)] = rgb(color) if not callable(color) else rgb(color(x, y, z))
            if self.tag:
                self.tags[(x, y, z)] = self.tag
            else:
                self.tags.pop((x, y, z), None)

    def group(self, tag):
        """with bone.group('hair'): ... — the pieces set inside are written out apart from the rest of the bone, so the
        game can leave them off (the hair or hood, to wear a real hat)."""
        bone = self

        class _Group:
            def __enter__(self):
                self.was, bone.tag = bone.tag, tag

            def __exit__(self, *a):
                bone.tag = self.was
        return _Group()

    def fill(self, xs, ys, zs, color):
        """Inclusive ranges (a, b) or single ints. color may be a function (x, y, z) -> colour, or None to clear."""
        def rng(r):
            return range(r, r + 1) if isinstance(r, int) else range(r[0], r[1] + 1)
        for x in rng(xs):
            for y in rng(ys):
                for z in rng(zs):
                    self.set(x, y, z, color)

    def paint(self, where, color):
        """Recolours existing voxels where where(x, y, z) is true."""
        for p in list(self.vox):
            if where(*p):
                self.vox[p] = rgb(color) if not callable(color) else rgb(color(*p))

    def shell(self, ys, color, pad=1, sides='nsew', xs=None, zs=None):
        """A ring of voxels pad thick around the box, for rows ys (inclusive range)."""
        x_lo, x_hi = (self.x0, self.x1) if xs is None else xs
        z_lo, z_hi = (self.z0, self.z1) if zs is None else zs
        for y in range(ys[0], ys[1] + 1):
            for x in range(x_lo - pad, x_hi + pad + 1):
                for z in range(z_lo - pad, z_hi + pad + 1):
                    if x_lo <= x <= x_hi and z_lo <= z <= z_hi:
                        continue
                    if z < z_lo and 'n' not in sides and x_lo <= x <= x_hi:
                        continue
                    if z > z_hi and 's' not in sides and x_lo <= x <= x_hi:
                        continue
                    if x < x_lo and 'w' not in sides and z_lo <= z <= z_hi:
                        continue
                    if x > x_hi and 'e' not in sides and z_lo <= z <= z_hi:
                        continue
                    if (x < x_lo or x > x_hi) and (z < z_lo or z > z_hi):
                        # corners: only where both sides are wanted
                        sx = 'w' if x < x_lo else 'e'
                        sz = 'n' if z < z_lo else 's'
                        if sx not in sides or sz not in sides:
                            continue
                    self.set(x, y, z, color)

    def extras(self):
        return {p: c for p, c in self.vox.items() if not self.inside(*p)}


class Costume:
    def __init__(self, name, r=R):
        self.name = name
        self.r = r
        self.cape_w = 10 * r
        self.bones = {b: Bone(b, r) for b in BONES}

    def upsample(self, f=2):
        """The same costume at f times the resolution: every voxel becomes an f-cube. Finer detail can then be painted
        over it at the new resolution."""
        out = Costume(self.name, self.r * f)
        for name, b in self.bones.items():
            nb = out.bones[name]
            for (x, y, z), col in b.vox.items():
                inside = b.inside(x, y, z)
                for i in range(f):
                    for j in range(f):
                        for k in range(f):
                            p = (x * f + i, y * f + j, z * f + k)
                            # Inside the box only the outer layer matters for the skin.
                            if inside and not any(nb.edge(*p)):
                                continue
                            nb.vox[p] = col
                            if (x, y, z) in b.tags:
                                nb.tags[p] = b.tags[(x, y, z)]
        return out

    def __getitem__(self, k):
        return self.bones[k]

    # ---- cape, drawn as seen from behind
    def cape(self, col, row, layer, color):
        """col 0..CAPE_W-1 left to right as seen from behind, row 0.. down from the shoulders, layer 0 touches the back."""
        cx = col - self.cape_w // 2
        cz = -1 - layer
        self.bones['cape'].set(cx, row, cz, color)

    # ---- outputs
    def skin(self):
        img = Image.new('RGBA', (64 * self.r, 64 * self.r), (0, 0, 0, 0))
        px = img.load()
        for name in PARTS:
            b = self.bones[name]
            u0, v0 = b.uv
            w, h, d = b.w, b.h, b.d

            def put(u, v, p):
                c = b.vox.get(p)
                if c is None:
                    raise ValueError(f'{self.name}: {name} has no colour at {p}')
                px[u, v] = c + (255,)
            for j in range(h):
                y = b.y0 + j
                for i in range(w):
                    put(u0 + d + i, v0 + d + j, (b.x0 + i, y, b.z0))                       # front
                    put(u0 + 2 * d + w + i, v0 + d + j, (b.x1 - i, y, b.z1))               # back
                for k in range(d):
                    put(u0 + k, v0 + d + j, (b.x0, y, b.z1 - k))                           # right side
                    put(u0 + d + w + k, v0 + d + j, (b.x1, y, b.z0 + k))                   # left side
            for i in range(w):
                for k in range(d):
                    put(u0 + d + i, v0 + k, (b.x0 + i, b.y0, b.z1 - k))                    # top
                    put(u0 + d + w + i, v0 + k, (b.x0 + i, b.y1, b.z1 - k))                # bottom
        return img

    def geometry(self):
        """Per bone, the visible faces of its 3D pieces, merged into rectangles of one colour:
        [direction, x0, y0, z0, x1, y1, z1, rgb] with direction 0..5 = -z, +z, -x, +x, -y, +y (one of the three spans is flat)."""
        out = {}
        for name, b in self.bones.items():
            groups = sorted(set(b.tags.values()))
            if not groups:
                out[name] = faces(b)
                continue
            # Each group stands alone, so either can be drawn without the other and show no holes.
            out[name] = faces(b, lambda p: p not in b.tags)
            for g in groups:
                out[g] = faces(b, lambda p, g=g: b.tags.get(p) == g)
        return out

    def count(self):
        g = self.geometry()
        return sum(len(b.extras()) for b in self.bones.values()), sum(len(v) for v in g.values())

    # ---- the standing figure, for previews
    def world(self, cape=True):
        vox = {}
        for name in PARTS:
            b = self.bones[name]
            ox, oy, oz = b.off
            for (x, y, z), c in b.vox.items():
                vox[(x + ox, y + oy, z + oz)] = c
        if cape:
            for (x, y, z), c in self.bones['cape'].vox.items():
                # Like the game: 2 px behind the body's centre, turned half round.
                vox[(-x - 1, y, -z - 1 + 2 * self.r)] = c
        return vox


DIRS = [(0, 0, -1), (0, 0, 1), (-1, 0, 0), (1, 0, 0), (0, -1, 0), (0, 1, 0)]


def faces(b, only=None):
    """The exposed faces of a bone's extra voxels (not against another voxel or the part's own box), greedily merged."""
    ex = b.extras()
    if only:
        ex = {p: c for p, c in ex.items() if only(p)}
    planes = {}
    for (x, y, z), c in ex.items():
        for d, (nx, ny, nz) in enumerate(DIRS):
            n = (x + nx, y + ny, z + nz)
            if n in ex or b.inside(*n):
                continue
            # (plane coordinate, u, v) for this direction
            if d < 2:
                key, u, v = z + (1 if d == 1 else 0), x, y
            elif d < 4:
                key, u, v = x + (1 if d == 3 else 0), z, y
            else:
                key, u, v = y + (1 if d == 5 else 0), x, z
            planes.setdefault((d, key), {})[(u, v)] = c
    out = []
    for (d, key), cells in sorted(planes.items()):
        left = dict(cells)
        for (u, v) in sorted(cells, key=lambda p: (p[1], p[0])):
            if (u, v) not in left:
                continue
            c = left[(u, v)]
            u1 = u + 1
            while left.get((u1, v)) == c:
                u1 += 1
            v1 = v + 1
            while all(left.get((i, v1)) == c for i in range(u, u1)):
                v1 += 1
            for i in range(u, u1):
                for j in range(v, v1):
                    del left[(i, j)]
            rgbi = (c[0] << 16) | (c[1] << 8) | c[2]
            if d < 2:
                out.append([d, u, v, key, u1, v1, key, rgbi])
            elif d < 4:
                out.append([d, key, v, u, key, v1, u1, rgbi])
            else:
                out.append([d, u, key, v, u1, key, v1, rgbi])
    return out


# ---------------------------------------------------------------------- preview rendering

def render(vox, yaw_deg, scale=8, pitch_deg=10, bg=(40, 44, 48)):
    """Draws the voxels as cubes seen from yaw (0 = from the front), with simple light."""
    yaw, pitch = math.radians(yaw_deg), math.radians(pitch_deg)
    cy, sy, cp, sp = math.cos(yaw), math.sin(yaw), math.cos(pitch), math.sin(pitch)

    # Camera looks at the figure from the front (-z) when yaw = 0. Screen x right, screen y down.
    def proj(x, y, z):
        # Rotate the model about y: viewing from the front means looking along +z.
        rx = x * cy - z * sy
        rz = x * sy + z * cy
        # pitch: looking slightly down
        ry = y * cp - rz * sp
        rz2 = y * sp + rz * cp
        return rx, ry, rz2   # the character's left (+x) is on the viewer's right when seen from the front

    faces = []
    dirs = [((1, 0, 0), 0.78), ((-1, 0, 0), 0.78), ((0, -1, 0), 1.0), ((0, 1, 0), 0.5), ((0, 0, -1), 0.9), ((0, 0, 1), 0.9)]
    view = (-math.sin(yaw) * 1.0, 0, -math.cos(yaw))  # from the figure towards the camera (front camera sits at -z)
    for (x, y, z), c in vox.items():
        for (nx, ny, nz), light in dirs:
            if (x + nx, y + ny, z + nz) in vox:
                continue
            # facing the camera?
            vx = nx * view[0] + nz * view[2] + (-ny) * math.sin(pitch) * 0
            if ny == 0 and vx <= 1e-6:
                continue
            if ny == 1:
                continue  # bottoms never seen from above
            # corners of the face
            if nx:
                fx = x + (1 if nx > 0 else 0)
                quad = [(fx, y, z), (fx, y + 1, z), (fx, y + 1, z + 1), (fx, y, z + 1)]
            elif ny:
                fy = y
                quad = [(x, fy, z), (x + 1, fy, z), (x + 1, fy, z + 1), (x, fy, z + 1)]
            else:
                fz = z + (1 if nz > 0 else 0)
                quad = [(x, y, fz), (x + 1, y, fz), (x + 1, y + 1, fz), (x, y + 1, fz)]
            pts = [proj(*q) for q in quad]
            depth = sum(p[2] for p in pts) / 4
            col = tuple(min(255, round(ch * light)) for ch in c)
            faces.append((depth, pts, col))
    faces.sort(key=lambda f: -f[0])
    xs = [p[0] for f in faces for p in f[1]]
    ys = [p[1] for f in faces for p in f[1]]
    minx, maxx, miny, maxy = min(xs), max(xs), min(ys), max(ys)
    pad = 2
    W = int((maxx - minx + 2 * pad) * scale)
    H = int((maxy - miny + 2 * pad) * scale)
    img = Image.new('RGB', (W, H), bg)
    dr = ImageDraw.Draw(img)
    for _, pts, col in faces:
        dr.polygon([((p[0] - minx + pad) * scale, (p[1] - miny + pad) * scale) for p in pts], fill=col)
    return img


def sheet(costume, path, views=((0, 'front'), (90, 'side'), (180, 'back'), (-35, '3/4'), (150, '3/4 back')), scale=9):
    R = costume.r
    vox = costume.world()
    imgs = [render(vox, yaw, scale / R) for yaw, _ in views]
    head = {p: c for p, c in vox.items() if p[1] < 0 and -9 * R <= p[0] <= 8 * R and abs(p[2]) < 10 * R}
    imgs.append(render(head, -25, 26 / R, pitch_deg=8))
    W = sum(i.width for i in imgs) + 10 * (len(imgs) + 1)
    H = max(i.height for i in imgs) + 20
    out = Image.new('RGB', (W, H), (30, 32, 36))
    x = 10
    for i in imgs:
        out.paste(i, (x, 10))
        x += i.width + 10
    out.save(path)


def export(costume, res_dir, preview_path=None):
    """Writes the skin and geometry into the mod's resources."""
    import os
    tex = os.path.join(res_dir, 'assets/omnispell/textures/entity/costume')
    geo = os.path.join(res_dir, 'assets/omnispell/costumes')
    os.makedirs(tex, exist_ok=True)
    os.makedirs(geo, exist_ok=True)
    costume.skin().save(os.path.join(tex, costume.name + '.png'))
    flat_skin(costume).save(os.path.join(tex, costume.name + '_flat.png'))
    flat_skin(costume, hair=False).save(os.path.join(tex, costume.name + '_flat_bare.png'))
    with open(os.path.join(geo, costume.name + '.json'), 'w') as f:
        json.dump({'scale': 1 / costume.r, 'faces': costume.geometry()}, f, separators=(',', ':'))
    if preview_path:
        sheet(costume, preview_path)


# ---------------------------------------------------------------------- plain skins, for wearing without the mod

OVERLAY_UV = {'head': (32, 0), 'body': (16, 32), 'right_arm': (40, 32), 'left_arm': (48, 48), 'right_leg': (0, 32), 'left_leg': (0, 48)}


def _mode(cols):
    cols = [c for c in cols if c is not None]
    if not cols:
        return None
    return max(set(cols), key=cols.count)


def _down(px_get, w, h, R):
    """Halves (or R-ths) an image by taking the commonest colour of each block; None where most of it is empty."""
    out = {}
    for u in range(w):
        for v in range(h):
            block = [px_get(u * R + i, v * R + j) for i in range(R) for j in range(R)]
            if sum(c is not None for c in block) * 2 < len(block):
                continue
            out[(u, v)] = _mode(block)
    return out


def plain_skin(costume):
    """The costume as an ordinary 64x64 slim skin, for wearing without the mod: the box surfaces at normal resolution,
    and the 3D pieces lying close against the body as the outer layer."""
    R = costume.r
    hi = costume.skin().load()
    over = {}
    for name, (u0, v0) in OVERLAY_UV.items():
        b = costume.bones[name]
        ex = b.extras()
        u0, v0 = u0 * R, v0 * R
        w, h, d = b.w, b.h, b.d

        def near(p, dx, dy, dz):
            for k in range(1, R + 1):
                c = ex.get((p[0] + dx * k, p[1] + dy * k, p[2] + dz * k))
                if c is not None:
                    return c
            return None
        for j in range(h):
            y = b.y0 + j
            for i in range(w):
                over[(u0 + d + i, v0 + d + j)] = near((b.x0 + i, y, b.z0), 0, 0, -1)
                over[(u0 + 2 * d + w + i, v0 + d + j)] = near((b.x1 - i, y, b.z1), 0, 0, 1)
            for k in range(d):
                over[(u0 + k, v0 + d + j)] = near((b.x0, y, b.z1 - k), -1, 0, 0)
                over[(u0 + d + w + k, v0 + d + j)] = near((b.x1, y, b.z0 + k), 1, 0, 0)
        for i in range(w):
            for k in range(d):
                over[(u0 + d + i, v0 + k)] = near((b.x0 + i, b.y0, b.z1 - k), 0, -1, 0)
    img = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    px = img.load()
    base = _down(lambda u, v: hi[u, v][:3] if hi[u, v][3] else None, 64, 64, R)
    for (u, v), c in base.items():
        px[u, v] = c + (255,)
    for (u, v), c in _down(lambda u, v: over.get((u, v)), 64, 64, R).items():
        px[u, v] = c + (255,)
    return img


def flat_skin(costume, hair=True, depth=3):
    """The costume pressed flat, at the skin's own resolution, for a part that is switched off so armor can sit on it:
    the box surfaces as they are, and on the outer layer what each spot of the body shows from outside, as far as
    `depth` skin pixels out. Without `hair`, the hair and hood are left off the head."""
    R = costume.r
    img = costume.skin().copy()
    px = img.load()
    for name, (u0, v0) in OVERLAY_UV.items():
        b = costume.bones[name]
        ex = {p: c for p, c in b.extras().items() if hair or b.tags.get(p) != 'hair'}
        u0, v0 = u0 * R, v0 * R
        w, h, d = b.w, b.h, b.d

        def seen(p, dx, dy, dz):
            for k in range(depth * R, 0, -1):
                c = ex.get((p[0] + dx * k, p[1] + dy * k, p[2] + dz * k))
                if c is not None:
                    return c
            return None

        def put(u, v, c):
            if c is not None:
                px[u, v] = tuple(c[:3]) + (255,)
        for j in range(h):
            y = b.y0 + j
            for i in range(w):
                put(u0 + d + i, v0 + d + j, seen((b.x0 + i, y, b.z0), 0, 0, -1))
                put(u0 + 2 * d + w + i, v0 + d + j, seen((b.x1 - i, y, b.z1), 0, 0, 1))
            for k in range(d):
                put(u0 + k, v0 + d + j, seen((b.x0, y, b.z1 - k), -1, 0, 0))
                put(u0 + d + w + k, v0 + d + j, seen((b.x1, y, b.z0 + k), 1, 0, 0))
        for i in range(w):
            for k in range(d):
                put(u0 + d + i, v0 + k, seen((b.x0 + i, b.y0, b.z1 - k), 0, -1, 0))
    return img


def plain_cape(costume, lining=None):
    """The cape as a vanilla 64x32 cape texture (10x16): the costume's cape seen from behind, squeezed to 16 rows."""
    R, CAPE_W = costume.r, costume.cape_w
    vox = costume.bones['cape'].vox
    img = Image.new('RGBA', (64, 32), (0, 0, 0, 0))
    px = img.load()
    rows = max(y for (_, y, _) in vox) + 1
    front = {}
    inner = {}
    for (x, y, z), c in vox.items():
        if (x, y) not in front or z < front[(x, y)][0]:
            front[(x, y)] = (z, c)
        if (x, y) not in inner or z > inner[(x, y)][0]:
            inner[(x, y)] = (z, c)
    fill = rgb(lining) if lining else None
    for r in range(16):
        for i in range(10):
            ys = range(int(r * rows / 16), max(int((r + 1) * rows / 16), int(r * rows / 16) + 1))
            outs = [front.get((i * R + a - CAPE_W // 2, y)) for a in range(R) for y in ys]
            ins = [inner.get((i * R + a - CAPE_W // 2, y)) for a in range(R) for y in ys]
            o = _mode([t[1] for t in outs if t]) or fill or (0, 0, 0)
            n = _mode([t[1] for t in ins if t]) or fill or o
            px[1 + i, 1 + r] = o + (255,)
            px[12 + 9 - i, 1 + r] = n + (255,)
    for r in range(16):
        px[0, 1 + r] = px[1 + 9, 1 + r]
        px[11, 1 + r] = px[1, 1 + r]
    for i in range(10):
        px[1 + i, 0] = px[1 + i, 1]
        px[11 + i, 0] = px[1 + i, 16]
    return img


# ---------------------------------------------------------------------- pixel-art painting

def art(bone, face, rows, key, depth=0, at=(0, 0)):
    """Paints ASCII art onto one face of a part's box, or onto a layer depth voxels out from it.

    Each character is one voxel: key maps it to a colour; '.' and ' ' leave the voxel alone, '_' clears it. The art is
    laid out as you look at that face: front (viewer's left is the character's right), back (viewer's left is the
    character's left), right and left sides (the front is towards the viewer's left on the right side, towards the
    viewer's right on the left side), top (seen from above, the front at the bottom). at = (column, row) of the art's
    top-left corner on the face; it may be negative to reach past the box's edges."""
    b = bone
    c0, r0 = at
    for j, line in enumerate(rows):
        for i, ch in enumerate(line):
            if ch in '. ':
                continue
            col, row = c0 + i, r0 + j
            if face == 'front':
                p = (b.x0 + col, b.y0 + row, b.z0 - depth)
            elif face == 'back':
                p = (b.x1 - col, b.y0 + row, b.z1 + depth)
            elif face == 'right':
                p = (b.x0 - depth, b.y0 + row, b.z0 + col)
            elif face == 'left':
                p = (b.x1 + depth, b.y0 + row, b.z1 - col)
            elif face == 'top':
                p = (b.x0 + col, b.y0 - depth, b.z1 - row)
            else:
                raise ValueError(face)
            if ch == '_':
                b.vox.pop(p, None)
            else:
                b.set(*p, key[ch])


def ring(bone, ys, color, out=1, skip=None):
    """A band out voxels thick round a part, rows ys (inclusive). skip: (x, y, z) -> bool to leave a voxel out."""
    b = bone
    for y in range(ys[0], ys[1] + 1):
        for x in range(b.x0 - out, b.x1 + out + 1):
            for z in range(b.z0 - out, b.z1 + out + 1):
                if b.inside(x, y, z) or (skip and skip(x, y, z)):
                    continue
                b.set(x, y, z, color)


def hashed(*v):
    h = 2166136261
    for a in v:
        h = ((h ^ (a & 0xffffffff)) * 16777619) & 0xffffffff
    return h


def decal(bone, face, rows, key, at=(0, 0)):
    """Like art(), but recolours whichever voxel is outermost along that line of sight, so a pattern can run over
    raised pieces and the surface between them alike."""
    b = bone
    c0, r0 = at
    for j, line in enumerate(rows):
        for i, ch in enumerate(line):
            if ch in '. ':
                continue
            col, row = c0 + i, r0 + j
            y = b.y0 + row
            if face == 'front':
                x = b.x0 + col
                pts = [p for p in b.vox if p[0] == x and p[1] == y]
                best = min(pts, key=lambda p: p[2]) if pts else None
            elif face == 'back':
                x = b.x1 - col
                pts = [p for p in b.vox if p[0] == x and p[1] == y]
                best = max(pts, key=lambda p: p[2]) if pts else None
            else:
                raise ValueError(face)
            if best:
                b.vox[best] = rgb(key[ch])


def slab(bone, face, thick, colours, key, at=(0, 0), cell=2):
    """Cubes standing out from one face of a part: hair, mostly. The face is divided into square cells, cell voxels
    on a side. thick: rows of digits, how far each cell stands out, in voxels (0 = nothing). colours: rows of letters,
    one per cell. at = (column, row) of the grid's first cell, in cells; it may be negative to reach past the edges.

    The grids are laid out as you look at the face: front (viewer's left is the character's right); back (viewer's
    left is the character's left); right and left sides (both with the FRONT of the head at column 0); top (seen from
    above with the back of the head at row 0, the front at the last row, the character's right at column 0)."""
    b = bone
    for j, line in enumerate(thick):
        for i, d in enumerate(line):
            t = int(d)
            if not t:
                continue
            col = key[colours[j][i]]
            u, v = (at[0] + i) * cell, (at[1] + j) * cell
            for a in range(cell):
                for e in range(cell):
                    for k in range(1, t + 1):
                        if face == 'front':
                            p = (b.x0 + u + a, b.y0 + v + e, b.z0 - k)
                        elif face == 'back':
                            p = (b.x1 - u - a, b.y0 + v + e, b.z1 + k)
                        elif face == 'right':
                            p = (b.x0 - k, b.y0 + v + e, b.z0 + u + a)
                        elif face == 'left':
                            p = (b.x1 + k, b.y0 + v + e, b.z0 + u + a)
                        elif face == 'top':
                            p = (b.x0 + u + a, b.y0 - k, b.z1 - v - e)
                        else:
                            raise ValueError(face)
                        b.set(*p, col)
