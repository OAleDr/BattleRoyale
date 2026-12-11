package br.com.laboon.battleroyale.mode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Linha do tempo de um modo: em que segundo cada evento acontece e quando avisar antes dele. Pura (o relógio da
 * partida pergunta {@link #due} a cada segundo), então os testes não precisam de servidor.
 */
public final class Timeline {

    /** Algo que acontece num segundo do relógio. */
    public sealed interface Action permits Warning, Trigger {
        TimelineEvent event();
    }

    /** Aviso: o evento acontece em {@code secondsLeft}. */
    public record Warning(TimelineEvent event, int secondsLeft) implements Action {
    }

    /** O evento acontece agora. */
    public record Trigger(TimelineEvent event) implements Action {
    }

    /** O próximo evento e quanto falta. */
    public record Next(TimelineEvent event, int secondsLeft) {
    }

    private final Map<TimelineEvent, Integer> at;
    private final List<Integer> warnings;
    private final List<TimelineEvent> warned;

    /**
     * @param at       segundo de cada evento ({@code 0} ou ausente = desligado)
     * @param warnings segundos antes do evento em que há aviso (ex.: 60, 30, 10, 5)
     * @param warned   eventos que recebem os avisos (os refills; o Doom também, se configurado)
     */
    public Timeline(Map<TimelineEvent, Integer> at, List<Integer> warnings, List<TimelineEvent> warned) {
        EnumMap<TimelineEvent, Integer> copy = new EnumMap<>(TimelineEvent.class);
        at.forEach((k, v) -> {
            if (v != null && v > 0) copy.put(k, v);
        });
        this.at = copy;
        this.warnings = warnings.stream().filter(w -> w > 0).distinct().sorted(Comparator.reverseOrder()).toList();
        this.warned = List.copyOf(warned);
    }

    public Optional<Integer> secondOf(TimelineEvent event) {
        return Optional.ofNullable(at.get(event));
    }

    /** Duração máxima da partida (o evento END). */
    public int endSecond() {
        return at.getOrDefault(TimelineEvent.END, 0);
    }

    /** O que acontece no segundo {@code elapsed} (avisos primeiro, na ordem dos eventos). */
    public List<Action> due(int elapsed) {
        List<Action> out = new ArrayList<>();
        for (Map.Entry<TimelineEvent, Integer> e : at.entrySet()) {
            int left = e.getValue() - elapsed;
            if (left == 0) out.add(new Trigger(e.getKey()));
            else if (left > 0 && warned.contains(e.getKey()) && warnings.contains(left)) out.add(new Warning(e.getKey(), left));
        }
        out.sort(Comparator.comparing((Action a) -> a instanceof Trigger ? 1 : 0).thenComparing(a -> a.event().ordinal()));
        return out;
    }

    /** O próximo evento depois de {@code elapsed} (para o placar). */
    public Optional<Next> next(int elapsed) {
        return at.entrySet().stream()
                .filter(e -> e.getValue() > elapsed)
                .min(Map.Entry.comparingByValue())
                .map(e -> new Next(e.getKey(), e.getValue() - elapsed));
    }

    /** Valida a ordem (PvP desliga ≤ PvP volta ≤ refill ≤ borda ≤ deathmatch &lt; fim) e devolve os problemas. */
    public List<String> validate() {
        List<String> issues = new ArrayList<>();
        int last = 0;
        for (TimelineEvent e : TimelineEvent.values()) {
            Integer s = at.get(e);
            if (s == null) continue;
            boolean strict = e == TimelineEvent.END;
            if (strict ? s <= last : s < last) issues.add(e.key() + " (" + s + "s) deveria vir depois de " + last + "s");
            last = Math.max(last, s);
        }
        if (!at.containsKey(TimelineEvent.END)) issues.add("evento 'end' ausente: a partida não teria tempo máximo");
        return issues;
    }
}
