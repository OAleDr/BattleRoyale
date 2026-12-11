import json, os, shutil, sys, zipfile
from PIL import Image, ImageDraw, ImageFont
from px import Sprite
from pal import RARITY
from items_a import ITEMS_A
from items_b import ITEMS_B

ORDER = ['dragon_katana', 'stormbreaker', 'void_dagger', 'phoenix_bow', 'frostblade', 'ranger_pickaxe', 'scout_armor',
         'battle_royale_helmet', 'ore_compass', 'golden_heart', 'ender_blink_orb', 'frost_trap', 'cornucopia_chest',
         'battle_royale_token']
CAT = {'dragon_katana': 'Arma', 'stormbreaker': 'Arma', 'void_dagger': 'Arma',
       'phoenix_bow': 'Arma', 'frostblade': 'Arma', 'ranger_pickaxe': 'Equipamento',
       'scout_armor': 'Equipamento', 'battle_royale_helmet': 'Equipamento', 'ore_compass': 'Item especial',
       'golden_heart': 'Item especial', 'ender_blink_orb': 'Item especial', 'frost_trap': 'Item especial',
       'cornucopia_chest': 'Item especial', 'battle_royale_token': 'Item especial'}
DESC = {
    'dragon_katana': 'Katana de lâmina vermelha curva, espinhos dourados de dragão no dorso, tsuba com olho de rubi.',
    'stormbreaker': 'Martelo de guerra de aço escuro com faces de ouro, runa elétrica ciano e raios.',
    'void_dagger': 'Adaga ondulada de energia do vazio, fio violeta, guarda com chifres e pomo de orbe.',
    'phoenix_bow': 'Arco de membros em brasa com penas de fogo, empunhadura dourada com cabeça de fênix.',
    'frostblade': 'Espada de cristal de gelo com espinhos congelados nas bordas e guarda de estilhaços.',
    'ranger_pickaxe': 'Picareta de exploração com cabeça de ferro, cabo de madeira e amarração de couro.',
    'scout_armor': 'Peitoral de couro com painéis verdes, alça com fivela, cinto e bolsas.',
    'battle_royale_helmet': 'Elmo exclusivo: aço reforçado, crista dourada, viseira ciano luminosa, proteções laterais e rebites.',
    'ore_compass': 'Bússola de aço azul e ouro, gemas de minério nos pontos cardeais e agulha de diamante.',
    'golden_heart': 'Coração de ouro gravado com núcleo de rubi; item de cura.',
    'ender_blink_orb': 'Orbe de teleporte com redemoinho roxo, núcleo ciano e anel orbital.',
    'frost_trap': 'Armadilha de mandíbulas com dentes de gelo e runa de floco de neve.',
    'cornucopia_chest': 'Baú de madeira com acabamento roxo e cantoneiras de ouro, aberto, com gemas e luz.',
    'battle_royale_token': 'Moeda de ouro serrilhada com esmalte azul, coroa e espadas cruzadas em relevo.',
}
items = {i[0]: i for i in ITEMS_A + ITEMS_B}
out = sys.argv[1]
root = os.path.join(out, 'laboon-battle-royale-itens')
shutil.rmtree(root, ignore_errors=True)
for d in ('32x32', '64x64', '128x128', 'elmo_exclusivo'):
    os.makedirs(os.path.join(root, d))
manifest = []
for iid in ORDER:
    _, name, rar, fn = items[iid]
    s = Sprite(32); fn(s); a = s.image()
    s = Sprite(64); fn(s); b = s.image()
    a.save(f'{root}/32x32/{iid}.png')
    b.save(f'{root}/64x64/{iid}.png')
    b.resize((128, 128), Image.NEAREST).save(f'{root}/128x128/{iid}.png')
    for im in (a, b):
        assert im.mode == 'RGBA' and im.getpixel((0, 0))[3] == 0
    manifest.append({'id': iid, 'nome': name, 'categoria': CAT[iid], 'raridade': RARITY[rar][1],
                     'cor_raridade': '#%02x%02x%02x' % RARITY[rar][0], 'descricao': DESC[iid],
                     'arquivos': {'32': f'32x32/{iid}.png', '64': f'64x64/{iid}.png', '128': f'128x128/{iid}.png'}})
# elmo exclusivo
h = os.path.join(root, 'elmo_exclusivo')
for r in (32, 64):
    shutil.copy(f'{root}/{r}x{r}/battle_royale_helmet.png', f'{h}/battle_royale_helmet_{r}.png')
big = Image.open(f'{root}/64x64/battle_royale_helmet.png')
big.resize((128, 128), Image.NEAREST).save(f'{h}/battle_royale_helmet_128.png')
big.resize((512, 512), Image.NEAREST).save(f'{h}/battle_royale_helmet_512_vitrine.png')

# prévia geral
F = '/usr/share/fonts/truetype/dejavu/'
fb = ImageFont.truetype(F + 'DejaVuSans-Bold.ttf', 17); fs = ImageFont.truetype(F + 'DejaVuSans.ttf', 13)
ft = ImageFont.truetype(F + 'DejaVuSans-Bold.ttf', 30)
cw, ch, cols = 210, 250, 7
W, H = cols * cw + 40, 2 * ch + 110
pv = Image.new('RGBA', (W, H), (22, 24, 31, 255))
d = ImageDraw.Draw(pv)
d.text((20, 18), 'Laboon Battle Royale — Itens', font=ft, fill=(240, 240, 245))
x = W - 20
for key in ('lendario', 'epico', 'raro', 'incomum', 'comum')[::-1][::-1]:
    pass
lx = 560
for key in ('comum', 'incomum', 'raro', 'epico', 'lendario'):
    c, lab = RARITY[key]
    d.rounded_rectangle((lx, 30, lx + 14, 44), 3, fill=c)
    d.text((lx + 20, 28), lab, font=fs, fill=(220, 222, 230)); lx += 120
for i, iid in enumerate(ORDER):
    m = manifest[i]
    c = tuple(int(m['cor_raridade'][k:k + 2], 16) for k in (1, 3, 5))
    x0, y0 = 20 + (i % cols) * cw, 80 + (i // cols) * ch
    d.rounded_rectangle((x0 + 4, y0, x0 + cw - 4, y0 + ch - 10), 12, fill=(32, 35, 45), outline=c, width=3)
    d.rounded_rectangle((x0 + 4, y0, x0 + cw - 4, y0 + 8), 4, fill=c)
    ic = Image.open(f'{root}/128x128/{iid}.png')
    pv.alpha_composite(ic, (x0 + (cw - 128) // 2, y0 + 22))
    pv.alpha_composite(Image.open(f'{root}/32x32/{iid}.png'), (x0 + 14, y0 + 158 - 2))
    fn_ = fb if d.textlength(m['nome'], font=fb) < cw - 24 else ImageFont.truetype(F + 'DejaVuSans-Bold.ttf', 15)
    tw = d.textlength(m['nome'], font=fn_)
    d.text((x0 + (cw - tw) / 2, y0 + 158 + 37), m['nome'], font=fn_, fill=(245, 245, 250))
    lab = m['raridade'] + ' · ' + m['categoria']
    tw = d.textlength(lab, font=fs)
    d.text((x0 + (cw - tw) / 2, y0 + 158 + 60), lab, font=fs, fill=c)
pv.save(f'{root}/previa_geral.png')

json.dump({'colecao': 'Laboon Battle Royale', 'versao': 1, 'formato': 'PNG RGBA, fundo transparente',
           'resolucoes': [32, 64, 128], 'itens': manifest}, open(f'{root}/manifest.json', 'w'), ensure_ascii=False, indent=2)

rows = '\n'.join(f"| `{m['id']}` | {m['nome']} | {m['categoria']} | {m['raridade']} | {m['descricao']} |" for m in manifest)
open(f'{root}/LEIAME.md', 'w').write(f'''# Laboon Battle Royale — itens personalizados

Coleção original de 14 itens em pixel art para o modo Battle Royale da rede Laboon.
Todas as artes são novas (nenhum arquivo do Hoplite foi usado) e têm fundo transparente.

## Pastas

| Pasta | Conteúdo |
|---|---|
| `32x32/` | Versão de inventário. Desenhada pixel a pixel em 32×32. |
| `64x64/` | Versão detalhada. Desenhada em 64×64, com mais detalhes (gravuras, reflexos, runas). |
| `128x128/` | Versão ampliada: a de 64×64 ampliada 2× por vizinho mais próximo (sem suavização). |
| `elmo_exclusivo/` | O elmo do Battle Royale em 32, 64, 128 e uma vitrine de 512×512. |
| `previa_geral.png` | Todos os itens numa grade, com nome, raridade e categoria. |
| `manifest.json` | Lista dos itens com id, nome, categoria, raridade, cor da raridade, descrição e arquivos. |

## Raridades

| Raridade | Cor | Itens |
|---|---|---|
| Comum | cinza `#9ea3ad` | Ranger Pickaxe |
| Incomum | verde `#52c45c` | Scout Armor |
| Raro | azul `#468cf0` | Ore Compass, Frost Trap, Battle Royale Token |
| Épico | roxo `#a855f7` | Golden Heart, Ender Blink Orb, Cornucopia Chest |
| Lendário | dourado `#f5b942` | Dragon Katana, Stormbreaker, Void Dagger, Phoenix Bow, Frostblade, Battle Royale Helmet |

A cor da raridade vai no nome do item (texto) e na moldura da prévia. Os lendários têm brilho, faíscas e mais
detalhes no próprio desenho.

## Itens

| id | Nome | Categoria | Raridade | Descrição |
|---|---|---|---|---|
{rows}

## Uso no Minecraft (1.21.11)

- Para itens de inventário, use a pasta `32x32` (ou `64x64` para mais nitidez; o Minecraft aceita texturas
  quadradas maiores que 16×16).
- Armas (katana, martelo, adaga, espada, picareta) ficam melhor com o modelo `minecraft:item/handheld`;
  os outros itens com `minecraft:item/generated`.
- O id de cada item no `manifest.json` serve como nome do arquivo de modelo (`item_model`).
''')
z = os.path.join(out, 'laboon-battle-royale-itens.zip')
if os.path.exists(z): os.remove(z)
with zipfile.ZipFile(z, 'w', zipfile.ZIP_DEFLATED) as zf:
    for dp, _, fs_ in os.walk(root):
        for f in sorted(fs_):
            p = os.path.join(dp, f); zf.write(p, os.path.relpath(p, out))
print(z)
