package br.com.laboon.battleroyale.map;

import br.com.laboon.game.geometry.Coordinate;

import java.util.List;
import java.util.Optional;

/**
 * Ilha inicial: spawns (1 no solo, 2 no doubles), posições das cages (por padrão, as dos spawns) e os baús.
 *
 * @param index  posição da ilha no mapa (0..n-1); define a cor do time no doubles
 * @param spawns spawns na ordem
 * @param cages  posição da cage de cada spawn (vazio ou menor = usa o spawn)
 * @param chests baús da ilha
 */
public record Island(int index, List<Coordinate> spawns, List<Coordinate> cages, List<ChestPoint> chests) {

    public Island {
        spawns = List.copyOf(spawns);
        cages = List.copyOf(cages);
        chests = List.copyOf(chests);
    }

    public String id() {
        return "island_" + String.format("%02d", index + 1);
    }

    /** Cage do spawn {@code i} (a do mapa, ou o próprio spawn). */
    public Coordinate cage(int i) {
        return i < cages.size() ? cages.get(i) : spawns.get(i);
    }

    public Optional<Coordinate> spawn(int i) {
        return i < spawns.size() ? Optional.of(spawns.get(i)) : Optional.empty();
    }
}
