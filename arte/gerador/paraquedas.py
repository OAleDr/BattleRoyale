"""Paraquedas do Battle Royale: modelo 3D (item_display montado no jogador) + texturas em pixel art + prévia.

Uso:  python3 paraquedas.py <pasta resourcepack do plugin> [prévia.png]

Escala de 8 unidades por bloco (o item_display aplica escala 2). O display vai montado no jogador, então o ponto
(8, 8, 8) do modelo fica no topo da cabeça; os ombros ficam em y ~ 4,8.
  - velame em degraus (redondo: cada camada é uma cruz + um quadrado), gomos tingidos com a cor do time;
  - topo branco com respiro dourado;
  - 4 linhas (cordas) dos ombros até a borda do velame, inclinadas 22,5° (pares simétricos).
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

NS = "battleroyale"


def canopy():
    """Gomos em escala de cinza (o jogo multiplica pela cor do time): faixas claras e escuras + costura."""
    t = np.zeros((16, 16, 4), dtype=np.uint8)
    for y in range(16):
        for x in range(16):
            band = (x // 4) % 2
            v = 250 if band == 0 else 168
            v -= (y % 8 == 7) * 22          # costura horizontal
            if x % 4 == 0:
                v -= 30                       # costura entre gomos
            v += int(6 * math.sin((x + y) * 0.9))
            t[y, x] = (max(0, min(255, v)),) * 3 + (255,)
    return t


def canopy_top():
    t = np.zeros((16, 16, 4), dtype=np.uint8)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            v = 246 - int(d * 3)
            if int(d) in (4, 7):
                v -= 26                        # anéis de costura
            t[y, x] = (v, v, min(255, v + 6), 255)
    return t


def gold():
    t = np.zeros((16, 16, 4), dtype=np.uint8)
    for y in range(16):
        for x in range(16):
            c = np.array((214, 162, 28), dtype=float)
            if x == 0 or y == 0:
                c = np.array((255, 228, 128), dtype=float)
            elif x == 15 or y == 15:
                c = np.array((140, 102, 18), dtype=float)
            t[y, x, :3] = np.clip(c + ((x * 7 + y * 3) % 5) * 3, 0, 255)
            t[y, x, 3] = 255
    for i in range(3, 13):
        t[i, 15 - i, :3] = (255, 240, 176)
    return t


def rope():
    t = np.zeros((16, 16, 4), dtype=np.uint8)
    for y in range(16):
        for x in range(16):
            v = 232 if (x + y) % 4 < 2 else 196   # trança
            t[y, x] = (v, v - 8, v - 26, 255)
    return t


def harness():
    t = np.zeros((16, 16, 4), dtype=np.uint8)
    for y in range(16):
        for x in range(16):
            c = (58, 46, 36) if (y % 5) else (92, 74, 54)
            t[y, x] = c + (255,)
    return t


TEXTURES = {"canopy": canopy, "canopy_top": canopy_top, "gold": gold, "rope": rope, "harness": harness}

# ------------------------------------------------------------------ modelo

elements = []  # dict: from, to, tex, tint, rot (axis, angle, origin) | None


def box(a, b, tex, tint=False, rot=None):
    elements.append({"from": tuple(a), "to": tuple(b), "tex": tex, "tint": tint, "rot": rot})


def disc(r, y0, y1, tex, tint=False, lift=0.0):
    """Camada redonda: cruz (dois retângulos) + quadrado nas diagonais; alturas um pouco diferentes contra z-fighting."""
    c = 8.0
    k = round(r * 0.55, 2)
    m = round(r * 0.8, 2)
    box((c - r, y0, c - k), (c + r, y1, c + k), tex, tint)
    box((c - k, y0 + 0.02, c - r), (c + k, y1 + 0.02, c + r), tex, tint)
    box((c - m, y0 + 0.04, c - m), (c + m, y1 + 0.04 + lift, c + m), tex, tint)


def ring(r, w, y0, y1, tex, tint=False):
    """Anel (bainha) do velame: as faixas de fora da cruz + os cantos do octógono."""
    c = 8.0
    k = round(r * 0.55, 2)
    m = round(r * 0.8, 2)
    box((c - k, y0, c - r), (c + k, y1, c - r + w), tex, tint)
    box((c - k, y0, c + r - w), (c + k, y1, c + r), tex, tint)
    box((c - r, y0 + 0.02, c - k), (c - r + w, y1 + 0.02, c + k), tex, tint)
    box((c + r - w, y0 + 0.02, c - k), (c + r, y1 + 0.02, c + k), tex, tint)
    for sx in (-1, 1):
        for sz in (-1, 1):
            x0, z0 = c + sx * m, c + sz * m
            box((min(x0, x0 - sx * w), y0 + 0.04, min(z0, z0 - sz * w)),
                (max(x0, x0 - sx * w), y1 + 0.04, max(z0, z0 - sz * w)), tex, tint)


def build():
    elements.clear()
    # velame em sino (de cima para baixo): respiro, topo branco, camadas tingidas e a bainha mais larga e mais baixa
    box((6.5, 31.6, 6.5), (9.5, 32, 9.5), "gold")
    disc(4.5, 30.6, 31.6, "canopy_top")
    disc(8.5, 28.8, 30.6, "canopy", True)
    disc(12, 26.6, 28.8, "canopy", True)
    disc(14.5, 24.2, 26.6, "canopy", True)
    ring(16, 3.0, 21.2, 24.2, "canopy", True)
    # acabamento dourado na barra da bainha
    ring(16.15, 0.6, 20.8, 21.2, "gold")
    # linhas: dos ombros (y 4,5) até o forro do velame, inclinadas 22,5° nos quatro lados
    length = (24.2 - 4.5) / math.cos(math.radians(22.5))
    for axis, ang in (("x", 22.5), ("x", -22.5), ("z", 22.5), ("z", -22.5)):
        box((7.8, 4.5, 7.8), (8.2, round(4.5 + length, 2), 8.2), "rope",
            rot={"axis": axis, "angle": ang, "origin": [8, 4.5, 8]})
    # argola onde as linhas se juntam
    box((7.1, 4.0, 7.1), (8.9, 5.0, 8.9), "harness")
    return elements


FACES = {
    "north": lambda a, b: (b[0] - a[0], b[1] - a[1]),
    "south": lambda a, b: (b[0] - a[0], b[1] - a[1]),
    "east": lambda a, b: (b[2] - a[2], b[1] - a[1]),
    "west": lambda a, b: (b[2] - a[2], b[1] - a[1]),
    "up": lambda a, b: (b[0] - a[0], b[2] - a[2]),
    "down": lambda a, b: (b[0] - a[0], b[2] - a[2]),
}


def model_json():
    out = []
    for e in build():
        a, b = e["from"], e["to"]
        faces = {}
        for f, size in FACES.items():
            w, h = size(a, b)
            uv = [0, 0, round(min(16.0, max(0.5, w)), 2), round(min(16.0, max(0.5, h)), 2)]
            face = {"uv": uv, "texture": "#" + e["tex"]}
            if e["tint"]:
                face["tintindex"] = 0
            faces[f] = face
        el = {"from": list(a), "to": list(b), "faces": faces}
        if e["rot"]:
            el["rotation"] = e["rot"]
        out.append(el)
    textures = {k: f"{NS}:item/parachute/{k}" for k in TEXTURES}
    textures["particle"] = f"{NS}:item/parachute/canopy_top"
    return {
        "textures": textures,
        "elements": out,
        "display": {
            "gui": {"rotation": [30, 45, 0], "translation": [0, -5, 0], "scale": [0.42, 0.42, 0.42]},
            "ground": {"scale": [0.2, 0.2, 0.2]},
        },
    }


ITEM = {
    "model": {
        "type": "minecraft:model",
        "model": f"{NS}:parachute/parachute",
        # gomos: cor do time (componente dyed_color); sem ela, laranja
        "tints": [{"type": "minecraft:dye", "default": 0xF97316}],
    }
}

# ------------------------------------------------------------------ prévia (projeção simples, pintor, com rotação)


def rotate(p, rot):
    if not rot:
        return p
    o = np.array(rot["origin"], dtype=float)
    v = np.array(p, dtype=float) - o
    t = math.radians(rot["angle"])
    c, s = math.cos(t), math.sin(t)
    x, y, z = v
    if rot["axis"] == "x":      # mão direita: +y vai para +z
        v = np.array([x, y * c - z * s, y * s + z * c])
    elif rot["axis"] == "z":    # mão direita: +x vai para +y
        v = np.array([x * c - y * s, x * s + y * c, z])
    else:
        v = np.array([x * c + z * s, y, -x * s + z * c])
    return tuple(v + o)


def preview(texs, path, tint=(249, 115, 22)):
    W, H = 900, 1000
    img = Image.new("RGB", (W, H), (126, 178, 222))
    dr = ImageDraw.Draw(img)
    yaw, pitch = math.radians(35), math.radians(20)
    scale = 16.0

    def proj(p):
        x, y, z = p[0] - 8, p[1], p[2] - 8
        cx = x * math.cos(yaw) - z * math.sin(yaw)
        cz = x * math.sin(yaw) + z * math.cos(yaw)
        sy = y * math.cos(pitch) - cz * math.sin(pitch)
        depth = cz * math.cos(pitch) + y * math.sin(pitch)
        return (W / 2 + cx * scale, H * 0.78 - sy * scale, depth)

    quads = []

    def cuboid(a, b, col, rot=None, tex=None):
        """col: cor lisa; tex: textura (16x16x3) amostrada em 6x6 pedaços por face."""
        x0, y0, z0 = a
        x1, y1, z1 = b
        fs = [((x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (0, 0, -1)),
              ((x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1), (0, 0, 1)),
              ((x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0), (-1, 0, 0)),
              ((x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0), (1, 0, 0)),
              ((x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1), (0, 1, 0)),
              ((x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1), (0, -1, 0))]
        for f in fs:
            n = np.array(rotate(f[4], {"axis": rot["axis"], "angle": rot["angle"], "origin": [0, 0, 0]}) if rot else f[4])
            p0, p1, p2, p3 = [np.array(p, dtype=float) for p in f[:4]]
            span_u = np.linalg.norm(p1 - p0)
            span_v = np.linalg.norm(p3 - p0)
            nu = 1 if tex is None else max(1, min(12, int(span_u)))
            nv = 1 if tex is None else max(1, min(12, int(span_v)))
            for i in range(nu):
                for j in range(nv):
                    u0, u1, v0, v1 = i / nu, (i + 1) / nu, j / nv, (j + 1) / nv
                    q = [p0 + (p1 - p0) * u + (p3 - p0) * v for (u, v) in ((u0, v0), (u1, v0), (u1, v1), (u0, v1))]
                    if tex is None:
                        c = col
                    else:
                        tx = min(15, int((u0 + u1) / 2 * min(16, span_u)))
                        ty = min(15, int((1 - (v0 + v1) / 2) * min(16, span_v)))
                        c = tuple(int(v) for v in tex[ty, tx])
                    quads.append(([rotate(tuple(p), rot) for p in q], c, n))

    # jogador: cabeça em y 4..8 (topo da cabeça = 8), tronco, pernas
    cuboid((6, -6.4, 7), (10, 0, 9), (40, 60, 140))
    cuboid((6, 0, 7), (10, 4.4, 9), (30, 150, 170))
    cuboid((6.2, 4.4, 6.2), (9.8, 8, 9.8), (200, 150, 110))
    for e in elements:
        t = texs[e["tex"]].astype(float)[..., :3]
        if e["tint"]:
            t = t * np.array(tint) / 255.0
        cuboid(e["from"], e["to"], None, e["rot"], t)
    light = np.array([-0.45, 0.8, -0.4])
    light /= np.linalg.norm(light)
    zbuf = np.full((H, W), np.inf)
    pix = np.array(img)
    for pts, col, n in quads:
        pp = [proj(p) for p in pts]
        depth = sum(p[2] for p in pp) / 4
        k = 0.55 + 0.45 * max(0.0, float(np.dot(light, n)))
        c = np.array([min(255, int(v * k)) for v in col], dtype=np.uint8)
        xs = [q[0] for q in pp]
        ys = [q[1] for q in pp]
        x0, x1 = max(0, int(min(xs))), min(W - 1, int(max(xs)) + 1)
        y0, y1 = max(0, int(min(ys))), min(H - 1, int(max(ys)) + 1)
        if x1 < x0 or y1 < y0:
            continue
        mask = Image.new("1", (x1 - x0 + 1, y1 - y0 + 1), 0)
        ImageDraw.Draw(mask).polygon([(q[0] - x0, q[1] - y0) for q in pp], fill=1)
        m = np.array(mask, dtype=bool)
        region = zbuf[y0:y1 + 1, x0:x1 + 1]
        hit = m & (-depth < region)
        region[hit] = -depth
        pix[y0:y1 + 1, x0:x1 + 1][hit] = c
    img = Image.fromarray(pix)
    img.save(path)


def main():
    out = sys.argv[1]
    base = os.path.join(out, "assets", NS)
    for d in ("textures/item/parachute", "models/parachute", "items"):
        os.makedirs(os.path.join(base, d), exist_ok=True)
    texs = {}
    for name, fn in TEXTURES.items():
        texs[name] = fn()
        Image.fromarray(texs[name], "RGBA").save(os.path.join(base, "textures", "item", "parachute", name + ".png"))
    with open(os.path.join(base, "models", "parachute", "parachute.json"), "w") as f:
        json.dump(model_json(), f, indent=1)
    with open(os.path.join(base, "items", "parachute.json"), "w") as f:
        json.dump(ITEM, f, indent=1)
    for e in elements:
        assert all(-16 <= v <= 32 for v in e["from"] + e["to"]), e
        if e["rot"]:
            assert e["rot"]["angle"] in (-45, -22.5, 0, 22.5, 45)
    if len(sys.argv) > 2:
        preview(texs, sys.argv[2])
    print(len(elements), "elementos")


if __name__ == "__main__":
    main()
