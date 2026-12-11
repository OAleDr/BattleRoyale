package br.com.laboon.battleroyale.map;

import br.com.laboon.game.geometry.Coordinate;
import br.com.laboon.battleroyale.loot.ChestType;

import java.util.Objects;

/**
 * Um baú do mapa, identificado pela configuração (nunca por proximidade): id único no mapa, posição do bloco e
 * categoria. No refill o baú volta a existir nesta posição mesmo que tenha sido quebrado.
 *
 * @param island índice da ilha dona do baú, ou {@code -1} para os baús do centro
 */
public record ChestPoint(String id, int x, int y, int z, ChestType type, int island) {

    public ChestPoint {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
    }

    public Coordinate coordinate() {
        return new Coordinate(x, y, z);
    }

    public boolean sameBlock(int bx, int by, int bz) {
        return x == bx && y == by && z == bz;
    }
}
