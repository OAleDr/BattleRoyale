package br.com.laboon.battleroyale.mode;

/** Eventos da partida no relógio oficial (contado a partir da abertura das jaulas), na ordem em que acontecem. */
public enum TimelineEvent {
    /** Fim do PvP inicial: começa a fase de mineração. */
    PVP_OFF("pvp-off"),
    /** O PvP volta. */
    PVP_ON("pvp-on"),
    /** Os baús da Cornucópia são reabastecidos. */
    REFILL("refill"),
    /** A borda do mundo começa a fechar. */
    BORDER("border"),
    /** Os sobreviventes vão para a arena de deathmatch. */
    DEATHMATCH("deathmatch"),
    /** Tempo máximo: decide pelos critérios de desempate. */
    END("end");

    private final String key;

    TimelineEvent(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }
}
