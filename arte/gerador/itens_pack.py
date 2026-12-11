"""Itens do Battle Royale no resource pack do plugin: lendários (arte de arte/itens/64x64) e o livro de receitas.

Uso:  python3 itens_pack.py <pasta arte/itens> <pasta resourcepack do plugin> [prévia.png]

Cada item vira assets/battleroyale/items/<id>.json -> models/item/<id>.json -> textures/item/<id>.png.
Armas usam o modelo "handheld" (na mão em pé), o arco usa as poses do arco vanilla.
"""
import json
import os
import shutil
import sys

import numpy as np
from PIL import Image

NS = "battleroyale"

LEGENDARY = {
    "dragon_katana": "minecraft:item/handheld",
    "stormbreaker": "minecraft:item/handheld",
    "void_dagger": "minecraft:item/handheld",
    "frostblade": "minecraft:item/handheld",
    "phoenix_bow": "minecraft:item/bow",
    "battle_royale_helmet": "minecraft:item/generated",
}


def recipe_book():
    """Livro de receitas 32x32: capa de couro escuro, cantos dourados, espada cruzada com martelo e marcador."""
    W = 32
    t = np.zeros((W, W, 4), dtype=np.uint8)

    def px(x, y, c):
        if 0 <= x < W and 0 <= y < W:
            t[y, x] = tuple(c) + (255,)

    leather = (92, 38, 30)
    leather_hi = (128, 56, 42)
    leather_lo = (58, 22, 18)
    pages = (236, 226, 196)
    pages_lo = (198, 184, 150)
    gold = (232, 178, 40)
    gold_hi = (255, 232, 140)
    gold_lo = (150, 104, 18)
    # páginas (lado direito/baixo, por trás da capa)
    for y in range(5, 29):
        for x in range(8, 28):
            px(x, y, pages if (y % 3) else pages_lo)
    # capa
    for y in range(3, 27):
        for x in range(5, 25):
            c = leather
            if x == 5 or y == 3:
                c = leather_hi
            elif x == 24 or y == 26:
                c = leather_lo
            elif (x * 7 + y * 13) % 11 == 0:
                c = leather_lo
            px(x, y, c)
    # lombada
    for y in range(3, 27):
        for x in range(5, 8):
            px(x, y, leather_lo if x == 7 else leather_hi if x == 5 else leather)
        if y in (6, 14, 23):
            for x in range(5, 8):
                px(x, y, gold)
    # cantos dourados
    for (cx, cy, dx, dy) in ((24, 3, -1, 1), (24, 26, -1, -1), (8, 3, 1, 1), (8, 26, 1, -1)):
        for i in range(3):
            px(cx + dx * i, cy, gold_hi if i == 0 else gold)
            px(cx, cy + dy * i, gold_hi if i == 0 else gold)
    # moldura interna
    for x in range(11, 22):
        px(x, 6, gold_lo)
        px(x, 23, gold_lo)
    for y in range(6, 24):
        px(11, y, gold_lo)
        px(21, y, gold_lo)
    # espada (diagonal) e martelo cruzados no centro
    for i in range(9):
        px(12 + i, 20 - i, (214, 222, 236))       # lâmina
        px(13 + i, 20 - i, (150, 160, 178))
    px(13, 19, gold); px(12, 18, gold); px(14, 20, gold)   # guarda
    px(11, 21, leather_lo); px(10, 22, gold_hi)           # cabo e pomo
    for i in range(8):
        px(20 - i, 19 - i, (120, 84, 46))          # cabo do martelo
    for y in range(9, 14):
        for x in range(11, 16):
            px(x, y - 1, gold if (x + y) % 2 else gold_hi)   # cabeça do martelo
    # gema
    px(16, 14, (96, 220, 255)); px(17, 14, (40, 150, 220)); px(16, 15, (40, 150, 220)); px(17, 15, (20, 90, 160))
    # marcador vermelho saindo por baixo
    for y in range(26, 31):
        px(19, y, (200, 40, 40))
        px(20, y, (150, 24, 24))
    px(19, 30, (0, 0, 0)); t[30, 19, 3] = 0
    return t


def main():
    art, pack = sys.argv[1], sys.argv[2]
    base = os.path.join(pack, "assets", NS)
    for d in ("textures/item", "models/item", "items"):
        os.makedirs(os.path.join(base, d), exist_ok=True)
    made = {}
    for item, parent in LEGENDARY.items():
        src = os.path.join(art, "64x64", item + ".png")
        im = Image.open(src).convert("RGBA")
        assert im.size == (64, 64), (src, im.size)
        im.save(os.path.join(base, "textures", "item", item + ".png"))
        made[item] = parent
    Image.fromarray(recipe_book(), "RGBA").save(os.path.join(base, "textures", "item", "recipe_book.png"))
    made["recipe_book"] = "minecraft:item/generated"
    for item, parent in made.items():
        model = {"parent": parent, "textures": {"layer0": f"{NS}:item/{item}"}}
        with open(os.path.join(base, "models", "item", item + ".json"), "w") as f:
            json.dump(model, f, indent=1)
        with open(os.path.join(base, "items", item + ".json"), "w") as f:
            json.dump({"model": {"type": "minecraft:model", "model": f"{NS}:item/{item}"}}, f, indent=1)
    if len(sys.argv) > 3:
        sheet = Image.new("RGBA", (len(made) * 140 + 10, 150), (40, 44, 52, 255))
        for i, item in enumerate(made):
            im = Image.open(os.path.join(base, "textures", "item", item + ".png"))
            sheet.alpha_composite(im.resize((128, 128), Image.NEAREST), (10 + i * 140, 11))
        sheet.save(sys.argv[3])
    print(len(made), "itens")


if __name__ == "__main__":
    main()
