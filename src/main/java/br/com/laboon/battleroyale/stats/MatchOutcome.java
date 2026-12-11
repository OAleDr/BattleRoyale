package br.com.laboon.battleroyale.stats;

import java.util.UUID;

/**
 * Resultado de um jogador numa partida (base das estatísticas e recompensas).
 *
 * @param category        solo/duplas (modo das estatísticas no perfil do Laboon)
 * @param won             venceu (sozinho ou com a dupla)
 * @param draw            a partida terminou empatada
 * @param kills           eliminações na partida
 * @param died            foi eliminado
 * @param survivalSeconds segundos vivo depois de as jaulas abrirem
 * @param deathmatch      chegou ao deathmatch
 * @param chestsOpened    baús do mapa abertos na partida
 */
public record MatchOutcome(UUID player, String name, String roomId, String modeId, String category,
                           boolean won, boolean draw, int kills, boolean died, long survivalSeconds,
                           boolean deathmatch, int chestsOpened) {
}
