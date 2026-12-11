"""Pequena biblioteca de pixel art: formas em unidades de 32 px, rasterizadas em 32 ou 64 px,
com sombreamento por peça (chanfro, metal, esfera), contorno escuro colorido e brilho."""
import math
import numpy as np
from PIL import Image, ImageDraw

LIGHT = np.array([-0.7071, -0.7071])  # luz vindo de cima à esquerda


def ramp(*hexes):
    return [tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) for h in hexes]


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


class Sprite:
    def __init__(self, res):
        self.res = res
        self.k = res / 32.0
        self.rgb = np.zeros((res, res, 3), np.uint8)
        self.alpha = np.zeros((res, res), np.uint8)
        self.owner = np.full((res, res), -1, np.int32)  # peça dona do pixel (para o contorno)
        self.ramps = []
        self.hi = res >= 64

    # ---------------------------------------------------------------- máscaras
    def _img(self):
        return Image.new('L', (self.res, self.res), 0)

    def _sc(self, pts):
        k = self.k
        return [(x * k, y * k) for x, y in pts]

    def poly(self, pts):
        im = self._img()
        ImageDraw.Draw(im).polygon(self._sc(pts), fill=255)
        return np.array(im) > 0

    def circle(self, cx, cy, r):
        k = self.k
        yy, xx = np.mgrid[0:self.res, 0:self.res]
        return ((xx + 0.5 - cx * k) ** 2 + (yy + 0.5 - cy * k) ** 2) <= (r * k) ** 2

    def ellipse(self, cx, cy, rx, ry, ang=0.0):
        k = self.k
        yy, xx = np.mgrid[0:self.res, 0:self.res]
        x = xx + 0.5 - cx * k
        y = yy + 0.5 - cy * k
        c, s = math.cos(ang), math.sin(ang)
        u = x * c + y * s
        v = -x * s + y * c
        return (u / (rx * k)) ** 2 + (v / (ry * k)) ** 2 <= 1

    def line(self, p0, p1, w):
        """Segmento grosso (w em unidades)."""
        (x0, y0), (x1, y1) = p0, p1
        dx, dy = x1 - x0, y1 - y0
        L = math.hypot(dx, dy) or 1
        nx, ny = -dy / L * w / 2, dx / L * w / 2
        return self.poly([(x0 + nx, y0 + ny), (x1 + nx, y1 + ny), (x1 - nx, y1 - ny), (x0 - nx, y0 - ny)])

    def path(self, pts, w):
        m = np.zeros((self.res, self.res), bool)
        for a, b in zip(pts, pts[1:]):
            m |= self.line(a, b, w)
        for p in pts:
            m |= self.circle(p[0], p[1], w / 2)
        return m

    def rect(self, x0, y0, x1, y1):
        return self.poly([(x0, y0), (x1, y0), (x1, y1), (x0, y1)])

    # ---------------------------------------------------------------- pintura
    def _put(self, mask, colors, idx):
        self.rgb[mask] = colors
        self.alpha[mask] = 255
        self.owner[mask] = idx

    def part(self, mask, rp, mode='bevel', axis=None, band=0.0, shine=None):
        """Pinta uma peça. rp = 5 tons (escuro→claro). mode: bevel | metal | sphere | flat.
        axis: direção do comprimento (para metal: faixa de brilho ao longo dele)."""
        idx = len(self.ramps)
        self.ramps.append(rp)
        if not mask.any():
            return mask
        res = self.res
        shade = np.full((res, res), 2, np.int32)
        ys, xs = np.nonzero(mask)
        e = max(1, int(round(self.k)))  # largura das bordas de luz/sombra
        def outside(dx, dy):
            sh = np.zeros_like(mask)
            src = mask
            ys2 = np.clip(np.arange(res) + dy, 0, res - 1)
            xs2 = np.clip(np.arange(res) + dx, 0, res - 1)
            sh = ~src[ys2][:, xs2]
            yr = np.arange(res) + dy
            xr = np.arange(res) + dx
            sh[(yr < 0) | (yr >= res), :] = True
            sh[:, (xr < 0) | (xr >= res)] = True
            return sh & mask
        if mode == 'sphere':
            cy, cx = ys.mean(), xs.mean()
            ry = max(1.0, (ys.max() - ys.min() + 1) / 2)
            rx = max(1.0, (xs.max() - xs.min() + 1) / 2)
            nx = (xs + 0.5 - cx - 0.5) / rx
            ny = (ys + 0.5 - cy - 0.5) / ry
            d = np.clip(1 - (nx ** 2 + ny ** 2), 0, 1)
            lam = -(nx * LIGHT[0] + ny * LIGHT[1]) * 0.9 + d * 0.8 - 0.25
            v = np.clip(np.round(2 + lam * 2.2), 0, 4).astype(int)
            shade[ys, xs] = v
        else:
            if mode == 'metal' and axis is not None:
                ax = np.array(axis, float); ax /= np.linalg.norm(ax)
                perp = np.array([-ax[1], ax[0]])
                p = xs * perp[0] + ys * perp[1]
                lo, hi = p.min(), p.max() + 1
                t = (p + 0.5 - lo) / max(1, hi - lo)
                v = np.where(t < 0.3, 3, np.where(t < 0.55, 2, 1))
                if band:
                    v = np.where((t > 0.12) & (t < 0.12 + band), 4, v)
                shade[ys, xs] = v
            elif mode == 'gradient' and axis is not None:
                ax = np.array(axis, float); ax /= np.linalg.norm(ax)
                p = xs * ax[0] + ys * ax[1]
                t = (p - p.min()) / max(1, p.max() - p.min())
                shade[ys, xs] = np.clip(np.round(1 + t * 2.4), 1, 3).astype(int)
            elif mode == 'flat':
                shade[ys, xs] = 2
            if mode in ('bevel', 'metal', 'gradient'):
                lit = np.zeros_like(mask)
                dark = np.zeros_like(mask)
                for i in range(1, e + 1):
                    lit |= outside(-i, 0) | outside(0, -i)
                    dark |= outside(i, 0) | outside(0, i)
                shade[dark] = np.minimum(shade[dark], 1)
                shade[lit & ~dark] = np.maximum(shade[lit & ~dark], 3)
                corner = outside(-1, -1) & lit & ~dark
                if mode != 'gradient':
                    shade[corner] = 4
        cols = np.array(rp, np.uint8)[shade[mask]]
        self._put(mask, cols, idx)
        return mask

    def paint(self, mask, color, idx_from=None):
        """Detalhe de uma cor só (runas, faixas, olhos); fica com o dono do pixel anterior."""
        self.rgb[mask] = color
        self.alpha[mask] = 255
        if idx_from is not None:
            self.owner[mask] = idx_from

    def pixel(self, x, y, color, a=255):
        """Um pixel em unidades (ocupa k×k)."""
        k = self.k
        x0, y0 = int(round(x * k)), int(round(y * k))
        n = max(1, int(round(k)))
        self.rgb[y0:y0 + n, x0:x0 + n] = color
        self.alpha[y0:y0 + n, x0:x0 + n] = a

    def dot(self, x, y, color, a=255):
        """Um pixel físico (detalhe fino só no 64)."""
        x0, y0 = int(round(x * self.k)), int(round(y * self.k))
        if 0 <= x0 < self.res and 0 <= y0 < self.res:
            self.rgb[y0, x0] = color
            self.alpha[y0, x0] = a

    # ---------------------------------------------------------------- acabamento
    def outline(self, base=(18, 10, 26)):
        a = self.alpha > 0
        res = self.res
        w = max(1, int(round(self.k)))
        out = np.zeros_like(a)
        src_owner = np.full((res, res), -1, np.int32)
        for dy in range(-w, w + 1):
            for dx in range(-w, w + 1):
                if abs(dx) + abs(dy) > w or (dx == 0 and dy == 0):
                    continue
                sh = np.zeros_like(a)
                so = np.full((res, res), -1, np.int32)
                ys = slice(max(0, dy), res + min(0, dy))
                yd = slice(max(0, -dy), res + min(0, -dy))
                xs = slice(max(0, dx), res + min(0, dx))
                xd = slice(max(0, -dx), res + min(0, -dx))
                sh[yd, xd] = a[ys, xs]
                so[yd, xd] = self.owner[ys, xs]
                new = sh & ~a & ~out
                src_owner[new] = so[new]
                out |= sh & ~a
        ys, xs = np.nonzero(out)
        for y, x in zip(ys, xs):
            o = src_owner[y, x]
            c = self.ramps[o][0] if o >= 0 else base
            self.rgb[y, x] = mix(base, c, 0.35)
            self.alpha[y, x] = 255
        self.owner[out] = -2

    def glow(self, color, radius=2.0, strength=150, mask=None):
        """Halo translúcido em volta (por fora do desenho)."""
        a = (self.alpha > 0) if mask is None else mask
        res = self.res
        r = radius * self.k
        yy, xx = np.mgrid[-int(r) - 1:int(r) + 2, -int(r) - 1:int(r) + 2]
        ker = np.clip(1 - np.sqrt(xx ** 2 + yy ** 2) / (r + 0.5), 0, 1)
        acc = np.zeros((res, res))
        ys, xs = np.nonzero(a)
        h = ker.shape[0] // 2
        for y, x in zip(ys, xs):
            y0, y1 = max(0, y - h), min(res, y + h + 1)
            x0, x1 = max(0, x - h), min(res, x + h + 1)
            acc[y0:y1, x0:x1] = np.maximum(acc[y0:y1, x0:x1], ker[y0 - y + h:y1 - y + h, x0 - x + h:x1 - x + h])
        empty = self.alpha == 0
        # pixel art: poucos degraus de alfa
        lv = np.where(acc > 0.66, strength, np.where(acc > 0.33, strength * 0.55, 0)).astype(np.uint8)
        put = empty & (lv > 0)
        self.rgb[put] = color
        self.alpha[put] = lv[put]

    def sparkle(self, x, y, color=(255, 255, 230), size=1):
        """Brilho em cruz (4 pontas)."""
        self.pixel(x, y, color)
        for d in range(1, size + 1):
            a = 255 if d < size else 170
            for dx, dy in ((d, 0), (-d, 0), (0, d), (0, -d)):
                self.pixel(x + dx, y + dy, color, a)

    def image(self):
        return Image.fromarray(np.dstack([self.rgb, self.alpha]), 'RGBA')
