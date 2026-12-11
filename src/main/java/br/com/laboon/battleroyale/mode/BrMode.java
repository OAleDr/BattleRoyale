package br.com.laboon.battleroyale.mode;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Um modo de jogo (solo, duplas...). Todos usam a mesma partida: o que muda é só esta configuração.
 *
 * @param id            id do modo (vai para o Redis/proxy)
 * @param displayName   nome exibido
 * @param minPlayers    mínimo para a contagem começar
 * @param maxPlayers    capacidade (limitada pelas jaulas do mapa)
 * @param teamSize      jogadores por time (1 = solo)
 * @param countdown     contagem normal
 * @param fullCountdown contagem quando a sala lota
 * @param cageSeconds   tempo nas jaulas em volta da Cornucópia
 * @param endingSeconds tempo da tela de fim antes de a sala fechar
 * @param timeline      PvP, mineração, refill, borda, deathmatch e fim
 * @param lootTable     prefixo das tabelas de loot
 * @param statsMode     modo das estatísticas no perfil do Laboon ({@code solo}, {@code duplas})
 * @param maps          mapas do modo (vazio = todos os publicados que aceitam o modo)
 * @param warmRooms     salas mantidas prontas
 * @param maxRooms      teto de salas do modo (0 = só a memória)
 * @param border        borda do mundo
 * @param deathmatch    deathmatch final
 */
public record BrMode(String id, String displayName, int minPlayers, int maxPlayers, int teamSize, int countdown,
                     int fullCountdown, int cageSeconds, int endingSeconds, Timeline timeline, String lootTable,
                     String statsMode, List<String> maps, int warmRooms, int maxRooms, BorderSettings border,
                     DeathmatchSettings deathmatch) {

    public BrMode {
        id = Objects.requireNonNull(id).toLowerCase(Locale.ROOT);
        if (teamSize < 1) throw new IllegalArgumentException("teams.size deve ser >= 1");
        if (minPlayers < 1 || maxPlayers < Math.max(2, minPlayers)) throw new IllegalArgumentException("jogadores inválidos");
        maps = List.copyOf(maps);
        Objects.requireNonNull(border, "border");
        Objects.requireNonNull(deathmatch, "deathmatch");
    }

    public boolean teams() {
        return teamSize > 1;
    }

    /** Jaulas (posições em volta da Cornucópia) que o modo ocupa no máximo: uma por time. */
    public int islands() {
        return (int) Math.ceil(maxPlayers / (double) teamSize);
    }

    public boolean allowsMap(String map) {
        return maps.isEmpty() || maps.stream().anyMatch(m -> m.equalsIgnoreCase(map));
    }

    /** Categoria das estatísticas ({@code solo}, {@code duplas}). */
    public String category() {
        return statsMode;
    }
}
