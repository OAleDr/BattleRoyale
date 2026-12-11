package br.com.laboon.battleroyale.loot;

/**
 * Categoria de um baú do mapa. Cada categoria tem as próprias tabelas de loot; um item só aparece nas categorias
 * que ele permite (o equipamento da Cornucópia nunca cai nos baús espalhados).
 */
public enum ChestType {
    /** Baús espalhados pelo mapa: ruínas na superfície e nas cavernas. */
    FIELD,
    /** Baús da Cornucópia, no centro (equipamento superior). */
    MIDDLE;

    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
