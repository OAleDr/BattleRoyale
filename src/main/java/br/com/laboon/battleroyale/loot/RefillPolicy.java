package br.com.laboon.battleroyale.loot;

/** Como um refill trata o que já está no baú. */
public enum RefillPolicy {
    /** Substitui todo o conteúdo pelo loot novo. */
    REPLACE,
    /** Mantém o conteúdo e só coloca itens nos espaços vazios. */
    EMPTY_SLOTS
}
