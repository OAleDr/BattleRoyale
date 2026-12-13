package br.com.laboon.battleroyale.game;

import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** As jaulas só abrem quando os chunks em volta do jogador já chegaram ao jogo dele. */
class CageChunksTest {

    /** Jogador de mentira: posição, distâncias de visão e chunks já enviados. */
    private static Player player(double x, double z, int server, int client, Set<Long> sent) {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class}, (proxy, m, args) ->
                switch (m.getName()) {
                    case "getLocation" -> new Location(null, x, 70, z);
                    case "getViewDistance" -> server;
                    case "getClientViewDistance" -> client;
                    case "isChunkSent" -> args[0] instanceof Long key ? sent.contains(key) : Boolean.FALSE;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> throw new UnsupportedOperationException(m.getName());
                });
    }

    private static Set<Long> square(int cx, int cz, int r) {
        Set<Long> out = new HashSet<>();
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) out.add(Chunk.getChunkKey(cx + dx, cz + dz));
        return out;
    }

    @Test
    void waitsUntilTheChunksAroundArrive() {
        Set<Long> sent = new HashSet<>();
        Player p = player(100, -40, 6, 12, sent);           // chunk (6, -3)
        assertFalse(BrGame.chunksArrived(p), "nada chegou ainda");
        sent.addAll(square(6, -3, 2));
        assertFalse(BrGame.chunksArrived(p), "só perto chegou");
        sent.addAll(square(6, -3, 6));
        assertTrue(BrGame.chunksArrived(p), "tudo até a distância de visão do servidor (6)");
    }

    @Test
    void usesTheSmallerOfServerAndClientDistance() {
        Set<Long> sent = square(0, 0, 3);
        assertTrue(BrGame.chunksArrived(player(8, 8, 10, 4, sent)), "o cliente só pede 4 chunks");
        assertFalse(BrGame.chunksArrived(player(8, 8, 10, 0, sent)), "sem a distância do cliente vale a do servidor");
    }

    @Test
    void neverWaitsBeyondTheCap() {
        Set<Long> sent = square(0, 0, BrGame.CHUNK_WAIT_RADIUS);
        assertTrue(BrGame.chunksArrived(player(8, 8, 32, 32, sent)));
    }
}
