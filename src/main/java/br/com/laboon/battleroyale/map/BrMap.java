package br.com.laboon.battleroyale.map;

import br.com.laboon.game.arena.Arena;
import br.com.laboon.game.arena.SimpleArena;
import br.com.laboon.game.arena.SpawnPoint;
import br.com.laboon.game.geometry.Coordinate;
import br.com.laboon.game.team.TeamColor;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Mapa de UMA sala, gerado na hora (mundo novo com semente aleatória): onde ficam a Cornucópia, as jaulas, os
 * baús, a borda e a arena do deathmatch. Não existe arquivo de mapas — cada partida tem terreno, cavernas e ruínas
 * diferentes, como nos Hunger Games antigos.
 * <p>
 * Cada "ilha" ({@link Island}) é uma vaga de jaula em volta da Cornucópia: um spawn no solo, dois nas duplas.
 */
public final class BrMap {

    private final UUID id;
    private final String name;
    private final String displayName;
    private final String worldName;
    private final long seed;
    private final Coordinate lobby;
    private final Coordinate spectator;
    private final Coordinate center;
    private final int borderRadius;
    private final List<Island> islands;
    private final List<ChestPoint> middle;
    private final List<ChestPoint> field;
    private final Coordinate deathmatchCenter;
    private final int deathmatchRadius;
    private final List<Coordinate> deathmatchSpawns;

    public BrMap(UUID id, String name, String displayName, String worldName, long seed, Coordinate lobby,
                 Coordinate spectator, Coordinate center, int borderRadius, List<Island> islands, List<ChestPoint> middle,
                 List<ChestPoint> field, Coordinate deathmatchCenter, int deathmatchRadius, List<Coordinate> deathmatchSpawns) {
        this.id = Objects.requireNonNull(id);
        this.name = Objects.requireNonNull(name);
        this.displayName = displayName == null || displayName.isBlank() ? name : displayName;
        this.worldName = Objects.requireNonNull(worldName, "mundo");
        this.seed = seed;
        this.lobby = Objects.requireNonNull(lobby, "lobby");
        this.spectator = spectator == null ? lobby : spectator;
        this.center = Objects.requireNonNull(center, "centro");
        this.borderRadius = Math.max(16, borderRadius);
        this.islands = List.copyOf(islands);
        this.middle = List.copyOf(middle);
        this.field = List.copyOf(field);
        this.deathmatchCenter = deathmatchCenter == null ? center : deathmatchCenter;
        this.deathmatchRadius = Math.max(4, deathmatchRadius);
        this.deathmatchSpawns = List.copyOf(deathmatchSpawns);
    }

    public UUID id() { return id; }
    public String name() { return name; }
    public String displayName() { return displayName; }
    public Optional<String> worldName() { return Optional.of(worldName); }
    public long seed() { return seed; }
    public Coordinate lobby() { return lobby; }
    public Coordinate spectator() { return spectator; }
    public Coordinate center() { return center; }
    public int borderRadius() { return borderRadius; }
    public List<Island> islands() { return islands; }
    public List<ChestPoint> middleChests() { return middle; }
    public List<ChestPoint> fieldChests() { return field; }
    public Coordinate deathmatchCenter() { return deathmatchCenter; }
    public int deathmatchRadius() { return deathmatchRadius; }
    public List<Coordinate> deathmatchSpawns() { return deathmatchSpawns; }

    public Optional<Island> island(int index) {
        return index >= 0 && index < islands.size() ? Optional.of(islands.get(index)) : Optional.empty();
    }

    /** Todos os baús (vagas, campo e Cornucópia). */
    public List<ChestPoint> chests() {
        List<ChestPoint> all = new ArrayList<>();
        islands.forEach(i -> all.addAll(i.chests()));
        all.addAll(field);
        all.addAll(middle);
        return all;
    }

    public Optional<ChestPoint> chestAt(int x, int y, int z) {
        return chests().stream().filter(c -> c.sameBlock(x, y, z)).findFirst();
    }

    /** O bloco fica na arena do deathmatch (cilindro da arena, com folga para as paredes). */
    public boolean inDeathmatchArena(int x, int y, int z) {
        double dx = x + 0.5 - deathmatchCenter.x(), dz = z + 0.5 - deathmatchCenter.z();
        int r = deathmatchRadius + 3;
        return dx * dx + dz * dz <= r * r && y >= deathmatchCenter.y() - 4 && y <= deathmatchCenter.y() + 24;
    }

    /**
     * {@link Arena} do Laboon-Game para a sala. Solo: os spawns não têm time (o Laboon-Game sorteia uma jaula por
     * jogador, sem o limite de 12 cores). Duplas: cada vaga é um time (cor por índice, até 12 duplas).
     */
    public Arena toArena(UUID laboonId, int teamSize, int slots) {
        SimpleArena.Builder b = SimpleArena.builder(name, worldName).id(laboonId);
        TeamColor[] colors = TeamColor.values();
        int count = Math.min(slots, islands.size());
        if (teamSize > 1) count = Math.min(count, colors.length);
        for (int i = 0; i < count; i++) {
            Island island = islands.get(i);
            for (int s = 0; s < Math.min(teamSize, island.spawns().size()); s++) {
                Coordinate c = island.spawns().get(s);
                b.spawn(new SpawnPoint(island.id() + "-" + s, c.x(), c.y(), c.z(), c.yaw(), c.pitch(),
                        teamSize > 1 ? colors[i] : null));
            }
        }
        b.lobby(new SpawnPoint("lobby", lobby.x(), lobby.y(), lobby.z(), lobby.yaw(), lobby.pitch()));
        b.spectator(new SpawnPoint("spectator", spectator.x(), spectator.y(), spectator.z(), spectator.yaw(), spectator.pitch()));
        return b.build();
    }

    /** Vaga de um spawn ({@code island_07-0} → 6). */
    public static int islandOf(SpawnPoint spawn) {
        String id = spawn.id();
        try {
            int start = id.indexOf('_') + 1, dash = id.lastIndexOf('-');
            return Integer.parseInt(id.substring(start, dash < start ? id.length() : dash)) - 1;
        } catch (RuntimeException e) {
            return spawn.team() == null ? 0 : spawn.team().ordinal();
        }
    }

    @Override
    public String toString() {
        return "BrMap[" + name + "@" + worldName + ", semente " + seed + ", " + islands.size() + " jaulas, "
                + middle.size() + "+" + field.size() + " baús]";
    }
}
