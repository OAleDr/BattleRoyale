package br.com.laboon.battleroyale.game;

/** Fases da partida (o Laboon-Game só conhece WAITING/STARTING/RUNNING/ENDING/ENDED). */
public enum BrPhase {
    /** Aguardando jogadores. */
    WAITING,
    /** Contagem para começar. */
    STARTING,
    /** Nas jaulas em volta da Cornucópia: sem dano, sem sair, sem quebrar blocos. */
    CAGES,
    /** As jaulas abriram: corrida à Cornucópia com PvP. */
    BLOODBATH,
    /** PvP desligado: explorar, minerar e fabricar. */
    MINING,
    /** PvP de volta. */
    BATTLE,
    /** A borda do mundo está fechando (PvP ligado). */
    BORDER,
    /** Sobreviventes parados nas jaulas da arena de deathmatch. */
    DEATHMATCH_CAGES,
    /** Luta final na arena. */
    DEATHMATCH,
    /** Vencedor definido; tela de resultado. */
    ENDING,
    /** Sala sendo devolvida. */
    RESETTING;

    public boolean lobby() {
        return this == WAITING || this == STARTING;
    }

    public boolean allowsJoin() {
        return lobby();
    }

    /** Fora das jaulas e antes do fim: baús, blocos e movimento liberados (o dano entre jogadores depende de {@link #pvp()}). */
    public boolean playing() {
        return this == BLOODBATH || this == MINING || this == BATTLE || this == BORDER || this == DEATHMATCH;
    }

    /** Jogadores podem se ferir. */
    public boolean pvp() {
        return this == BLOODBATH || this == BATTLE || this == BORDER || this == DEATHMATCH;
    }

    /** Jogadores presos em jaulas (no início ou no deathmatch). */
    public boolean caged() {
        return this == CAGES || this == DEATHMATCH_CAGES;
    }

    /** A partida começou (jaulas incluídas): sair conta como eliminação. */
    public boolean started() {
        return caged() || playing();
    }

    /** O relógio oficial está correndo. */
    public boolean clockRunning() {
        return playing() || this == DEATHMATCH_CAGES;
    }
}
