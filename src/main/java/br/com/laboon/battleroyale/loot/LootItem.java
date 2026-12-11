package br.com.laboon.battleroyale.loot;

import br.com.laboon.battleroyale.item.ItemSpec;

import java.util.Objects;
import java.util.Set;

/**
 * Item de uma tabela de loot.
 *
 * @param spec       o item (material, quantidade, encantamentos...)
 * @param group      grupo (garantias e limites)
 * @param weight     peso no sorteio (maior = mais comum)
 * @param chance     probabilidade de o item sorteado realmente entrar (0..1)
 * @param rarity     raridade (informativa)
 * @param modes      modos em que o item pode aparecer (vazio = todos)
 * @param chestTypes categorias de baú permitidas (vazio = todas)
 * @param limitKey   chave do limite global por partida ({@code null} = sem limite próprio; o material conta)
 */
public record LootItem(ItemSpec spec, LootGroup group, int weight, double chance, Rarity rarity, Set<String> modes,
                       Set<ChestType> chestTypes, String limitKey) {

    public LootItem {
        Objects.requireNonNull(spec, "spec");
        Objects.requireNonNull(group, "group");
        if (weight < 1) throw new IllegalArgumentException("weight deve ser >= 1");
        if (chance <= 0 || chance > 1) throw new IllegalArgumentException("chance deve estar em (0, 1]");
        rarity = rarity == null ? Rarity.COMMON : rarity;
        modes = Set.copyOf(modes == null ? Set.of() : modes);
        chestTypes = Set.copyOf(chestTypes == null ? Set.of() : chestTypes);
    }

    public boolean allows(String modeId, ChestType type) {
        return (modes.isEmpty() || modes.contains(modeId)) && (chestTypes.isEmpty() || chestTypes.contains(type));
    }

    /** Chave usada nos limites globais da partida. */
    public String limit() {
        return limitKey != null ? limitKey : spec.material();
    }
}
