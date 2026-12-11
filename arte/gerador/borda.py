"""Parede da borda redonda do Battle Royale: painel plano com faixas diagonais animadas.

Gera assets/battleroyale/{items/border.json, models/item/border.json, textures/item/border/stripes.png(.mcmeta)}.
A textura é branca/cinza (a cor vem do componente dyed_color: vermelho fechando, ciano parada) e cobre um painel de
4×16 blocos (16 px por bloco). Faixas a 45°, uma a cada 2 blocos, que andam devagar (animação de 16 quadros).

Uso: python3 borda.py <pasta do resourcepack> [previa.png]
"""
import json
import math
import os
import sys

from PIL import Image

NS = "battleroyale"
W, H = 64, 256          # 4 × 16 blocos
PERIOD = 32             # uma faixa a cada 2 blocos
FRAMES = 16
CORE, EDGE = 2.4, 4.4   # meia-largura do miolo e da borda suave (px)


def frame(shift):
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    px = img.load()
    for y in range(H):
        for x in range(W):
            # distância até o centro da faixa mais próxima, medida na diagonal (x + y)
            u = (x + y + shift) % PERIOD
            d = min(u, PERIOD - u) / math.sqrt(2) * 1.0
            if d <= CORE:
                v, a = 255, 235
            elif d <= EDGE:
                t = (d - CORE) / (EDGE - CORE)
                v, a = int(255 - 70 * t), int(235 * (1 - t) ** 1.6)
            else:
                continue
            # leve pontilhado como na borda do jogo
            if (x + 2 * y) % 5 == 0 and d > CORE * 0.6:
                a = int(a * 0.75)
            px[x, y] = (v, v, v, a)
    return img


def main():
    out = sys.argv[1]
    base = os.path.join(out, "assets", NS)
    for d in ("textures/item/border", "models/item", "items"):
        os.makedirs(os.path.join(base, d), exist_ok=True)
    frames = [frame(i * PERIOD // FRAMES) for i in range(FRAMES)]
    sheet = Image.new("RGBA", (W, H * FRAMES), (0, 0, 0, 0))
    for i, f in enumerate(frames):
        sheet.paste(f, (0, i * H))
    tex = os.path.join(base, "textures", "item", "border", "stripes.png")
    sheet.save(tex)
    with open(tex + ".mcmeta", "w") as f:
        json.dump({"animation": {"frametime": 3, "interpolate": True}}, f, indent=1)
    face = {"texture": "#stripes", "tintindex": 0}
    model = {
        "textures": {"stripes": f"{NS}:item/border/stripes", "particle": f"{NS}:item/border/stripes"},
        "elements": [{
            "from": [0, 0, 8], "to": [16, 16, 8], "shade": False,
            "faces": {
                "south": dict(face, uv=[0, 0, 16, 16]),
                # do outro lado espelhado, para as faixas ficarem na mesma direção dos dois lados
                "north": dict(face, uv=[16, 0, 0, 16]),
            },
        }],
    }
    with open(os.path.join(base, "models", "item", "border.json"), "w") as f:
        json.dump(model, f, indent=1)
    with open(os.path.join(base, "items", "border.json"), "w") as f:
        json.dump({"model": {"type": "minecraft:model", "model": f"{NS}:item/border",
                             "tints": [{"type": "minecraft:dye", "default": 0x3FD8E8}]}}, f, indent=1)
    if len(sys.argv) > 2:
        preview(frames[0], sys.argv[2])


def preview(f, path):
    """Pedaço da parede (3 painéis lado a lado) sobre um fundo de mundo, nas duas cores."""
    bg = Image.new("RGBA", (W * 3 * 2 + 24, H // 2 + 16), (40, 44, 52, 255))
    for k, color in enumerate(((255, 63, 63), (63, 216, 232))):
        for i in range(3):
            tile = f.crop((0, 0, W, H // 2))
            r, g, b, a = tile.split()
            tinted = Image.merge("RGBA", (r.point(lambda v: v * color[0] // 255), g.point(lambda v: v * color[1] // 255),
                                          b.point(lambda v: v * color[2] // 255), a))
            bg.alpha_composite(tinted, (8 + k * (W * 3 + 8) + i * W, 8))
    bg = bg.resize((bg.width * 3, bg.height * 3), Image.NEAREST)
    bg.save(path)


if __name__ == "__main__":
    main()
