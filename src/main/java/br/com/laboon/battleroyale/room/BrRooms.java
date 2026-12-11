package br.com.laboon.battleroyale.room;

import br.com.laboon.core.server.room.RoomServices;
import br.com.laboon.game.Game;
import br.com.laboon.game.room.RoomCapacity;
import br.com.laboon.game.room.RoomManager;
import br.com.laboon.game.room.RoomPublisher;
import br.com.laboon.game.room.RoomSettings;
import br.com.laboon.game.room.redis.RedisRoomPublisher;
import br.com.laboon.game.room.redis.RedisRoomRequestHandler;
import br.com.laboon.battleroyale.config.BrConfig;
import br.com.laboon.battleroyale.game.GameObserver;
import br.com.laboon.battleroyale.game.JoinOutcome;
import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrGameManager;
import br.com.laboon.battleroyale.game.BrServices;
import br.com.laboon.battleroyale.world.WorldFactory;
import br.com.laboon.battleroyale.mode.BrMode;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Salas sob demanda do Battle Royale sobre o {@link RoomManager} do laboon-game — o mesmo mecanismo do CTF: o
 * servidor sobe sem salas; uma sala abre quando o proxy pede (Redis) ou quando alguém entra; cada sala roda num
 * mundo gerado só para ela e fecha no fim (mundo apagado) ou quando fica vazia. Uma arena nunca atende duas partidas: o
 * {@code GameManager} reserva a arena da sala pelo id dela.
 */
public final class BrRooms implements GameObserver, AutoCloseable {

    private final Plugin plugin;
    private final BrServices services;
    private final BrGameManager games;
    private final WorldFactory worlds;
    private final RoomServices network;
    private final LobbyService lobby;
    private final BrConfig.Rooms config;
    private final List<BrMode> modes;
    private final BrArenaProvider provider;
    private final RoomManager rooms;
    private final RoomPublisher publisher;
    private final Map<String, CompletableFuture<Optional<BrGame>>> opening = new ConcurrentHashMap<>();
    private BukkitTask ticker;

    public BrRooms(Plugin plugin, BrServices services, BrGameManager games, WorldFactory worlds, RoomServices network, LobbyService lobby, BrConfig.Rooms config, List<BrMode> modes, LongSupplier clock) {
        this.plugin = plugin;
        this.services = services;
        this.games = games;
        this.worlds = worlds;
        this.network = network;
        this.lobby = lobby;
        this.config = config;
        this.modes = List.copyOf(modes);
        this.provider = new BrArenaProvider(worlds, this::mode, plugin.getLogger());
        for (BrMode mode : this.modes) games.registerMode(mode, arena -> provider.boundOf(arena).map(BrArenaProvider.Bound::map));
        RoomCapacity.Settings capacity = new RoomCapacity.Settings(config.maxRooms(), config.maxMemoryUsage(),
                config.reservedMemoryMb(), config.memoryPerRoomMb(), 0.3);
        this.publisher = network != null ? new RedisRoomPublisher(network.rooms(), network.serverType()) : RoomPublisher.NONE;
        String server = !config.serverName().isEmpty() ? config.serverName()
                : network != null ? network.serverName() : plugin.getServer().getName().toLowerCase(Locale.ROOT) + "-br";
        this.rooms = new RoomManager(server, games.laboon(), provider, new RoomCapacity(capacity), publisher, clock);
        for (BrMode mode : this.modes) {
            rooms.registerMode(mode.id(), new RoomSettings(mode.warmRooms(), mode.maxRooms(), config.idleTimeoutSeconds()));
        }
    }

    public void start() {
        int removed = worlds.cleanup();
        if (removed > 0) plugin.getLogger().info("[Salas] " + removed + " mundo(s) de partidas antigas apagado(s).");
        if (publisher instanceof RedisRoomPublisher redis) {
            try {
                new RedisRoomRequestHandler(rooms, redis, network.requests(), task -> Bukkit.getScheduler().runTask(plugin, task)).start();
                plugin.getLogger().info("[Salas] atendendo pedidos do proxy como " + rooms.getServer() + ".");
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "[Salas] pedidos do proxy indisponíveis; salas só locais", e);
            }
        } else {
            plugin.getLogger().info("[Salas] sem rede (rooms.standalone): salas abertas por quem entra neste servidor.");
        }
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public RoomManager rooms() { return rooms; }
    public Plugin plugin() { return plugin; }
    public BrArenaProvider provider() { return provider; }
    public List<BrMode> modes() { return modes; }
    public Optional<RoomServices> network() { return Optional.ofNullable(network); }

    public Optional<BrMode> mode(String id) {
        return id == null ? Optional.empty() : modes.stream().filter(m -> m.id().equalsIgnoreCase(id)).findFirst();
    }

    public BrMode defaultMode() {
        return modes.getFirst();
    }

    public void tick() {
        for (Game g : rooms.rooms()) attach(g);
        rooms.tick();
    }

    /** {@link BrGame} da sala (criado na primeira vez). */
    public Optional<BrGame> attach(Game game) {
        Optional<String> roomId = rooms.roomIdOf(game);
        Optional<BrArenaProvider.Bound> bound = provider.boundOf(game.getArena());
        if (roomId.isEmpty() || bound.isEmpty()) return Optional.empty();
        String id = roomId.get();
        return Optional.of(games.attach(game, id, bound.get().map(), bound.get().mode(), gp -> rooms.join(id, gp)));
    }

    /**
     * Põe o jogador numa sala: a reservada pelo proxy; senão a melhor sala do modo (a mais adiantada e cheia);
     * senão abre uma (o mundo é gerado fora da thread principal; o resultado chega depois, na thread principal).
     */
    public CompletableFuture<JoinOutcome> join(Player player, String modeId, String assignedRoom) {
        if (services.index().inGame(player.getUniqueId())) return CompletableFuture.completedFuture(JoinOutcome.ALREADY_IN_GAME);
        if (assignedRoom != null) {
            Optional<BrGame> assigned = rooms.findRoom(assignedRoom).flatMap(this::attach);
            if (assigned.isPresent()) {
                JoinOutcome r = assigned.get().join(player);
                if (r.success()) return CompletableFuture.completedFuture(r);
            }
        }
        BrMode mode = mode(modeId).orElse(defaultMode());
        for (Game g : rooms.findJoinable(mode.id(), 1)) {
            Optional<BrGame> sg = attach(g);
            if (sg.isPresent() && sg.get().phase().allowsJoin()) {
                JoinOutcome r = sg.get().join(player);
                if (r.success()) return CompletableFuture.completedFuture(r);
            }
        }
        UUID id = player.getUniqueId();
        return open(mode).thenCompose(game -> onMain(() -> {
            Player online = Bukkit.getPlayer(id);
            if (online == null) return JoinOutcome.CANCELLED;
            if (services.index().inGame(id)) return JoinOutcome.ALREADY_IN_GAME;
            return game.map(g -> g.join(online)).orElse(JoinOutcome.NO_ROOM);
        }));
    }

    /** Sala nova do modo; quem pede junto espera a mesma abertura. */
    public CompletableFuture<Optional<BrGame>> open(BrMode mode) {
        String key = "mode:" + mode.id();
        CompletableFuture<Optional<BrGame>> running = opening.get(key);
        if (running != null) return running;
        // a sala pronta do modo ainda sendo gerada: espera por ela (sem vaga de memória para outra, abrir falharia)
        CompletableFuture<Optional<Game>> base = rooms.canOpenRoom(mode.id())
                ? rooms.openRoomAsync(mode.id())
                : rooms.pendingOpen(mode.id()).orElseGet(() -> rooms.openRoomAsync(mode.id()));
        CompletableFuture<Optional<BrGame>> started = base
                .exceptionally(error -> {
                    plugin.getLogger().log(Level.WARNING, "[Salas] falha ao abrir sala", error);
                    return Optional.empty();
                })
                .thenCompose(game -> onMain(() -> game.flatMap(this::attach)));
        if (!started.isDone()) {
            opening.put(key, started);
            started.whenComplete((g, e) -> opening.remove(key, started));
        }
        return started;
    }

    private <T> CompletableFuture<T> onMain(Supplier<T> task) {
        if (Bukkit.isPrimaryThread()) {
            try {
                return CompletableFuture.completedFuture(task.get());
            } catch (RuntimeException e) {
                return CompletableFuture.failedFuture(e);
            }
        }
        CompletableFuture<T> future = new CompletableFuture<>();
        if (!plugin.isEnabled()) {
            future.completeExceptionally(new IllegalStateException("Battle Royale desligado"));
            return future;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                future.complete(task.get());
            } catch (RuntimeException e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    // ------------------------------------------------------------------ observador

    @Override
    public void onPlayerLeft(BrGame game, UUID player, boolean toLobby) {
        if (!toLobby || network == null) return;
        Player p = Bukkit.getPlayer(player);
        if (p != null) lobby.sendToLobby(p);
    }

    @Override
    public void onRoomFinished(BrGame game, List<UUID> players) {
        if (network == null || !plugin.isEnabled()) return;
        for (UUID id : players) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) lobby.sendToLobby(p);
        }
    }

    @Override
    public void close() {
        if (ticker != null) ticker.cancel();
        ticker = null;
        rooms.close();
    }
}
