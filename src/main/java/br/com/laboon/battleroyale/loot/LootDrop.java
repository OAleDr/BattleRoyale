package br.com.laboon.battleroyale.loot;

/** Um item sorteado para um baú, com a quantidade já definida. */
public record LootDrop(LootItem item, int amount) {
}
