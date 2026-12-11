import math
import numpy as np
from px import Sprite, mix
from pal import *


def curve_blade(s, base, tip, w0, bow, edge_taper=0.82, steps=40):
    """Lâmina curva: devolve (máscara, pontos da linha do fio)."""
    bx, by = base; tx, ty = tip
    dx, dy = tx - bx, ty - by
    L = math.hypot(dx, dy)
    ux, uy = dx / L, dy / L
    px_, py_ = uy, -ux  # perpendicular para cima/esquerda quando a lâmina sobe à direita
    if px_ > 0: px_, py_ = -px_, -py_
    top, bot, mid = [], [], []
    for i in range(steps + 1):
        t = i / steps
        b = bow * math.sin(math.pi * t * 0.9)
        cx = bx + dx * t + px_ * b
        cy = by + dy * t + py_ * b
        w = w0 * (1 - 0.18 * t) if t < edge_taper else w0 * (1 - 0.18 * edge_taper) * max(0.0, (1 - t) / (1 - edge_taper))
        top.append((cx + px_ * w * 0.5, cy + py_ * w * 0.5))
        bot.append((cx - px_ * w * 0.5, cy - py_ * w * 0.5))
        mid.append((cx - px_ * w * 0.18, cy - py_ * w * 0.18))
    return s.poly(top + bot[::-1]), bot, mid, (ux, uy), (px_, py_)


def dragon_katana(s):
    base, tip = (10.2, 21.8), (29.6, 2.4)
    # cabo com amarração
    handle = s.line((3.6, 28.4), (9.4, 22.6), 3.0)
    s.part(handle, BLACK, 'bevel')
    for i in range(5):
        t = 0.12 + i * 0.19
        x = 3.6 + (9.4 - 3.6) * t; y = 28.4 + (22.6 - 28.4) * t
        s.paint(s.circle(x, y, 0.75 if s.hi else 0.6), CLOTH_RED[3] if i % 2 == 0 else CLOTH_RED[2])
        if s.hi:
            s.paint(s.circle(x - 0.25, y - 0.25, 0.3), CLOTH_RED[4])
    # pomo: cabeça de dragão estilizada
    s.part(s.circle(3.0, 29.0, 1.9), GOLD, 'sphere')
    s.pixel(2.4, 28.4, RUBY[3])
    # lâmina curva vermelha
    blade, edge, mid, ax, pp = curve_blade(s, base, tip, 2.7, 0.9, edge_taper=0.84)
    s.part(blade, RED, 'metal', axis=ax, band=0.16)
    # hamon (linha clara perto do fio)
    hm = s.path(mid[2:34], 0.45 if s.hi else 0.7)
    s.paint(hm & blade, RED[4] if s.hi else RED[3])
    if s.hi:
        hm2 = s.path(mid[6:30:2], 0.25)
        s.paint(hm2 & blade, (255, 220, 200))
    # espinhos dourados do dragão ao longo das costas da lâmina
    for t in (0.05, 0.13, 0.21):
        i = int(t * 40)
        bx_, by_ = edge[i][0] + pp[0] * 2.4, edge[i][1] + pp[1] * 2.4
        a = (bx_ - ax[0] * 1.1, by_ - ax[1] * 1.1)
        b = (bx_ + ax[0] * 1.1, by_ + ax[1] * 1.1)
        c = (bx_ + pp[0] * 2.3 + ax[0] * 1.3, by_ + pp[1] * 2.3 + ax[1] * 1.3)
        s.part(s.poly([a, b, c]), GOLD, 'bevel')
    # habaki
    s.part(s.line((9.4, 22.6), (11.0, 21.0), 3.6), GOLD, 'metal', axis=(1, -1))
    # tsuba (guarda oval) com olho de rubi
    ang = math.atan2(-1, 1)
    s.part(s.ellipse(9.4, 22.6, 1.3, 4.3, ang), GOLD, 'bevel')
    s.part(s.circle(9.4, 22.6, 0.95), RUBY, 'sphere')
    s.outline()
    s.glow((255, 90, 50), 1.6, 120, mask=blade)
    s.sparkle(28.0, 5.5, (255, 236, 200), 1)
    if s.hi:
        s.sparkle(21.0, 6.0, (255, 200, 160), 1)


def stormbreaker(s):
    # cabo
    handle = s.line((4.0, 28.6), (17.5, 15.1), 2.6)
    s.part(handle, WOOD, 'metal', axis=(1, -1), band=0.12)
    for t in (0.18, 0.5, 0.78):
        x = 4.0 + 13.5 * t; y = 28.6 - 13.5 * t
        s.part(s.line((x - 0.6, y + 0.6), (x + 0.6, y - 0.6), 3.4), GOLD, 'bevel')
    s.part(s.circle(3.4, 29.2, 1.6), GOLD, 'sphere')
    # cabeça: bloco girado 45°, aço escuro com faces douradas
    cx, cy = 19.6, 11.6
    ang = -math.pi / 4
    def rot(x, y):
        c, sn = math.cos(ang), math.sin(ang)
        return (cx + x * c - y * sn, cy + x * sn + y * c)
    body = s.poly([rot(-3.6, -8.8), rot(3.6, -8.8), rot(3.6, 8.8), rot(-3.6, 8.8)])
    s.part(body, DSTEEL, 'bevel')
    for sgn in (-1, 1):  # faces de impacto douradas
        face = s.poly([rot(-4.3, sgn * 9.4), rot(4.3, sgn * 9.4), rot(4.3, sgn * 7.4), rot(-4.3, sgn * 7.4)])
        s.part(face, GOLD, 'bevel')
    band = s.poly([rot(-4.0, -2.0), rot(4.0, -2.0), rot(4.0, 2.0), rot(-4.0, 2.0)])
    s.part(band, STEEL, 'bevel')
    # runa elétrica no centro
    s.part(s.circle(cx, cy, 1.45), CYAN, 'sphere')
    if s.hi:
        for dx, dy in ((-2.6, 0), (2.6, 0)):
            p = rot(dy, dx)
            s.paint(s.circle(p[0], p[1], 0.35), CYAN[4])
    s.outline()
    s.glow((80, 220, 255), 1.3, 120, mask=s.circle(cx, cy, 1.6))
    # raios
    bolts = [[(25.5, 2.0), (23.6, 4.4), (26.0, 5.0), (24.2, 7.6)],
             [(29.6, 9.0), (27.4, 10.2), (29.2, 11.6), (27.0, 13.4)],
             [(12.6, 3.6), (14.6, 4.4), (13.2, 5.8), (15.2, 6.6)]]
    for b in bolts:
        m = s.path(b, 0.9 if s.hi else 1.0)
        free = m & (s.alpha < 255)
        s.paint(free, (255, 240, 120))
        if s.hi:
            s.paint(s.path(b, 0.35) & free, (255, 255, 235))
    s.sparkle(26.8, 3.2, (220, 250, 255), 1)


def br_helmet(s):
    # domo de aço
    dome = s.ellipse(16, 15.5, 11.2, 11.8) & s.rect(0, 0, 32, 24.5)
    s.part(dome, STEEL, 'sphere')
    # proteções laterais (bochechas)
    for sgn in (-1, 1):
        x0 = 16 + sgn * 6.5
        cheek = s.poly([(x0, 17.5), (16 + sgn * 11.4, 16.5), (16 + sgn * 10.6, 26.2), (x0 + sgn * 0.6, 28.2)])
        s.part(cheek, STEEL, 'bevel')
        for ry in (20.0, 23.5):
            s.part(s.circle(16 + sgn * 9.2, ry, 0.7), GOLD, 'sphere')
    # faixa dourada na testa
    brow = s.poly([(5.2, 13.2), (26.8, 13.2), (26.4, 15.4), (5.6, 15.4)]) & dome
    s.part(brow, GOLD, 'metal', axis=(1, 0), band=0.0)
    # viseira ciano luminosa
    visor = s.poly([(7.2, 16.6), (24.8, 16.6), (23.6, 19.6), (8.4, 19.6)])
    s.part(visor, CYAN, 'gradient', axis=(0, 1))
    nose = s.poly([(15.0, 19.6), (17.0, 19.6), (16.6, 25.4), (15.4, 25.4)])
    s.part(nose, GOLD, 'bevel')
    # crista dourada (moicano) com detalhe
    crest = s.poly([(13.2, 5.8), (16, 0.8), (18.8, 5.8), (18.4, 13.0), (13.6, 13.0)])
    s.part(crest, GOLD, 'bevel')
    s.part(s.poly([(15.0, 4.6), (16, 2.6), (17.0, 4.6), (16.8, 12.6), (15.2, 12.6)]), CLOTH_RED, 'gradient', axis=(0, 1))
    # rebites do domo
    for x in (8.0, 11.5, 20.5, 24.0):
        s.part(s.circle(x, 12.0 if x in (11.5, 20.5) else 13.0, 0.6), GOLD, 'sphere')
    s.outline()
    s.glow((60, 230, 255), 1.6, 130, mask=visor)
    if s.hi:
        s.paint(s.rect(9.0, 17.2, 23.0, 17.6), (230, 255, 255))
    s.sparkle(23.0, 7.0, (255, 255, 220), 1)


ITEMS_A = [
    ('dragon_katana', 'Dragon Katana', 'lendario', dragon_katana),
    ('stormbreaker', 'Stormbreaker', 'lendario', stormbreaker),
    ('battle_royale_helmet', 'Battle Royale Helmet', 'lendario', br_helmet),
]
