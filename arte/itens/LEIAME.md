# Laboon Battle Royale — itens personalizados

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
| `dragon_katana` | Dragon Katana | Arma | Lendário | Katana de lâmina vermelha curva, espinhos dourados de dragão no dorso, tsuba com olho de rubi. |
| `stormbreaker` | Stormbreaker | Arma | Lendário | Martelo de guerra de aço escuro com faces de ouro, runa elétrica ciano e raios. |
| `void_dagger` | Void Dagger | Arma | Lendário | Adaga ondulada de energia do vazio, fio violeta, guarda com chifres e pomo de orbe. |
| `phoenix_bow` | Phoenix Bow | Arma | Lendário | Arco de membros em brasa com penas de fogo, empunhadura dourada com cabeça de fênix. |
| `frostblade` | Frostblade | Arma | Lendário | Espada de cristal de gelo com espinhos congelados nas bordas e guarda de estilhaços. |
| `ranger_pickaxe` | Ranger Pickaxe | Equipamento | Comum | Picareta de exploração com cabeça de ferro, cabo de madeira e amarração de couro. |
| `scout_armor` | Scout Armor | Equipamento | Incomum | Peitoral de couro com painéis verdes, alça com fivela, cinto e bolsas. |
| `battle_royale_helmet` | Battle Royale Helmet | Equipamento | Lendário | Elmo exclusivo: aço reforçado, crista dourada, viseira ciano luminosa, proteções laterais e rebites. |
| `ore_compass` | Ore Compass | Item especial | Raro | Bússola de aço azul e ouro, gemas de minério nos pontos cardeais e agulha de diamante. |
| `golden_heart` | Golden Heart | Item especial | Épico | Coração de ouro gravado com núcleo de rubi; item de cura. |
| `ender_blink_orb` | Ender Blink Orb | Item especial | Épico | Orbe de teleporte com redemoinho roxo, núcleo ciano e anel orbital. |
| `frost_trap` | Frost Trap | Item especial | Raro | Armadilha de mandíbulas com dentes de gelo e runa de floco de neve. |
| `cornucopia_chest` | Cornucopia Chest | Item especial | Épico | Baú de madeira com acabamento roxo e cantoneiras de ouro, aberto, com gemas e luz. |
| `battle_royale_token` | Battle Royale Token | Item especial | Raro | Moeda de ouro serrilhada com esmalte azul, coroa e espadas cruzadas em relevo. |

## Uso no Minecraft (1.21.11)

- Para itens de inventário, use a pasta `32x32` (ou `64x64` para mais nitidez; o Minecraft aceita texturas
  quadradas maiores que 16×16).
- Armas (katana, martelo, adaga, espada, picareta) ficam melhor com o modelo `minecraft:item/handheld`;
  os outros itens com `minecraft:item/generated`.
- O id de cada item no `manifest.json` serve como nome do arquivo de modelo (`item_model`).
