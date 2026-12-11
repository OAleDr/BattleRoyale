"""Gera a textura da parede da borda (glifo da fonte battleroyale:border, battleroyale:font/border_wall.png).

Linhas diagonais nítidas sobre fundo transparente (sem degradê): ciano quando a borda está parada e vermelha quando
fecha — a cor vem da cor do texto (a parede é feita de painéis de texto, que o jogo não sombreia), a textura é branca.

Cada painel da parede tem 4 x 16 blocos, então a textura tem a mesma proporção (64 x 256, 16 px por bloco): as
linhas saem em 45 graus sem esticar e emendam de um painel para o outro (o espaçamento divide a largura e a altura).

Uso: python3 tools/border_texture.py src/main/resources/resourcepack/assets/battleroyale/textures/font
"""
import sys
from pathlib import Path

from PIL import Image

W, H = 64, 256   # 4 x 16 blocos, 16 px por bloco
PERIOD = 16      # uma linha a cada 16 px (1 bloco)
LINE = 4         # espessura da linha, em px (1/4 de bloco: continua visível de longe)


def main(out_dir: str) -> None:
    out = Path(out_dir)
    im = Image.new("RGBA", (W, H))
    px = im.load()
    for y in range(H):
        for x in range(W):
            if (x - y) % PERIOD < LINE:  # linhas "\" (de cima à esquerda para baixo à direita)
                px[x, y] = (255, 255, 255, 255)
    im.save(out / "border_wall.png", optimize=True)
    print("border_wall.png", im.size)


if __name__ == "__main__":
    main(sys.argv[1])
