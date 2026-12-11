package br.com.laboon.battleroyale.game;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Quem vence quando o tempo acaba (ou quando sobra mais de um lado sem condição normal de vitória). Pura.
 * <ol>
 *     <li>mais sobreviventes;</li>
 *     <li>mais eliminações;</li>
 *     <li>mais vida somada dos sobreviventes;</li>
 *     <li>persistindo o empate: empate (nunca um vencedor arbitrário).</li>
 * </ol>
 */
public final class VictoryResolver {

    /**
     * Um lado da disputa (jogador no solo, dupla no doubles).
     *
     * @param id       identificador do lado
     * @param alive    integrantes vivos
     * @param kills    eliminações somadas
     * @param health   vida somada dos vivos
     */
    public record Contender(String id, int alive, int kills, double health) {
    }

    private static final Comparator<Contender> ORDER = Comparator.comparingInt(Contender::alive)
            .thenComparingInt(Contender::kills)
            .thenComparingDouble(Contender::health);

    private VictoryResolver() {
    }

    /** O vencedor, ou vazio para empate (inclusive sem ninguém vivo). */
    public static Optional<Contender> resolve(List<Contender> contenders) {
        List<Contender> alive = contenders.stream().filter(c -> c.alive() > 0).toList();
        if (alive.isEmpty()) return Optional.empty();
        if (alive.size() == 1) return Optional.of(alive.getFirst());
        List<Contender> sorted = alive.stream().sorted(ORDER.reversed()).toList();
        Contender best = sorted.get(0), second = sorted.get(1);
        if (ORDER.compare(best, second) == 0) return Optional.empty();
        return Optional.of(best);
    }
}
