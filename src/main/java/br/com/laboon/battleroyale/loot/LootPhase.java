package br.com.laboon.battleroyale.loot;

/** Momento da partida em que o baú é (re)abastecido. */
public enum LootPhase {
    INITIAL("initial"),
    /** Reabastecimento quando o PvP volta. */
    REFILL("refill");

    private final String key;

    LootPhase(String key) {
        this.key = key;
    }

    /** Sufixo das tabelas no loot.yml ({@code normal-middle-refill}). */
    public String key() {
        return key;
    }
}
