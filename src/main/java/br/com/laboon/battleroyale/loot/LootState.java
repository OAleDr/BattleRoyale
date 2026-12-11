package br.com.laboon.battleroyale.loot;

import java.util.HashMap;
import java.util.Map;

/**
 * Estado do loot de UMA partida: quantos itens de cada chave limitada já saíram. Cada sala tem o seu (nada é
 * compartilhado entre partidas).
 */
public final class LootState {

    private final Map<String, Integer> counts = new HashMap<>();

    public int count(String key) {
        return counts.getOrDefault(key, 0);
    }

    public void add(String key, int amount) {
        counts.merge(key, amount, Integer::sum);
    }

    public Map<String, Integer> snapshot() {
        return Map.copyOf(counts);
    }
}
