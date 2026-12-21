"""
Voxel costumes for the player model.

A costume is a set of bones, matching the player model's parts. Each bone holds voxels in that part's own space
(model units = skin pixels, y down, -z is the front, +x is the character's left). A bone that is a body part
(head, body, arms, legs) has its box: voxels inside the box are what the skin texture shows (only the outer layer
matters), voxels outside the box are extra 3D geometry. The cape bone has no box: it is all geometry.

From one design this makes:
  - the 64x64 slim skin (the box surfaces),
  - the geometry: per bone, voxels greedily merged into boxes of one colour,
  - preview renders of the whole figure, to compare with the reference sheets.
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


# name: (box min x, y, z), box size (w, h, d), skin uv of the box, offset in the standing preview
PARTS = {
    'head': ((-4, -8, -4), (8, 8, 8), (0, 0), (0, 0, 0)),
    'body': ((-4, 0, -2), (8, 12, 4), (16, 16), (0, 0, 0)),
    'right_arm': ((-2, -2, -2), (3, 12, 4), (40, 16), (-5, 2, 0)),
    'left_arm': ((-1, -2, -2), (3, 12, 4), (32, 48), (5, 2, 0)),
    'right_leg': ((-2, 0, -2), (4, 12, 4), (0, 16), (-2, 12, 0)),
    'left_leg': ((-2, 0, -2), (4, 12, 4), (16, 48), (2, 12, 0)),
}
BONES = list(PARTS) + ['cape']

CAPE_W = 10  # the cape is drawn as seen from behind: column 0 is the viewer's left


class Bone:
    def __init__(self, name):
        self.name = name
        self.vox = {}
        if name in PARTS:
            (x0, y0, z0), (w, h, d), uv, off = PARTS[name]
            self.x0, self.y0, self.z0, self.w, self.h, self.d = x0, y0, z0, w, h, d
            self.x1, self.y1, self.z1 = x0 + w - 1, y0 + h - 1, z0 + d - 1
            self.uv = uv
            self.off = off

    # ---- the box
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
        else:
            self.vox[(x, y, z)] = rgb(color) if not callable(color) else rgb(color(x, y, z))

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
    def __init__(self, name):
        self.name = name
        self.bones = {b: Bone(b) for b in BONES}

    def __getitem__(self, k):
        return self.bones[k]

    # ---- cape, drawn as seen from behind
    def cape(self, col, row, layer, color):
        """col 0..CAPE_W-1 left to right as seen from behind, row 0.. down from the shoulders, layer 0 touches the back."""
        cx = col - CAPE_W // 2
        cz = -1 - layer
        self.bones['cape'].set(cx, row, cz, color)

    # ---- outputs
    def skin(self):
        img = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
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
        out = {}
        for name, b in self.bones.items():
            boxes = merge(b.extras())
            out[name] = [[x0, y0, z0, x1, y1, z1, (c[0] << 16) | (c[1] << 8) | c[2]] for (x0, y0, z0, x1, y1, z1, c) in boxes]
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
                vox[(-x - 1, y, -z - 1 + 2)] = c
        return vox


def merge(vox):
    """Greedy merge of voxels into boxes of one colour: (x0, y0, z0, x1, y1, z1, colour), max exclusive."""
    left = dict(vox)
    boxes = []
    for p in sorted(vox, key=lambda p: (p[1], p[2], p[0])):
        if p not in left:
            continue
        c = left[p]
        x0, y0, z0 = p
        x1 = x0 + 1
        while left.get((x1, y0, z0)) == c:
            x1 += 1
        z1 = z0 + 1
        while all(left.get((x, y0, z1)) == c for x in range(x0, x1)):
            z1 += 1
        y1 = y0 + 1
        while all(left.get((x, y1, z)) == c for x in range(x0, x1) for z in range(z0, z1)):
            y1 += 1
        for x in range(x0, x1):
            for y in range(y0, y1):
                for z in range(z0, z1):
                    del left[(x, y, z)]
        boxes.append((x0, y0, z0, x1, y1, z1, c))
    return boxes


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
    vox = costume.world()
    imgs = [render(vox, yaw, scale) for yaw, _ in views]
    head = {p: c for p, c in vox.items() if p[1] < 0 and -9 <= p[0] <= 8 and abs(p[2]) < 10}
    imgs.append(render(head, -25, 26, pitch_deg=8))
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
    with open(os.path.join(geo, costume.name + '.json'), 'w') as f:
        json.dump({'bones': costume.geometry()}, f, separators=(',', ':'))
    if preview_path:
        sheet(costume, preview_path)


# ---------------------------------------------------------------------- plain skins, for wearing without the mod

OVERLAY_UV = {'head': (32, 0), 'body': (16, 32), 'right_arm': (40, 32), 'left_arm': (48, 48), 'right_leg': (0, 32), 'left_leg': (0, 48)}


def plain_skin(costume):
    """The costume as an ordinary 64x64 slim skin: the 3D pieces lying right against the body become the outer layer."""
    img = costume.skin()
    px = img.load()
    for name, (u0, v0) in OVERLAY_UV.items():
        b = costume.bones[name]
        ex = b.extras()
        w, h, d = b.w, b.h, b.d

        def put(u, v, p):
            c = ex.get(p)
            if c is not None:
                px[u, v] = c + (255,)
        for j in range(h):
            y = b.y0 + j
            for i in range(w):
                put(u0 + d + i, v0 + d + j, (b.x0 + i, y, b.z0 - 1))
                put(u0 + 2 * d + w + i, v0 + d + j, (b.x1 - i, y, b.z1 + 1))
            for k in range(d):
                put(u0 + k, v0 + d + j, (b.x0 - 1, y, b.z1 - k))
                put(u0 + d + w + k, v0 + d + j, (b.x1 + 1, y, b.z0 + k))
        for i in range(w):
            for k in range(d):
                put(u0 + d + i, v0 + k, (b.x0 + i, b.y0 - 1, b.z1 - k))
    return img


def plain_cape(costume, lining=None):
    """The cape as a vanilla 64x32 cape texture (10x16): the costume's cape seen from behind, squeezed to 16 rows."""
    vox = costume.bones['cape'].vox
    img = Image.new('RGBA', (64, 32), (0, 0, 0, 0))
    px = img.load()
    rows = max(y for (_, y, _) in vox) + 1
    for r in range(16):
        y = min(rows - 1, int(r * rows / 16))
        for i in range(10):
            x = i - 5
            outer = vox.get((x, y, -2)) or vox.get((x, y, -1))
            inner = vox.get((x, y, -1)) or outer
            fill = rgb(lining) if lining else (inner or (0, 0, 0))
            px[1 + i, 1 + r] = (outer or fill) + (255,)
            px[12 + 9 - i, 1 + r] = (inner or fill) + (255,)
    # edges of the cloth: the two sides, top and bottom take the colours next to them
    for r in range(16):
        px[0, 1 + r] = px[1 + 9, 1 + r]
        px[11, 1 + r] = px[1, 1 + r]
    for i in range(10):
        px[1 + i, 0] = px[1 + i, 1]
        px[11 + i, 0] = px[1 + i, 16]
    return img
