package br.com.laboon.battleroyale.mode;

/**
 * Borda do mundo da sala.
 *
 * @param shrinkSeconds quanto tempo a borda leva para ir do raio do mapa até {@code finalRadius} (pausas incluídas)
 * @param finalRadius   raio final (blocos a partir do centro)
 * @param damage        dano por segundo por bloco fora da borda
 * @param buffer        blocos fora da borda sem dano
 * @param warning       distância (blocos) em que a tela fica vermelha
 * @param stages        em quantas etapas a borda fecha (cada uma anda o mesmo tanto de raio)
 * @param pauseSeconds  quanto tempo ela fica parada entre uma etapa e outra
 */
public record BorderSettings(int shrinkSeconds, double finalRadius, double damage, double buffer, int warning,
                             int stages, int pauseSeconds) {

    public static final BorderSettings DEFAULT = new BorderSettings(420, 25, 1.0, 1.0, 12, 4, 30);

    public BorderSettings {
        shrinkSeconds = Math.max(1, shrinkSeconds);
        finalRadius = Math.max(1, finalRadius);
        damage = Math.max(0, damage);
        buffer = Math.max(0, buffer);
        warning = Math.max(0, warning);
        stages = Math.max(1, Math.min(10, stages));
        pauseSeconds = Math.max(0, pauseSeconds);
    }

    /** Raio ao fim da primeira etapa, saindo de {@code start} (o círculo que o minimapa mostra antes de fechar). */
    public double firstStageRadius(double start) {
        return start - (start - finalRadius) / stages;
    }
}
