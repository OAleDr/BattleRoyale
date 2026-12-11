import math
import numpy as np
from px import Sprite, mix
from pal import *


def blade_shape(s, base, tip, width_fn, off_fn=lambda t: 0.0, steps=48):
    bx, by = base; tx, ty = tip
    dx, dy = tx - bx, ty - by
    L = math.hypot(dx, dy)
    ux, uy = dx / L, dy / L
    px_, py_ = uy, -ux
    if px_ > 0: px_, py_ = -px_, -py_
    top, bot, mid = [], [], []
    for i in range(steps + 1):
        t = i / steps
        o = off_fn(t)
        cx = bx + dx * t + px_ * o; cy = by + dy * t + py_ * o
        w = width_fn(t)
        top.append((cx + px_ * w / 2, cy + py_ * w / 2))
        bot.append((cx - px_ * w / 2, cy - py_ * w / 2))
        mid.append((cx, cy))
    return s.poly(top + bot[::-1]), top, bot, mid, (ux, uy), (px_, py_)


def taper(w0, start=0.7, end_w=0.0):
    return lambda t: w0 if t < start else w0 * (1 - (t - start) / (1 - start)) + end_w


# ------------------------------------------------------------------ Void Dagger
def void_dagger(s):
    handle = s.line((5.0, 27.0), (10.4, 21.6), 2.5)
    s.part(handle, BLACK, 'bevel')
    for i in range(4):
        t = 0.15 + i * 0.23
        x = 5.0 + 5.4 * t; y = 27.0 - 5.4 * t
        s.paint(s.line((x - 0.5, y - 0.5), (x + 0.5, y + 0.5), 0.55 if s.hi else 0.8) & handle, PURPLE[2])
    s.part(s.circle(4.0, 28.0, 2.0), VOID, 'sphere')
    s.part(s.circle(3.6, 27.6, 0.9), PURPLE, 'sphere')
    # lâmina ondulada (kris)
    blade, top, bot, mid, ax, pp = blade_shape(
        s, (11.2, 20.8), (26.5, 5.5), taper(3.6, 0.55), lambda t: 0.65 * math.sin(t * math.pi * 3.0) * (1 - t * 0.5))
    s.part(blade, VOID, 'metal', axis=ax, band=0.0)
    # fio violeta brilhante nas duas bordas
    s.paint(s.path(top[2:47], 0.55 if s.hi else 0.9) & blade, PURPLE[3])
    s.paint(s.path(bot[2:47], 0.55 if s.hi else 0.9) & blade, PURPLE[2])
    if s.hi:
        s.paint(s.path(top[4:44:3], 0.25) & blade, PURPLE[4])
        # runas pontilhadas no centro
        for i in (8, 15, 22, 29):
            s.paint(s.circle(mid[i][0], mid[i][1], 0.38), (210, 160, 255))
    else:
        for i in (10, 24):
            s.pixel(mid[i][0] - 0.5, mid[i][1] - 0.5, PURPLE[4])
    # guarda com chifres virados para a ponta
    gx, gy = 10.9, 21.1
    for sgn in (-1, 1):
        ex, ey = gx + pp[0] * sgn * 4.0, gy + pp[1] * sgn * 4.0
        arm = s.line((gx, gy), (ex, ey), 1.9)
        s.part(arm, DSTEEL, 'bevel')
        horn = s.poly([(ex - pp[0] * sgn * 0.2 - ax[0] * 1.0, ey - pp[1] * sgn * 0.2 - ax[1] * 1.0),
                       (ex + pp[0] * sgn * 1.2, ey + pp[1] * sgn * 1.2),
                       (ex + ax[0] * 3.4 + pp[0] * sgn * 0.6, ey + ax[1] * 3.4 + pp[1] * sgn * 0.6)])
        s.part(horn, DSTEEL, 'bevel')
    s.part(s.circle(gx, gy, 1.35), PURPLE, 'sphere')
    s.outline(base=(14, 6, 22))
    s.glow((150, 70, 230), 1.7, 130, mask=blade)
    s.sparkle(24.5, 9.5 if s.hi else 10, (230, 200, 255), 1)
    s.pixel(28.5, 3.0, PURPLE[4], 200)
    s.pixel(21.0, 4.0, PURPLE[3], 170)


# ------------------------------------------------------------------ Phoenix Bow
def bezier(p0, c, p1, n=40):
    pts = []
    for i in range(n + 1):
        t = i / n
        x = (1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * c[0] + t ** 2 * p1[0]
        y = (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * c[1] + t ** 2 * p1[1]
        pts.append((x, y))
    return pts


def phoenix_bow(s):
    A, B, C = (8.0, 2.6), (29.4, 24.0), (5.0, 27.0)
    arc = bezier(A, C, B, 48)
    # corda
    s.paint(s.line((A[0] + 0.6, A[1] + 0.6), (B[0] - 0.6, B[1] - 0.6), 0.45 if s.hi else 0.8), (236, 226, 200))
    # penas de fogo saindo para fora do arco
    for i in range(3, 46, 4):
        if 19 <= i <= 29:
            continue
        x, y = arc[i]
        x2, y2 = arc[i + 1]
        tx, ty = x2 - x, y2 - y
        L = math.hypot(tx, ty); tx, ty = tx / L, ty / L
        nx, ny = ty, -tx  # para fora (lado oposto à corda)
        if nx * (16 - x) + ny * (16 - y) > 0:
            nx, ny = -nx, -ny
        ln = 3.4 if (i < 12 or i > 36) else 2.6
        back = -1 if i < 24 else 1  # penas inclinadas para as pontas
        tipx = x + nx * ln + tx * back * -1.6
        tipy = y + ny * ln + ty * back * -1.6
        f = s.poly([(x - tx * 1.2, y - ty * 1.2), (x + tx * 1.2, y + ty * 1.2), (tipx, tipy)])
        s.part(f, FIRE, 'gradient', axis=(nx, ny))
    limb = s.path(arc, 2.3)
    s.part(limb, RED, 'bevel')
    s.paint(s.path(arc[2:47], 0.5 if s.hi else 0.8) & limb, FIRE[3])
    # pontas douradas
    for p in (arc[0], arc[-1]):
        s.part(s.circle(p[0], p[1], 1.4), GOLD, 'sphere')
    # empunhadura com cabeça de fênix
    gx, gy = arc[24]
    tx, ty = arc[26][0] - arc[22][0], arc[26][1] - arc[22][1]
    L = math.hypot(tx, ty); tx, ty = tx / L, ty / L
    grip = s.line((gx - tx * 3.2, gy - ty * 3.2), (gx + tx * 3.2, gy + ty * 3.2), 3.2)
    s.part(grip, GOLD, 'metal', axis=(tx, ty), band=0.15)
    for d in (-1.6, 0.0, 1.6):
        s.paint(s.line((gx + tx * d - ty * 1.4, gy + ty * d + tx * 1.4), (gx + tx * d + ty * 1.4, gy + ty * d - tx * 1.4), 0.5 if s.hi else 0.7) & grip, LEATHER[2])
    head = s.poly([(gx - 1.2, gy - 1.6), (gx - 5.6, gy + 1.2), (gx - 1.0, gy + 1.9)])
    s.part(head, GOLD, 'bevel')
    s.pixel(gx - 2.4, gy + 0.2, RUBY[3])
    s.outline(base=(30, 8, 6))
    s.glow((255, 130, 40), 1.6, 120)
    # brasas
    for x, y, c in ((3.0, 9.0, FIRE[4]), (13.0, 30.0, FIRE[3]), (2.0, 19.0, FIRE[3]), (20.0, 29.5, FIRE[4])):
        s.pixel(x, y, c, 220)
    s.sparkle(26.5, 6.5, (255, 240, 190), 1)


# ------------------------------------------------------------------ Frostblade
def frostblade(s):
    handle = s.line((4.2, 27.8), (9.6, 22.4), 2.6)
    s.part(handle, BLUE, 'bevel')
    for i in range(4):
        t = 0.14 + i * 0.24
        x = 4.2 + 5.4 * t; y = 27.8 - 5.4 * t
        s.paint(s.line((x - 0.55, y - 0.55), (x + 0.55, y + 0.55), 0.55 if s.hi else 0.8) & handle, BLUE[3])
    pom = s.poly([(3.2, 26.4), (5.0, 28.6), (3.2, 30.8), (1.4, 28.6)])
    s.part(pom, ICE, 'bevel')
    blade, top, bot, mid, ax, pp = blade_shape(s, (10.8, 21.2), (29.4, 2.6), taper(3.6, 0.74))
    # espinhos de cristal nas bordas
    for i, side in ((10, 1), (17, -1), (24, 1), (31, -1), (36, 1)):
        edge = top if side > 0 else bot
        x, y = edge[i]
        n = (pp[0] * side, pp[1] * side)
        sp = s.poly([(x - ax[0] * 1.3, y - ax[1] * 1.3), (x + ax[0] * 0.9, y + ax[1] * 0.9),
                     (x + n[0] * 2.3 + ax[0] * 1.6, y + n[1] * 2.3 + ax[1] * 1.6)])
        s.part(sp, ICE, 'bevel')
    s.part(blade, ICE, 'metal', axis=ax, band=0.18)
    # fenda central (veio de gelo profundo)
    s.paint(s.path(mid[3:34], 0.5 if s.hi else 0.8) & blade, ICE[1])
    if s.hi:
        s.paint(s.path(mid[4:33:4], 0.22) & blade, ICE[4])
        for i in (12, 26):
            # facetas
            s.paint(s.line(mid[i], top[i + 3], 0.25) & blade, ICE[4])
    # guarda de estilhaços de gelo
    gx, gy = 10.2, 21.8
    for sgn in (-1, 1):
        sh = s.poly([(gx + pp[0] * sgn * 0.8 - ax[0] * 1.2, gy + pp[1] * sgn * 0.8 - ax[1] * 1.2),
                     (gx + pp[0] * sgn * 0.8 + ax[0] * 1.4, gy + pp[1] * sgn * 0.8 + ax[1] * 1.4),
                     (gx + pp[0] * sgn * 5.2 + ax[0] * 1.8, gy + pp[1] * sgn * 5.2 + ax[1] * 1.8)])
        s.part(sh, ICE, 'bevel')
    s.part(s.circle(gx, gy, 1.5), DIAMOND, 'sphere')
    s.outline(base=(8, 16, 40))
    s.glow((150, 220, 255), 1.6, 120, mask=blade)
    s.sparkle(27.0, 7.0, (240, 252, 255), 1)
    s.pixel(19.5, 4.5, (220, 245, 255), 190)
    s.pixel(30.0, 9.0, (200, 236, 255), 160)


# ------------------------------------------------------------------ Ranger Pickaxe
def thick_curve(s, pts, w0, w_mid):
    n = len(pts) - 1
    top, bot = [], []
    for i, (x, y) in enumerate(pts):
        a = pts[max(0, i - 1)]; b = pts[min(n, i + 1)]
        tx, ty = b[0] - a[0], b[1] - a[1]
        L = math.hypot(tx, ty) or 1
        nx, ny = -ty / L, tx / L
        t = i / n
        w = w0 + (w_mid - w0) * math.sin(math.pi * t)
        top.append((x + nx * w / 2, y + ny * w / 2)); bot.append((x - nx * w / 2, y - ny * w / 2))
    return s.poly(top + bot[::-1]), top, bot


def ranger_pickaxe(s):
    head_pts = bezier((5.0, 8.4), (21.0, -1.0), (23.6, 27.0), 40)
    handle = s.line((4.0, 28.6), (19.6, 13.0), 2.6)
    s.part(handle, WOOD, 'metal', axis=(1, -1), band=0.12)
    # amarração de couro
    for i in range(4):
        t = 0.06 + i * 0.07
        x = 4.0 + 15.6 * t; y = 28.6 - 15.6 * t
        s.paint(s.line((x - 0.8, y - 0.8), (x + 0.8, y + 0.8), 0.7 if s.hi else 0.9) & handle, LEATHER[3] if i % 2 else LEATHER[2])
    s.part(s.circle(3.6, 29.0, 1.3), STEEL, 'sphere')
    head, top, bot = thick_curve(s, head_pts, 1.0, 5.2)
    s.part(head, STEEL, 'bevel')
    # gume afiado (brilho do fio interno)
    s.paint(s.path(bot[3:38], 0.45 if s.hi else 0.8) & head, STEEL[4])
    # colar de ferro com rebites
    col = s.poly([(14.2, 14.6), (17.8, 11.0), (21.2, 14.4), (17.6, 18.0)])
    s.part(col, DSTEEL, 'bevel')
    for x, y in ((16.6, 13.4), (18.8, 15.6)):
        s.part(s.circle(x, y, 0.55), GREY, 'sphere')
    s.outline(base=(20, 16, 14))
    s.sparkle(9.5, 3.5, (255, 255, 240), 1)


# ------------------------------------------------------------------ Scout Armor
def scout_armor(s):
    body = s.poly([(5.6, 5.4), (11.6, 3.6), (13.6, 7.6), (18.4, 7.6), (20.4, 3.6), (26.4, 5.4),
                   (28.8, 11.4), (25.0, 13.0), (24.8, 27.4), (7.2, 27.4), (7.0, 13.0), (3.2, 11.4)])
    s.part(body, LEATHER, 'bevel')
    # painéis verdes
    for sgn in (-1, 1):
        x0 = 16 + sgn * 1.6; x1 = 16 + sgn * 7.8
        pnl = s.poly([(x0, 9.4), (x1, 8.4), (x1 - sgn * 0.4, 20.4), (x0, 21.0)])
        s.part(pnl, GREEN, 'bevel')
        sh = s.poly([(16 + sgn * 5.0, 4.6), (16 + sgn * 10.2, 5.8), (16 + sgn * 12.4, 11.0), (16 + sgn * 8.8, 12.0)])
        s.part(sh, GREEN, 'bevel')
        if s.hi:
            for k in range(3):
                s.paint(s.line((16 + sgn * (6.0 + k * 1.6), 6.0 + k * 1.4), (16 + sgn * (7.6 + k * 1.6), 6.4 + k * 1.4), 0.25), GREEN[4])
    # costura central
    s.paint(s.rect(15.6, 8.0, 16.4, 22.0), LEATHER[1])
    if s.hi:
        for y in np.arange(8.8, 21.5, 1.4):
            s.paint(s.rect(15.2, y, 16.8, y + 0.3), LEATHER[3])
    # alça diagonal com fivela
    strap = s.line((9.8, 6.4), (23.4, 20.6), 2.0)
    s.part(strap, LEATHER, 'metal', axis=(1, 1.05))
    buckle = s.rect(14.6, 11.4, 18.2, 14.8)
    s.part(buckle, STEEL, 'bevel')
    s.paint(s.rect(15.6, 12.4, 17.2, 13.8), LEATHER[1])
    # cinto com bolsas
    belt = s.rect(7.0, 21.4, 25.0, 24.0)
    s.part(belt, LEATHER, 'metal', axis=(1, 0))
    s.part(s.rect(14.6, 21.0, 17.4, 24.4), GOLD, 'bevel')
    s.paint(s.rect(15.4, 21.8, 16.6, 23.6), LEATHER[1])
    for x in (8.4, 20.2):
        pouch = s.rect(x, 22.6, x + 3.6, 27.0)
        s.part(pouch, GREEN, 'bevel')
        s.part(s.rect(x, 22.4, x + 3.6, 24.0), GREEN, 'flat')
        s.part(s.circle(x + 1.8, 23.9, 0.55), STEEL, 'sphere')
    s.outline(base=(16, 14, 8))
    s.sparkle(24.0, 5.0, (240, 255, 230), 1)


# ------------------------------------------------------------------ Ore Compass
def ore_compass(s):
    cx, cy = 16, 17
    s.part(s.circle(16, 3.4, 2.2) & ~s.circle(16, 3.4, 1.0), GOLD, 'bevel')  # argola
    s.part(s.circle(cx, cy, 12.6), BLUE, 'bevel')
    s.part(s.circle(cx, cy, 11.2) & ~s.circle(cx, cy, 10.0), GOLD, 'metal', axis=(1, 0))
    face = s.circle(cx, cy, 10.0)
    s.part(face, DSTEEL, 'sphere')
    # marcas de grau
    for k in range(16):
        a = k * math.pi / 8
        r0 = 8.6 if k % 2 else 7.8
        s.paint(s.line((cx + math.cos(a) * r0, cy + math.sin(a) * r0), (cx + math.cos(a) * 9.6, cy + math.sin(a) * 9.6), 0.35 if s.hi else 0.6), STEEL[3])
    # gemas de minério nos pontos cardeais
    gems = ((0, -1, DIAMOND), (1, 0, EMERALD), (0, 1, GOLD), (-1, 0, RUBY))
    for dx, dy, rp in gems:
        x, y = cx + dx * 11.0, cy + dy * 11.0
        g = s.poly([(x, y - 1.8), (x + 1.8, y), (x, y + 1.8), (x - 1.8, y)])
        s.part(g, rp, 'bevel')
    # rosa dos ventos tênue
    if s.hi:
        for a in (math.pi / 4, 3 * math.pi / 4, 5 * math.pi / 4, 7 * math.pi / 4):
            s.paint(s.line((cx, cy), (cx + math.cos(a) * 6.0, cy + math.sin(a) * 6.0), 0.3), DSTEEL[4])
    # agulha: ponta de diamante (nordeste) e cauda vermelha
    a = -math.pi / 4
    ux, uy = math.cos(a), math.sin(a)
    nx, ny = -uy, ux
    n1 = s.poly([(cx + ux * 8.2, cy + uy * 8.2), (cx + nx * 1.5, cy + ny * 1.5), (cx - nx * 1.5, cy - ny * 1.5)])
    s.part(n1, DIAMOND, 'bevel')
    n2 = s.poly([(cx - ux * 6.6, cy - uy * 6.6), (cx + nx * 1.5, cy + ny * 1.5), (cx - nx * 1.5, cy - ny * 1.5)])
    s.part(n2, RED, 'bevel')
    s.part(s.circle(cx, cy, 1.3), GOLD, 'sphere')
    s.outline(base=(8, 12, 30))
    s.glow((120, 240, 240), 1.2, 110, mask=n1)
    # reflexo no vidro
    s.paint(s.line((cx - 6.4, cy - 3.6), (cx - 3.6, cy - 6.4), 0.6 if s.hi else 0.9) & face, (180, 196, 230))
    s.sparkle(26.0, 7.0, (230, 250, 255), 1)


# ------------------------------------------------------------------ Golden Heart
def golden_heart(s):
    heart = s.circle(10.6, 12.0, 6.8) | s.circle(21.4, 12.0, 6.8) | s.poly([(4.2, 14.4), (27.8, 14.4), (16, 28.6)])
    s.part(heart, GOLD, 'sphere')
    inner = s.circle(11.4, 12.8, 4.6) | s.circle(20.6, 12.8, 4.6) | s.poly([(7.0, 14.6), (25.0, 14.6), (16, 24.6)])
    rim = heart & ~inner
    s.part(inner, GOLD, 'bevel')
    # gravura (linha funda entre a borda e o centro)
    edge = inner & ~(s.circle(11.4, 12.8, 4.0) | s.circle(20.6, 12.8, 4.0) | s.poly([(7.8, 14.8), (24.2, 14.8), (16, 23.6)]))
    s.paint(edge, GOLD[1])
    # núcleo de rubi
    core = s.poly([(16, 10.4), (19.6, 14.4), (16, 19.8), (12.4, 14.4)])
    s.part(core, RUBY, 'bevel')
    if s.hi:
        s.paint(s.poly([(16, 11.4), (17.4, 13.4), (16, 13.4), (14.8, 13.0)]), RUBY[4])
    s.outline(base=(40, 16, 6))
    s.glow((255, 200, 80), 1.6, 120)
    s.sparkle(8.0, 8.4, (255, 255, 235), 1 if not s.hi else 2)
    s.sparkle(25.6, 22.4, (255, 240, 200), 1)
    s.pixel(28.5, 5.0, (255, 230, 150), 200)
    s.pixel(4.0, 23.0, (255, 230, 150), 170)


# ------------------------------------------------------------------ Ender Blink Orb
def ring_mask(s, cx, cy, rx, ry, ang, w):
    return s.ellipse(cx, cy, rx + w / 2, ry + w / 2, ang) & ~s.ellipse(cx, cy, rx - w / 2, max(0.3, ry - w / 2), ang)


def ender_orb(s):
    cx, cy = 16, 16
    ang = -0.42
    ring = ring_mask(s, cx, cy, 14.0, 4.0, ang, 1.4)
    yy, xx = np.mgrid[0:s.res, 0:s.res]
    # metade de trás do anel (acima do eixo) vai antes da esfera
    c, sn = math.cos(ang), math.sin(ang)
    v = -(xx + 0.5 - cx * s.k) * sn + (yy + 0.5 - cy * s.k) * c
    back = ring & (v < 0)
    front = ring & (v >= 0)
    s.part(back, CYAN, 'flat')
    orb = s.circle(cx, cy, 9.6)
    s.part(orb, PURPLE, 'sphere')
    # redemoinho
    sw = []
    for i in range(60):
        t = i / 59
        a = t * math.pi * 2.6 + 0.6
        r = 1.0 + t * 7.4
        sw.append((cx + math.cos(a) * r, cy + math.sin(a) * r * 0.92))
    s.paint(s.path(sw, 1.1 if s.hi else 1.2) & orb, VOID[2])
    if s.hi:
        s.paint(s.path(sw[5:55], 0.35) & orb, PURPLE[4])
    s.part(s.circle(cx, cy, 2.2), CYAN, 'sphere')
    s.pixel(cx - 0.5, cy - 0.5, (240, 255, 255))
    s.part(front, CYAN, 'gradient', axis=(1, 0))
    s.outline(base=(16, 6, 30))
    s.glow((170, 90, 255), 1.6, 120, mask=orb)
    # partículas
    for x, y, col in ((4.0, 6.0, PURPLE[4]), (27.5, 25.0, CYAN[4]), (25.0, 4.5, PURPLE[3]), (6.0, 27.0, PURPLE[3])):
        s.pixel(x, y, col, 220)
    s.paint(s.circle(11.6, 10.4, 1.4 if s.hi else 1.0) & orb, (236, 210, 255))


# ------------------------------------------------------------------ Frost Trap
def frost_trap(s):
    cx, cy = 16, 20
    s.part(s.ellipse(cx, cy + 2.4, 14.4, 6.6), DSTEEL, 'sphere')  # base
    # molas laterais
    for sgn in (-1, 1):
        sp = s.ellipse(cx + sgn * 13.0, cy + 1.8, 2.0, 2.8)
        s.part(sp, STEEL, 'sphere')
        s.paint(s.rect(cx + sgn * 13.0 - 2.0, cy + 1.4, cx + sgn * 13.0 + 2.0, cy + 2.0) & sp, STEEL[1])
    # placa central com runa de floco de neve
    plate = s.ellipse(cx, cy + 1.6, 5.2, 2.6)
    s.part(plate, ICE, 'gradient', axis=(0, 1))
    # mandíbulas (anel) com dentes de gelo
    jaw = ring_mask(s, cx, cy, 11.4, 5.0, 0, 1.8)
    # dentes de trás (apontando para cima)
    teeth_back, teeth_front = [], []
    for k in range(-4, 5):
        x = cx + k * 2.45
        e = math.sqrt(max(0.0, 1 - ((x - cx) / 11.4) ** 2))
        yb = cy - 5.0 * e
        yf = cy + 5.0 * e
        h = 4.6 - abs(k) * 0.45
        teeth_back.append(s.poly([(x - 1.0, yb), (x + 1.0, yb), (x, yb - h)]))
        if abs(k) < 4:
            teeth_front.append(s.poly([(x - 1.0, yf), (x + 1.0, yf), (x, yf - h * 0.9)]))
    for t in teeth_back:
        s.part(t, ICE, 'bevel')
    s.part(jaw, STEEL, 'bevel')
    for t in teeth_front:
        s.part(t, ICE, 'bevel')
    # floco de neve
    fx, fy = cx, cy + 1.4
    w = 0.35 if s.hi else 0.6
    for a in (0, math.pi / 3, 2 * math.pi / 3):
        dx, dy = math.cos(a) * 3.2, math.sin(a) * 1.4
        s.paint(s.line((fx - dx, fy - dy), (fx + dx, fy + dy), w) & plate, (240, 252, 255))
    s.outline(base=(8, 14, 34))
    s.glow((140, 220, 255), 1.3, 110, mask=plate)
    # cristais de gelo soltos
    for x, y in ((3.0, 8.0), (28.0, 9.5), (24.0, 4.0)):
        s.sparkle(x, y, (220, 246, 255), 1)


# ------------------------------------------------------------------ Cornucopia Chest
def cornucopia_chest(s):
    # raios de luz atrás
    for a in (-1.15, -0.55, 0.0, 0.55, 1.15):
        ux, uy = math.sin(a), -math.cos(a)
        ray = s.poly([(16 - 1.6, 13.0), (16 + 1.6, 13.0), (16 + ux * 15 + uy * 2.0, 13.0 + uy * 15 - ux * 2.0),
                      (16 + ux * 15 - uy * 2.0, 13.0 + uy * 15 + ux * 2.0)])
        free = ray & (s.alpha == 0)
        s.rgb[free] = (255, 214, 90)
        s.alpha[free] = 150
    # tampa aberta (interior visível)
    lid = s.poly([(6.4, 6.0), (25.6, 6.0), (27.6, 13.6), (4.4, 13.6)])
    s.part(lid, WOOD, 'bevel')
    s.part(s.poly([(8.4, 7.6), (23.6, 7.6), (25.0, 12.6), (7.0, 12.6)]), WOOD, 'gradient', axis=(0, 1))
    s.part(s.poly([(6.4, 6.0), (25.6, 6.0), (25.9, 7.2), (6.1, 7.2)]), PURPLE, 'bevel')
    # brilho do tesouro
    glowband = s.poly([(4.6, 12.8), (27.4, 12.8), (27.0, 15.4), (5.0, 15.4)])
    s.part(glowband, GOLD, 'gradient', axis=(0, -1))
    for x, rp in ((9.0, RUBY), (13.0, EMERALD), (19.6, DIAMOND), (23.4, PURPLE)):
        s.part(s.poly([(x, 11.6), (x + 1.4, 13.0), (x, 14.4), (x - 1.4, 13.0)]), rp, 'bevel')
    s.part(s.circle(16.2, 13.0, 1.6), GOLD, 'sphere')
    # corpo
    body = s.rect(4.0, 15.0, 28.0, 28.4)
    s.part(body, WOOD, 'bevel')
    if s.hi:
        for y in (18.6, 22.2, 25.6):
            s.paint(s.rect(4.8, y, 27.2, y + 0.3), WOOD[1])
    for x0 in (4.0, 24.4):
        s.part(s.rect(x0, 15.0, x0 + 3.6, 28.4), PURPLE, 'bevel')
    s.part(s.rect(4.0, 15.0, 28.0, 17.2), PURPLE, 'metal', axis=(1, 0))
    # cantoneiras douradas
    for x, y in ((4.0, 15.0), (25.2, 15.0), (4.0, 25.6), (25.2, 25.6)):
        s.part(s.rect(x, y, x + 2.8, y + 2.8), GOLD, 'bevel')
    # fechadura
    lock = s.poly([(13.6, 16.6), (18.4, 16.6), (18.4, 21.0), (16, 23.0), (13.6, 21.0)])
    s.part(lock, GOLD, 'bevel')
    s.part(s.circle(16, 19.2, 1.1), PURPLE, 'sphere')
    s.outline(base=(24, 10, 30))
    s.glow((255, 210, 90), 1.4, 120, mask=glowband)
    s.sparkle(16.0, 3.0, (255, 250, 220), 1 if not s.hi else 2)
    s.pixel(9.0, 3.5, (255, 236, 160), 200)
    s.pixel(23.5, 2.5, (255, 236, 160), 180)


# ------------------------------------------------------------------ Battle Royale Token
def br_token(s):
    cx, cy = 16, 16
    s.part(s.circle(cx, cy, 13.4), GOLD, 'sphere')
    # serrilha
    for k in range(24):
        a = k * math.pi / 12
        s.paint(s.circle(cx + math.cos(a) * 12.6, cy + math.sin(a) * 12.6, 0.45 if s.hi else 0.55), GOLD[1])
    s.part(s.circle(cx, cy, 11.0), GOLD, 'bevel')
    enamel = s.circle(cx, cy, 9.4)
    s.part(enamel, BLUE, 'gradient', axis=(0.4, 1))
    if s.hi:
        s.paint(enamel & ~s.circle(cx, cy, 8.7), BLUE[0])
    # espadas cruzadas
    for sgn in (-1, 1):
        a0 = (cx - sgn * 6.0, cy + 6.0); a1 = (cx + sgn * 5.0, cy - 5.6)
        bl = s.line(a0, a1, 1.6)
        s.part(bl, STEEL, 'metal', axis=(sgn * 11, -11.6), band=0.2)
        g0 = (cx - sgn * 4.6 - 1.6, cy + 4.6 - 1.6 * sgn * -1)
        guard = s.line((cx - sgn * 5.6, cy + 2.8), (cx - sgn * 2.6, cy + 5.8), 1.0)
        s.part(guard, GOLD, 'bevel')
        s.part(s.circle(cx - sgn * 6.4, cy + 6.8, 0.9), GOLD, 'sphere')
    # coroa
    crown = s.poly([(10.4, 13.4), (10.4, 6.6), (13.0, 9.4), (16, 5.0), (19.0, 9.4), (21.6, 6.6), (21.6, 13.4)])
    s.part(crown, GOLD, 'bevel')
    s.part(s.rect(10.4, 11.8, 21.6, 13.6), GOLD, 'metal', axis=(1, 0))
    for x, rp in ((13.0, RUBY), (16.0, DIAMOND), (19.0, RUBY)):
        s.part(s.circle(x, 12.7, 0.75), rp, 'sphere')
    s.outline(base=(36, 18, 6))
    s.sparkle(8.0, 7.0, (255, 255, 235), 1)
    s.pixel(24.6, 23.6, (255, 240, 200), 200)


ITEMS_B = [
    ('void_dagger', 'Void Dagger', 'lendario', void_dagger),
    ('phoenix_bow', 'Phoenix Bow', 'lendario', phoenix_bow),
    ('frostblade', 'Frostblade', 'lendario', frostblade),
    ('ranger_pickaxe', 'Ranger Pickaxe', 'comum', ranger_pickaxe),
    ('scout_armor', 'Scout Armor', 'incomum', scout_armor),
    ('ore_compass', 'Ore Compass', 'raro', ore_compass),
    ('golden_heart', 'Golden Heart', 'epico', golden_heart),
    ('ender_blink_orb', 'Ender Blink Orb', 'epico', ender_orb),
    ('frost_trap', 'Frost Trap', 'raro', frost_trap),
    ('cornucopia_chest', 'Cornucopia Chest', 'epico', cornucopia_chest),
    ('battle_royale_token', 'Battle Royale Token', 'raro', br_token),
]
