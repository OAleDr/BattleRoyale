package br.com.laboon.battleroyale.item;

import java.util.Locale;
import java.util.Objects;

/**
 * Poção de um item configurado.
 *
 * @param effect        efeito (chave do registro do Minecraft, ex.: {@code speed}, {@code instant_health})
 * @param amplifier     nível - 1 (0 = nível I)
 * @param durationTicks duração em ticks (ignorada em efeitos instantâneos)
 * @param splash        poção arremessável
 */
public record PotionSpec(String effect, int amplifier, int durationTicks, boolean splash) {

    public PotionSpec {
        effect = Objects.requireNonNull(effect, "effect").toLowerCase(Locale.ROOT);
        if (amplifier < 0 || amplifier > 9) throw new IllegalArgumentException("amplifier deve estar entre 0 e 9");
        if (durationTicks < 0) throw new IllegalArgumentException("duration negativa");
    }
}
