package br.com.laboon.battleroyale.game;

import java.util.List;
import java.util.UUID;

/** Quem precisa saber das entradas/saídas das salas (isolamento, lobby da rede, GUIs). */
public interface GameObserver {

    default void onPlayerJoined(BrGame game, UUID player) {
    }

    /** @param toLobby o jogador saiu por vontade própria e deve voltar ao lobby da rede */
    default void onPlayerLeft(BrGame game, UUID player, boolean toLobby) {
    }

    /** A sala terminou; {@code players} já foram restaurados. */
    default void onRoomFinished(BrGame game, List<UUID> players) {
    }
}
