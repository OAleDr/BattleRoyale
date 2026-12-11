package br.com.laboon.battleroyale.mode;

/**
 * Deathmatch: os sobreviventes vão para a arena do mapa.
 *
 * @param players       com o PvP liberado, o deathmatch começa antes do horário quando sobram esta quantidade de
 *                      jogadores (ou de duplas) vivos; 0 = só no horário
 * @param warning       segundos de aviso antes do teleporte antecipado
 * @param freezeSeconds tempo parado nas jaulas da arena antes da luta
 * @param shrinkSeconds a borda da arena fecha do raio da arena até {@code finalRadius} neste tempo
 * @param finalRadius   raio final da borda da arena
 * @param duration      duração máxima da luta na arena (depois disso vence quem tiver mais vida, como no fim por tempo)
 */
public record DeathmatchSettings(int players, int warning, int freezeSeconds, int shrinkSeconds, double finalRadius,
                                 int duration) {

    public static final DeathmatchSettings DEFAULT = new DeathmatchSettings(4, 30, 10, 120, 4, 180);

    public DeathmatchSettings {
        players = Math.max(0, players);
        warning = Math.max(0, warning);
        freezeSeconds = Math.max(0, freezeSeconds);
        shrinkSeconds = Math.max(1, shrinkSeconds);
        finalRadius = Math.max(1, finalRadius);
        duration = Math.max(shrinkSeconds, duration);
    }
}
