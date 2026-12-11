package br.com.laboon.battleroyale.loot;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Tabela de loot de uma categoria de baú numa fase ({@code normal-island-initial}, {@code insane-middle-refill-2}...).
 *
 * @param id                 nome no loot.yml
 * @param minRolls           itens sorteados por baú (mínimo)
 * @param maxRolls           itens sorteados por baú (máximo)
 * @param maxSpecialPerChest itens do grupo SPECIAL num mesmo baú
 * @param guaranteeWeapon    o conjunto de baús de uma ilha tem pelo menos uma arma
 * @param minBlocks          blocos garantidos no conjunto de baús de uma ilha (0 = sem garantia)
 * @param globalLimits       teto por partida de cada chave ({@link LootItem#limit()}), somando todos os baús
 * @param items              itens sorteáveis
 */
public record LootTable(String id, int minRolls, int maxRolls, int maxSpecialPerChest, boolean guaranteeWeapon,
                        int minBlocks, Map<String, Integer> globalLimits, List<LootItem> items) {

    public LootTable {
        Objects.requireNonNull(id, "id");
        if (minRolls < 0 || maxRolls < minRolls || maxRolls > 27) throw new IllegalArgumentException("rolls inválido");
        globalLimits = Map.copyOf(globalLimits == null ? Map.of() : globalLimits);
        items = List.copyOf(items);
    }
}
