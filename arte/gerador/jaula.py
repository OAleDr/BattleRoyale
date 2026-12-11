"""Jaula do Battle Royale: modelo 3D (item_display) + texturas em pixel art + prévia.

Uso:  python3 jaula.py <pasta resourcepack do plugin> [prévia.png]

O modelo é desenhado na escala de 8 unidades por bloco (o item_display aplica escala 2):
  - célula do jogador: x/z de 4 a 12 (1 bloco), chão em y = 0;
  - pilares, barras e faixas na borda da célula, onde ficam as barreiras invisíveis;
  - telhado em degraus com uma gema no topo e gemas nos pilares (cor da dupla, via tint "dye").
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

NS = "battleroyale"
U = 8.0  # unidades do modelo por bloco

# ------------------------------------------------------------------ texturas


def rng(seed):
    return np.random.default_rng(seed)


def shade_tile(base, light, dark, seed, rivets=False, bevel=True, noise=10):
    r = rng(seed)
    img = np.zeros((16, 16, 4), dtype=np.uint8)
    for y in range(16):
        for x in range(16):
            c = np.array(base, dtype=float)
            c += r.integers(-noise, noise + 1)
            if bevel:
                if x == 0 or y == 0:
                    c = np.array(light, dtype=float)
                elif x == 15 or y == 15:
                    c = np.array(dark, dtype=float)
            img[y, x, :3] = np.clip(c, 0, 255)
            img[y, x, 3] = 255
    if rivets:
        for (x, y) in [(3, 3), (12, 3), (3, 12), (12, 12)]:
            img[y, x, :3] = light
            img[y + 1, x + 1, :3] = dark
    return img


def steel():
    t = shade_tile((78, 88, 104), (140, 152, 170), (38, 43, 52), 1, rivets=True)
    # riscos de metal escovado
    for y in (5, 9, 13):
        for x in range(2, 14):
            if (x + y) % 3:
                t[y, x, :3] = np.clip(t[y, x, :3].astype(int) + 14, 0, 255)
    return t


def steel_dark():
    return shade_tile((52, 58, 70), (104, 114, 130), (26, 29, 35), 2, rivets=False, noise=6)


def gold():
    t = shade_tile((212, 160, 23), (255, 226, 122), (138, 100, 16), 3, noise=8)
    for i in range(3, 13):  # brilho diagonal
        t[i, 15 - i, :3] = (255, 240, 170)
    return t


def stone():
    t = shade_tile((74, 74, 84), (110, 110, 122), (42, 42, 50), 4, bevel=False, noise=7)
    for i in range(16):  # rejunte em ladrilhos 8x8
        t[7, i, :3] = (40, 40, 48)
        t[i, 7, :3] = (40, 40, 48)
        t[15, i, :3] = (40, 40, 48)
        t[i, 15, :3] = (40, 40, 48)
    return t


def gem():
    """Escala de cinza: o jogo pinta com a cor da dupla (tint)."""
    t = np.zeros((16, 16, 4), dtype=np.uint8)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5) / 10.6
            v = 255 - int(110 * d)
            if (x + y) % 5 == 0:
                v -= 18
            t[y, x] = (v, v, v, 255)
    for (x, y) in [(4, 3), (5, 3), (4, 4), (11, 10)]:
        t[y, x, :3] = 255
    return t


TEXTURES = {"steel": steel, "steel_dark": steel_dark, "gold": gold, "stone": stone, "gem": gem}

# ------------------------------------------------------------------ modelo

elements = []  # (from, to, textura, tint)


def box(a, b, tex, tint=False):
    elements.append((tuple(a), tuple(b), tex, tint))


def build():
    elements.clear()
    # pedestal em volta da célula (o chão de dentro é o chão do mapa)
    box((2, 0, 2), (14, 1, 4), "stone")
    box((2, 0, 12), (14, 1, 14), "stone")
    box((2, 0, 4), (4, 1, 12), "stone")
    box((12, 0, 4), (14, 1, 12), "stone")
    corners = [(3, 3), (11.5, 3), (3, 11.5), (11.5, 11.5)]
    for (x, z) in corners:
        box((x - 0.25, 1, z - 0.25), (x + 1.75, 2, z + 1.75), "gold")       # base do pilar
        box((x, 2, z), (x + 1.5, 22, z + 1.5), "steel")                       # pilar
        box((x - 0.25, 22, z - 0.25), (x + 1.75, 23, z + 1.75), "gold")     # capitel
        box((x + 0.25, 24.5, z + 0.25), (x + 1.25, 25.5, z + 1.25), "gem", True)  # gema do pilar
    # barras
    for p in (5.75, 7.75, 9.75):
        box((p, 1, 3.5), (p + 0.5, 23, 4), "steel_dark")
        box((p, 1, 12), (p + 0.5, 23, 12.5), "steel_dark")
        box((3.5, 1, p), (4, 23, p + 0.5), "steel_dark")
        box((12, 1, p), (12.5, 23, p + 0.5), "steel_dark")
    # faixas douradas
    for y in (8, 15.5):
        box((4.5, y, 3.4), (11.5, y + 0.75, 4.1), "gold")
        box((4.5, y, 11.9), (11.5, y + 0.75, 12.6), "gold")
        box((3.4, y, 4.5), (4.1, y + 0.75, 11.5), "gold")
        box((11.9, y, 4.5), (12.6, y + 0.75, 11.5), "gold")
    # moldura do topo
    box((2.75, 23, 2.75), (13.25, 24.5, 4.25), "steel")
    box((2.75, 23, 11.75), (13.25, 24.5, 13.25), "steel")
    box((2.75, 23, 4.25), (4.25, 24.5, 11.75), "steel")
    box((11.75, 23, 4.25), (13.25, 24.5, 11.75), "steel")
    # telhado em degraus
    box((4.25, 24.5, 4.25), (11.75, 25.5, 11.75), "steel_dark")
    box((5, 25.5, 5), (11, 26.25, 11), "gold")
    box((5.75, 26.25, 5.75), (10.25, 27.25, 10.25), "steel")
    box((6.5, 27.25, 6.5), (9.5, 28.25, 9.5), "steel_dark")
    box((6.75, 28.25, 6.75), (9.25, 28.75, 9.25), "gold")
    box((7, 28.75, 7), (9, 30.75, 9), "gem", True)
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
    for a, b, tex, tint in build():
        faces = {}
        for f, size in FACES.items():
            w, h = size(a, b)
            uv = [0, 0, round(min(16.0, max(0.5, w * 2)), 2), round(min(16.0, max(0.5, h * 2)), 2)]
            face = {"uv": uv, "texture": "#" + tex}
            if tint:
                face["tintindex"] = 0
            faces[f] = face
        out.append({"from": list(a), "to": list(b), "faces": faces})
    textures = {k: f"{NS}:item/cage/{k}" for k in TEXTURES}
    textures["particle"] = f"{NS}:item/cage/steel"
    return {
        "textures": textures,
        "elements": out,
        "display": {
            "gui": {"rotation": [25, 45, 0], "translation": [0, -1.5, 0], "scale": [0.5, 0.5, 0.5]},
            "ground": {"scale": [0.25, 0.25, 0.25]},
        },
    }


ITEM = {
    "model": {
        "type": "minecraft:model",
        "model": f"{NS}:cage/cage",
        # gemas: cor da dupla (componente dyed_color); sem ela, ciano
        "tints": [{"type": "minecraft:dye", "default": 0x22D3EE}],
    }
}

# ------------------------------------------------------------------ prévia (projeção simples, pintor)


def preview(texs, path, tint=(34, 211, 238)):
    W, H = 900, 900
    img = Image.new("RGB", (W, H), (126, 178, 222))
    dr = ImageDraw.Draw(img)
    yaw, pitch = math.radians(35), math.radians(24)
    scale = 19.0

    def proj(p):
        x, y, z = p[0] - 8, p[1], p[2] - 8
        cx = x * math.cos(yaw) - z * math.sin(yaw)
        cz = x * math.sin(yaw) + z * math.cos(yaw)
        sy = y * math.cos(pitch) - cz * math.sin(pitch)
        depth = cz * math.cos(pitch) + y * math.sin(pitch)
        return (W / 2 + cx * scale, H * 0.86 - sy * scale, depth)

    quads = []
    # chão de grama em volta
    for gx in range(-12, 28, 4):
        for gz in range(-12, 28, 4):
            g = 92 + ((gx // 4 + gz // 4) % 2) * 10
            pts = [proj(p) for p in [(gx, 0, gz), (gx + 4, 0, gz), (gx + 4, 0, gz + 4), (gx, 0, gz + 4)]]
            dr.polygon([(q[0], q[1]) for q in pts], fill=(78, g + 40, 54))  # chão: sempre por baixo
    # jogador (silhueta) dentro da célula
    def cuboid(a, b, col):
        x0, y0, z0 = a
        x1, y1, z1 = b
        fs = [((x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (0, 0, -1)),
              ((x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1), (0, 0, 1)),
              ((x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0), (-1, 0, 0)),
              ((x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0), (1, 0, 0)),
              ((x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1), (0, 1, 0))]
        for f in fs:
            quads.append((list(f[:4]), col, f[4]))
    cuboid((6.4, 0, 7), (9.6, 6, 9), (40, 60, 140))      # pernas
    cuboid((6.4, 6, 7), (9.6, 12, 9), (30, 150, 170))    # tronco
    cuboid((6.8, 12, 6.8), (9.2, 14.4, 9.2), (200, 150, 110))  # cabeça
    for a, b, tex, tint_on in elements:
        t = texs[tex].astype(float)
        if tint_on:
            t[..., :3] = t[..., :3] * np.array(tint) / 255.0
        avg = tuple(int(v) for v in t[..., :3].reshape(-1, 3).mean(axis=0))
        hi = tuple(int(v) for v in t[0, :, :3].mean(axis=0))
        x0, y0, z0 = a
        x1, y1, z1 = b
        for f, col, n in [
            (((x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)), avg, (0, 0, -1)),
            (((x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)), avg, (0, 0, 1)),
            (((x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)), avg, (-1, 0, 0)),
            (((x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)), avg, (1, 0, 0)),
            (((x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)), hi, (0, 1, 0)),
        ]:
            quads.append((list(f), col, n))
    light = np.array([-0.45, 0.8, -0.4])
    light /= np.linalg.norm(light)
    drawn = []
    for pts, col, n in quads:
        pp = [proj(p) for p in pts]
        depth = sum(p[2] for p in pp) / 4
        k = 1.0 if n is None else 0.55 + 0.45 * max(0.0, float(np.dot(light, n)))
        c = tuple(min(255, int(v * k)) for v in col)
        drawn.append((depth, [(p[0], p[1]) for p in pp], c))
    drawn.sort(key=lambda d: -d[0])
    for _, poly, c in drawn:
        dr.polygon(poly, fill=c, outline=tuple(max(0, v - 25) for v in c))
    img.save(path)


def main():
    out = sys.argv[1]
    base = os.path.join(out, "assets", NS)
    os.makedirs(os.path.join(base, "textures", "item", "cage"), exist_ok=True)
    os.makedirs(os.path.join(base, "models", "cage"), exist_ok=True)
    os.makedirs(os.path.join(base, "items"), exist_ok=True)
    texs = {}
    for name, fn in TEXTURES.items():
        texs[name] = fn()
        Image.fromarray(texs[name], "RGBA").save(os.path.join(base, "textures", "item", "cage", name + ".png"))
    with open(os.path.join(base, "models", "cage", "cage.json"), "w") as f:
        json.dump(model_json(), f, indent=1)
    with open(os.path.join(base, "items", "cage.json"), "w") as f:
        json.dump(ITEM, f, indent=1)
    if len(sys.argv) > 2:
        preview(texs, sys.argv[2])
        if len(sys.argv) > 3:
            preview(texs, sys.argv[3], tint=(239, 68, 68))
    for a, b, _, _ in elements:
        assert all(-16 <= v <= 32 for v in a + b), (a, b)
    print(len(elements), "elementos")


if __name__ == "__main__":
    main()
