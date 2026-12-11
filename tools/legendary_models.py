"""Modelos 3D dos itens lendários do Battle Royale (a partir da arte 64x64 em tools/art).

Cada pixel da arte vira um bloquinho com espessura: fino na borda e mais grosso para dentro (lâminas ganham
"lombada", cabos e cabeças ficam roliços). Partes soltas pequenas (brilhos, faíscas) saem do modelo 3D. Pixels
vizinhos com a mesma espessura viram um elemento só, e as faces escondidas não são geradas.

O arco ganha as três etapas de puxar (corda e flecha redesenhadas) e fica virado como o arco do jogo, para as
posições de mão do Minecraft servirem.

Uso: python3 tools/legendary_models.py src/main/resources/resourcepack/assets/battleroyale
"""
import json
import math
import sys
from collections import deque
from pathlib import Path

from PIL import Image, ImageDraw

ART = Path(__file__).resolve().parent / "art"
S = 16 / 64  # tamanho de 1 pixel da arte em unidades do modelo

# espessura (unidades do modelo): borda, quanto cresce por pixel para dentro, máximo
PROFILES = {
    "dragon_katana": dict(edge=1.0, grow=0.5, cap=2.5, min_part=30),
    "frostblade": dict(edge=1.0, grow=0.5, cap=2.5, min_part=30),
    "void_dagger": dict(edge=1.0, grow=0.5, cap=2.5, min_part=30),
    "stormbreaker": dict(edge=1.0, grow=0.75, cap=4.5, min_part=40),
    "phoenix_bow": dict(edge=0.75, grow=0.25, cap=1.25, min_part=30),
}
THIN = 0.75  # corda e flecha do arco


# ------------------------------------------------------------------ arte

def load(name):
    return Image.open(ART / f"{name}.png").convert("RGBA")


def solid(im, x, y):
    return 0 <= x < im.width and 0 <= y < im.height and im.getpixel((x, y))[3] >= 40


def parts(im):
    """Componentes ligados (8 vizinhos) dos pixels opacos."""
    seen, out = set(), []
    for y in range(im.height):
        for x in range(im.width):
            if (x, y) in seen or not solid(im, x, y):
                continue
            comp, q = [], deque([(x, y)])
            seen.add((x, y))
            while q:
                cx, cy = q.popleft()
                comp.append((cx, cy))
                for dx in (-1, 0, 1):
                    for dy in (-1, 0, 1):
                        n = (cx + dx, cy + dy)
                        if n not in seen and solid(im, *n):
                            seen.add(n)
                            q.append(n)
            out.append(comp)
    return out


def depth_map(pixels):
    """Distância (em pixels, 8 vizinhos) até fora da forma: 1 na borda."""
    d = {}
    q = deque()
    for (x, y) in pixels:
        if any((x + dx, y + dy) not in pixels for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            d[(x, y)] = 1
            q.append((x, y))
    while q:
        x, y = q.popleft()
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                n = (x + dx, y + dy)
                if n in pixels and n not in d:
                    d[n] = d[(x, y)] + 1
                    q.append(n)
    return d


def thickness(name, im, thin=frozenset()):
    p = PROFILES[name]
    keep = set()
    for comp in parts(im):
        if len(comp) >= p["min_part"]:
            keep.update(comp)
    d = depth_map(keep)
    out = {}
    for px in keep:
        if px in thin:
            out[px] = THIN
            continue
        t = min(p["cap"], p["edge"] + (d[px] - 1) * p["grow"])
        out[px] = round(t * 4) / 4
    return out


# ------------------------------------------------------------------ malha

def rectangles(t):
    """Junta pixels vizinhos com a mesma espessura em retângulos (guloso: linha por linha)."""
    left = dict(t)
    rects = []
    for y in range(64):
        x = 0
        while x < 64:
            if (x, y) not in left:
                x += 1
                continue
            v = left[(x, y)]
            x1 = x
            while (x1 + 1, y) in left and left[(x1 + 1, y)] == v:
                x1 += 1
            y1 = y
            while all((xx, y1 + 1) in left and left[(xx, y1 + 1)] == v for xx in range(x, x1 + 1)):
                y1 += 1
            for yy in range(y, y1 + 1):
                for xx in range(x, x1 + 1):
                    del left[(xx, yy)]
            rects.append((x, y, x1, y1, v))
            x = x1 + 1
    return rects


def uv(x0, y0, x1, y1):
    return [round(x0 * S, 4), round(y0 * S, 4), round((x1 + 1) * S, 4), round((y1 + 1) * S, 4)]


def elements(t, tex="#t"):
    out = []
    for (x0, y0, x1, y1, v) in rectangles(t):
        lower = lambda px: t.get(px, 0) < v
        faces = {
            "south": {"texture": tex, "uv": uv(x0, y0, x1, y1)},
            "north": {"texture": tex, "uv": [uv(x0, y0, x1, y1)[2], uv(x0, y0, x1, y1)[1],
                                              uv(x0, y0, x1, y1)[0], uv(x0, y0, x1, y1)[3]]},
        }
        if any(lower((x, y0 - 1)) for x in range(x0, x1 + 1)):
            faces["up"] = {"texture": tex, "uv": uv(x0, y0, x1, y0)}
        if any(lower((x, y1 + 1)) for x in range(x0, x1 + 1)):
            faces["down"] = {"texture": tex, "uv": uv(x0, y1, x1, y1)}
        if any(lower((x0 - 1, y)) for y in range(y0, y1 + 1)):
            faces["west"] = {"texture": tex, "uv": uv(x0, y0, x0, y1)}
        if any(lower((x1 + 1, y)) for y in range(y0, y1 + 1)):
            faces["east"] = {"texture": tex, "uv": uv(x1, y0, x1, y1)}
        z0, z1 = 8 - v / 2, 8 + v / 2
        out.append({
            "from": [round(x0 * S, 4), round(16 - (y1 + 1) * S, 4), round(z0, 4)],
            "to": [round((x1 + 1) * S, 4), round(16 - y0 * S, 4), round(z1, 4)],
            "faces": faces,
        })
    return out


def model(parent, texture, elems, display=None):
    m = {"parent": parent, "textures": {"t": texture, "particle": texture}, "elements": elems}
    if display:
        m["display"] = display
    return m


# ------------------------------------------------------------------ arco

BOW_TIP_A = (15, 5)    # ponta de cima (arte original)
BOW_TIP_B = (57, 47)   # ponta de baixo
BOW_AWAY = (1 / math.sqrt(2), -1 / math.sqrt(2))  # para longe do arco (o arco fica embaixo, à esquerda)
GLOW, LINE, CORE = (232, 92, 30, 255), (58, 20, 12, 255), (255, 236, 190, 255)
SHAFT, SHAFT_DARK, HEAD, HEAD_HOT = (150, 92, 48, 255), (70, 38, 20, 255), (255, 196, 60, 255), (255, 110, 30, 255)
FEATHER = (230, 60, 40, 255)


def line_dist(p, a, b):
    ax, ay = a
    bx, by = b
    px, py = p
    dx, dy = bx - ax, by - ay
    t = max(0, min(1, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)))
    return math.hypot(px - (ax + t * dx), py - (ay + t * dy))


def bow_without_string(im):
    """Tira a corda (faixa diagonal entre as pontas), menos perto das pontas, que fazem parte do arco."""
    out = im.copy()
    removed = set()
    for y in range(64):
        for x in range(64):
            if not solid(im, x, y):
                continue
            if math.dist((x, y), BOW_TIP_A) < 9 or math.dist((x, y), BOW_TIP_B) < 9:
                continue
            if line_dist((x + 0.5, y + 0.5), BOW_TIP_A, BOW_TIP_B) <= 5.6:
                out.putpixel((x, y), (0, 0, 0, 0))
                removed.add((x, y))
    return out, removed


def stroke(draw, pts, width, color):
    draw.line(pts, fill=color, width=width, joint="curve")


def draw_string(im, pull):
    """Corda das pontas até o ponto puxado; devolve os pixels pintados (finos no 3D)."""
    mid = ((BOW_TIP_A[0] + BOW_TIP_B[0]) / 2, (BOW_TIP_A[1] + BOW_TIP_B[1]) / 2)
    p = (mid[0] + BOW_AWAY[0] * pull, mid[1] + BOW_AWAY[1] * pull)
    layer = Image.new("RGBA", im.size)
    d = ImageDraw.Draw(layer)
    pts = [BOW_TIP_A, p, BOW_TIP_B]
    stroke(d, pts, 6, GLOW)
    stroke(d, pts, 4, LINE)
    stroke(d, pts, 2, CORE)
    return layer, p


def draw_arrow(p, length=40):
    """Flecha da fênix: pena no ponto puxado, ponta em brasa passando do arco."""
    layer = Image.new("RGBA", (64, 64))
    d = ImageDraw.Draw(layer)
    ux, uy = -BOW_AWAY[0], -BOW_AWAY[1]
    tip = (p[0] + ux * length, p[1] + uy * length)
    stroke(d, [p, tip], 3, SHAFT_DARK)
    stroke(d, [p, tip], 1, SHAFT)
    # penas: aletas finas dos dois lados, logo depois da corda
    nx, ny = BOW_AWAY[1], -BOW_AWAY[0]
    for k in (3, 6):
        base = (p[0] + ux * k, p[1] + uy * k)
        for sgn in (-1, 1):
            d.line([base, (base[0] - ux * 2 + nx * 2.5 * sgn, base[1] - uy * 2 + ny * 2.5 * sgn)], fill=FEATHER, width=1)
    # ponta em brasa, maior que a haste
    head = [(tip[0] + ux * 5, tip[1] + uy * 5),
            (tip[0] + nx * 3.5, tip[1] + ny * 3.5),
            (tip[0] - nx * 3.5, tip[1] - ny * 3.5)]
    d.polygon(head, fill=HEAD_HOT, outline=SHAFT_DARK)
    d.line([tip, (tip[0] + ux * 3, tip[1] + uy * 3)], fill=HEAD, width=1)
    return layer


def painted(layer):
    return {(x, y) for y in range(64) for x in range(64) if layer.getpixel((x, y))[3] >= 40}


def flip(im):
    return im.transpose(Image.FLIP_TOP_BOTTOM)


def flip_px(pxs):
    return {(x, 63 - y) for (x, y) in pxs}


# ------------------------------------------------------------------ elmo (modelo 3D na cabeça)

# paleta 16x16: cada cor é um quadradinho 4x4 com um leve escovado, e cada face do elmo usa um quadradinho
SWATCHES = {
    "steel": (206, 213, 224), "steel_mid": (160, 170, 186), "steel_dark": (96, 105, 122), "gold": (246, 186, 66),
    "gold_dark": (176, 116, 30), "cyan": (40, 214, 240), "cyan_light": (176, 246, 255), "red": (214, 52, 46),
    "visor": (16, 36, 52), "rivet": (255, 228, 140), "inner": (34, 38, 46), "red_dark": (140, 28, 30),
}


def helmet_texture():
    im = Image.new("RGBA", (16, 16))
    for i, (name, (r, g, b)) in enumerate(SWATCHES.items()):
        sx, sy = (i % 4) * 4, (i // 4) * 4
        for y in range(4):
            for x in range(4):
                k = ((x * 7 + y * 13 + i * 5) % 9 - 4) * 3 + (6 if y == 0 else -4 if y == 3 else 0)
                im.putpixel((sx + x, sy + y), (max(0, min(255, r + k)), max(0, min(255, g + k)), max(0, min(255, b + k)), 255))
    return im


def swatch_uv(name):
    i = list(SWATCHES).index(name)
    sx, sy = (i % 4) * 4, (i // 4) * 4
    return [sx + 0.5, sy + 0.5, sx + 3.5, sy + 3.5]


def box(frm, to, color, faces=None, **sides):
    """Caixa de uma cor; {@code sides} troca a cor de faces específicas (ex.: north="cyan")."""
    names = faces or ("north", "south", "east", "west", "up", "down")
    return {"from": [round(v, 3) for v in frm], "to": [round(v, 3) for v in to],
            "faces": {f: {"texture": "#t", "uv": swatch_uv(sides.get(f, color))} for f in names}}


def helmet_elements():
    """Elmo de aço com crista dourada: a cabeça do jogador ocupa 1.6..14.4 (o jogo desenha 16 unidades = 10 px de
    cabeça). Frente = norte (-z)."""
    e = []
    # cúpula: placa de cima em degraus (fica arredondada)
    e.append(box((1.6, 14.4, 1.6), (14.4, 15.2, 14.4), "steel"))
    e.append(box((3.2, 15.2, 3.2), (12.8, 15.9, 12.8), "steel"))
    e.append(box((5.2, 15.9, 5.2), (10.8, 16.3, 10.8), "steel_mid", up="steel"))
    # paredes dos lados e de trás (a de trás desce mais: protege a nuca)
    e.append(box((0.8, 4.4, 1.6), (1.6, 14.4, 14.4), "steel", east="inner"))
    e.append(box((14.4, 4.4, 1.6), (15.2, 14.4, 14.4), "steel", west="inner"))
    e.append(box((1.6, 3.2, 14.4), (14.4, 14.4, 15.2), "steel", north="inner"))
    e.append(box((1.0, 3.2, 15.2), (15.0, 4.6, 15.8), "steel_dark"))  # aba da nuca
    # cantos chanfrados
    for x0, z0 in ((1.0, 1.0), (14.4, 1.0), (1.0, 14.4), (14.4, 14.4)):
        e.append(box((x0, 4.4, z0), (x0 + 0.6, 14.4, z0 + 0.6), "steel_mid"))
    # frente: testa, viseira (fenda ciano recuada) e as bochechas com o rosto aberto no meio
    e.append(box((1.6, 10.6, 0.8), (14.4, 14.4, 1.6), "steel", south="inner"))
    e.append(box((1.6, 8.0, 1.25), (14.4, 9.8, 1.6), "visor", north="cyan", south="inner"))
    e.append(box((2.4, 8.5, 1.05), (13.6, 9.3, 1.25), "cyan_light", faces=("north", "up", "down", "east", "west")))
    e.append(box((1.6, 3.6, 0.8), (6.0, 8.0, 1.6), "steel", south="inner"))
    e.append(box((10.0, 3.6, 0.8), (14.4, 8.0, 1.6), "steel", south="inner"))
    e.append(box((1.6, 9.8, 0.8), (14.4, 10.6, 1.6), "steel_dark"))  # aro em cima da viseira
    # faixa dourada em volta (um pouco para fora), com rebites
    e.append(box((1.2, 10.6, 0.3), (14.8, 11.6, 0.8), "gold", down="gold_dark"))
    e.append(box((0.3, 10.6, 1.2), (0.8, 11.6, 14.8), "gold", down="gold_dark"))
    e.append(box((15.2, 10.6, 1.2), (15.7, 11.6, 14.8), "gold", down="gold_dark"))
    e.append(box((1.2, 10.6, 15.2), (14.8, 11.6, 15.7), "gold", down="gold_dark"))
    for x in (3.0, 5.6, 10.4, 13.0):
        e.append(box((x - 0.35, 10.75, 0.0), (x + 0.35, 11.45, 0.3), "rivet", faces=("north", "east", "west", "up", "down")))
    for z in (4.0, 8.0, 12.0):
        e.append(box((0.0, 10.75, z - 0.35), (0.3, 11.45, z + 0.35), "rivet", faces=("west", "north", "south", "up", "down")))
        e.append(box((15.7, 10.75, z - 0.35), (16.0, 11.45, z + 0.35), "rivet", faces=("east", "north", "south", "up", "down")))
    # protetor de nariz dourado, descendo da faixa
    e.append(box((7.3, 4.6, 0.35), (8.7, 10.6, 0.95), "gold", north="gold", east="gold_dark", west="gold_dark"))
    e.append(box((7.0, 4.0, 0.3), (9.0, 4.6, 1.0), "gold_dark"))
    # orelheiras com um rebite cada
    e.append(box((0.35, 5.0, 5.2), (0.8, 8.6, 10.8), "steel_mid"))
    e.append(box((15.2, 5.0, 5.2), (15.65, 8.6, 10.8), "steel_mid"))
    e.append(box((0.0, 6.4, 7.6), (0.35, 7.2, 8.4), "rivet", faces=("west", "north", "south", "up", "down")))
    e.append(box((15.65, 6.4, 7.6), (16.0, 7.2, 8.4), "rivet", faces=("east", "north", "south", "up", "down")))
    # crista: lâmina dourada de frente para trás, mais alta na frente, com o filete vermelho em cima
    e.append(box((7.3, 15.9, 1.6), (8.7, 20.2, 5.4), "gold", up="red", east="gold_dark"))
    e.append(box((7.3, 15.9, 5.4), (8.7, 18.8, 9.4), "gold", up="red", east="gold_dark"))
    e.append(box((7.3, 15.2, 9.4), (8.7, 17.4, 13.4), "gold", up="red", east="gold_dark"))
    e.append(box((7.65, 20.2, 2.0), (8.35, 20.8, 5.0), "red", east="red_dark"))
    e.append(box((7.65, 18.8, 5.4), (8.35, 19.4, 9.0), "red", east="red_dark"))
    e.append(box((7.65, 17.4, 9.4), (8.35, 17.9, 13.0), "red", east="red_dark"))
    # ponta da crista inclinada para a frente
    e.append(box((7.3, 17.0, 0.8), (8.7, 19.6, 1.6), "gold", east="gold_dark"))
    return e


HELMET_DISPLAY = {
    "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
    "gui": {"rotation": [20, 205, 0], "translation": [0, -1.2, 0], "scale": [0.6, 0.6, 0.6]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.35, 0.35, 0.35]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, -1, 0], "scale": [0.6, 0.6, 0.6]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 1.5, 1], "scale": [0.35, 0.35, 0.35]},
    "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 1.5, 1], "scale": [0.35, 0.35, 0.35]},
    "firstperson_righthand": {"rotation": [0, 225, 0], "translation": [0, 1, 0], "scale": [0.4, 0.4, 0.4]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 1, 0], "scale": [0.4, 0.4, 0.4]},
}


# ------------------------------------------------------------------ saída

def main(root):
    root = Path(root)
    models = root / "models" / "item"
    items = root / "items"
    textures = root / "textures" / "item"
    report = []

    for name in ("dragon_katana", "frostblade", "void_dagger", "stormbreaker"):
        im = load(name)
        im.save(textures / f"{name}.png")
        t = thickness(name, im)
        el = elements(t)
        (models / f"{name}.json").write_text(json.dumps(
            model("minecraft:item/handheld", f"battleroyale:item/{name}", el), separators=(",", ":")))
        report.append((name, len(el)))

    # arco: parado (corda reta) e as três etapas de puxar, virado como o arco do jogo
    base = load("phoenix_bow")
    bare, removed = bow_without_string(base)
    states = []
    # parado: a arte original, com a corda fina no 3D
    states.append(("phoenix_bow", base, removed))
    for i, pull in enumerate((4, 7, 10)):
        s, p = draw_string(bare, pull)
        arrow = draw_arrow(p)
        im = Image.alpha_composite(Image.alpha_composite(bare, s), arrow)
        states.append((f"phoenix_bow_pulling_{i}", im, painted(s) | painted(arrow)))
    for name, im, thin in states:
        im = flip(im)
        im.save(textures / f"{name}.png")
        t = thickness("phoenix_bow", im, frozenset(flip_px(thin)))
        el = elements(t)
        (models / f"{name}.json").write_text(json.dumps(
            model("minecraft:item/bow", f"battleroyale:item/{name}", el), separators=(",", ":")))
        report.append((name, len(el)))

    # elmo: modelo 3D próprio (a arte 2D fica só como referência)
    helmet_texture().save(textures / "battle_royale_helmet_3d.png")
    el = helmet_elements()
    (models / "battle_royale_helmet.json").write_text(json.dumps({
        "textures": {"t": "battleroyale:item/battle_royale_helmet_3d", "particle": "battleroyale:item/battle_royale_helmet_3d"},
        "gui_light": "side", "elements": el, "display": HELMET_DISPLAY}, separators=(",", ":")))
    report.append(("battle_royale_helmet", len(el)))

    def ref(n):
        return {"type": "minecraft:model", "model": f"battleroyale:item/{n}"}

    (items / "phoenix_bow.json").write_text(json.dumps({"model": {
        "type": "minecraft:condition",
        "property": "minecraft:using_item",
        "on_false": ref("phoenix_bow"),
        "on_true": {
            "type": "minecraft:range_dispatch",
            "property": "minecraft:use_duration",
            "scale": 0.05,
            "fallback": ref("phoenix_bow_pulling_0"),
            "entries": [
                {"threshold": 0.65, "model": ref("phoenix_bow_pulling_1")},
                {"threshold": 0.9, "model": ref("phoenix_bow_pulling_2")},
            ],
        },
    }}, indent=1) + "\n")

    for name, n in report:
        print(f"{name}: {n} elementos")


if __name__ == "__main__":
    main(sys.argv[1])
