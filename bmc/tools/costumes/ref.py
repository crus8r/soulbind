"""
Colours from the character reference sheets (ref/*_sheet.png).

Each sheet has a front, a back and two side views of the figure. A View maps the model's standing coordinates (skin
pixels, y down, +x the character's left, -z the front) onto the sheet: across by a fixed scale about the figure's
centre line, and down piecewise, part by part, because the sheets draw the torso a little longer and the head a little
higher than the game's model does. sample() reads the sheet at a point, averaged over a small window.
"""
import os
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))


def lerp_map(points, y):
    """Piecewise-linear map through [(model y, sheet u)], extended past the ends."""
    pts = sorted(points)
    if y <= pts[0][0]:
        (a, ua), (b, ub) = pts[0], pts[1]
    elif y >= pts[-1][0]:
        (a, ua), (b, ub) = pts[-2], pts[-1]
    else:
        for (a, ua), (b, ub) in zip(pts, pts[1:]):
            if a <= y <= b:
                break
    return ua + (ub - ua) * (y - a) / (b - a)


class Sheet:
    def __init__(self, name, feet, scale, views, rows):
        """views: name -> (centre x on the sheet, which model axis runs across, its sign).
        rows: part group -> [(model y, sheet u)], where u is in model pixels with the feet at u = 24."""
        self.img = Image.open(os.path.join(HERE, 'ref', name + '_sheet.png')).convert('RGB')
        self.px = self.img.load()
        self.feet, self.s, self.views, self.rows = feet, scale, views, rows

    def to_sheet(self, view, group, x, y, z):
        cx, axis, sign = self.views[view]
        h = x if axis == 'x' else z
        u = lerp_map(self.rows[group], y)
        return cx + sign * self.s * h, self.feet - self.s * (24 - u)

    def sample(self, view, group, x, y, z, win=1):
        px, py = self.to_sheet(view, group, x, y, z)
        px, py = int(round(px)), int(round(py))
        acc = [0, 0, 0]
        n = 0
        for i in range(-win, win + 1):
            for j in range(-win, win + 1):
                c = self.px[min(max(px + i, 0), self.img.width - 1), min(max(py + j, 0), self.img.height - 1)]
                for k in range(3):
                    acc[k] += c[k]
                n += 1
        return tuple(round(a / n) for a in acc)


SAVIOR = Sheet('savior', feet=418, scale=11.3,
               views={'front': (490.75, 'x', 1), 'back': (895, 'x', -1), 'right': (697, 'z', 1), 'left': (1095, 'z', -1)},
               rows={'head': [(-8, -10), (0, -2)],
                     'arm': [(-1, -2), (12, 11)],
                     'body': [(0, -1.5), (12, 11)],
                     'leg': [(12, 11), (24, 24)],
                     'cape': [(0, -1), (24, 24)]})

AVA = Sheet('ava', feet=433, scale=11.3,
            views={'front': (497, 'x', 1), 'back': (903, 'x', -1), 'right': (705, 'z', 1), 'left': (1100, 'z', -1)},
            rows={'head': [(-8, -9.5), (0, -1.5)],
                  'arm': [(-1, -1.5), (12, 11)],
                  'body': [(0, -1), (12, 11)],
                  'leg': [(12, 11), (24, 24)],
                  'cape': [(0, -1), (24, 24)]})


def view_image(sheet, view, group, y0, y1, x0=-9, x1=9, R=2, zoom=6):
    """The sheet as sampled on the model's grid, for checking the calibration."""
    W, H = (x1 - x0) * R, (y1 - y0) * R
    img = Image.new('RGB', (W, H))
    p = img.load()
    for i in range(W):
        for j in range(H):
            h = x0 + (i + 0.5) / R
            y = y0 + (j + 0.5) / R
            x, z = (h, 0) if sheet.views[view][1] == 'x' else (0, h)
            p[i, j] = sheet.sample(view, group, x, y, z)
    return img.resize((W * zoom, H * zoom), Image.NEAREST)
