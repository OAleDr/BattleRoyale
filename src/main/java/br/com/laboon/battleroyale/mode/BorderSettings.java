package br.com.laboon.battleroyale.mode;

/**
 * Borda do mundo da sala.
 *
 * @param shrinkSeconds quanto tempo a borda leva para ir do raio do mapa até {@code finalRadius}
 * @param finalRadius   raio final (blocos a partir do centro)
 * @param damage        dano por segundo por bloco fora da borda
 * @param buffer        blocos fora da borda sem dano
 * @param warning       distância (blocos) em que a tela fica vermelha
 */
public record BorderSettings(int shrinkSeconds, double finalRadius, double damage, double buffer, int warning) {

    public static final BorderSettings DEFAULT = new BorderSettings(420, 25, 1.0, 1.0, 12);

    public BorderSettings {
        shrinkSeconds = Math.max(1, shrinkSeconds);
        finalRadius = Math.max(1, finalRadius);
        damage = Math.max(0, damage);
        buffer = Math.max(0, buffer);
        warning = Math.max(0, warning);
    }
}
