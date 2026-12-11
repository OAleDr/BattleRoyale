package br.com.laboon.battleroyale.room;

import br.com.laboon.battleroyale.map.BrMap;
import br.com.laboon.battleroyale.mode.BrMode;
import br.com.laboon.battleroyale.world.WorldFactory;
import br.com.laboon.game.arena.Arena;
import br.com.laboon.game.room.ArenaProvider;
import org.bukkit.Bukkit;
import org.bukkit.World;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * {@link ArenaProvider} do laboon-game para as salas do Battle Royale: cada sala ganha um mundo NOVO, gerado na hora
 * com semente aleatória ({@link WorldFactory}) — biomas, cavernas, minérios e ruínas diferentes a cada partida. No
 * fim da sala o mundo é descarregado e apagado (é o "reset" da arena).
 */
public final class BrArenaProvider implements ArenaProvider {

    /** Mapa gerado de uma sala aberta e o modo dela. */
    public record Bound(BrMap map, BrMode mode, String roomId) {}

    private final WorldFactory worlds;
    private final Function<String, Optional<BrMode>> modes;
    private final Logger logger;
    private final Map<String, Bound> byWorld = new ConcurrentHashMap<>();

    public BrArenaProvider(WorldFactory worlds, Function<String, Optional<BrMode>> modes, Logger logger) {
        this.worlds = worlds;
        this.modes = modes;
        this.logger = logger;
    }

    public Optional<Bound> boundOf(Arena arena) {
        return arena == null ? Optional.empty() : Optional.ofNullable(byWorld.get(arena.getWorldName()));
    }

    public Optional<Bound> boundOfWorld(String world) {
        return Optional.ofNullable(byWorld.get(world));
    }

    /** Gerar um mundo trava a thread principal por vários segundos: só a versão assíncrona é aceita. */
    @Override
    public Optional<Arena> acquire(String modeId, String roomId) {
        logger.warning("[Salas] abertura síncrona pedida para " + roomId + "; o Battle Royale só abre salas em segundo plano");
        return Optional.empty();
    }

    @Override
    public CompletableFuture<Optional<Arena>> acquireAsync(String modeId, String roomId) {
        Optional<BrMode> mode = modes.apply(modeId);
        if (mode.isEmpty()) return CompletableFuture.completedFuture(Optional.empty());
        BrMode m = mode.get();
        return worlds.create(roomId, m.maxPlayers(), m.teamSize()).thenApply(map -> {
            byWorld.put(map.worldName().orElseThrow(), new Bound(map, m, roomId));
            UUID id = UUID.nameUUIDFromBytes(("br-room:" + roomId).getBytes(StandardCharsets.UTF_8));
            return Optional.of(map.toArena(id, m.teamSize(), m.islands()));
        });
    }

    @Override
    public void release(String modeId, Arena arena) {
        byWorld.remove(arena.getWorldName());
        World world = Bukkit.getWorld(arena.getWorldName());
        if (world != null) worlds.discard(world);
    }

    public WorldFactory worlds() {
        return worlds;
    }

    public Map<String, Bound> open() {
        return Map.copyOf(byWorld);
    }
}
