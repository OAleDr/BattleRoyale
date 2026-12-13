package br.com.laboon.battleroyale.game;

import br.com.laboon.game.Game;
import br.com.laboon.game.GameContext;
import br.com.laboon.game.GameManager;
import br.com.laboon.game.GameState;
import br.com.laboon.game.arena.Arena;
import br.com.laboon.game.event.CountdownTickEvent;
import br.com.laboon.game.event.EventPriority;
import br.com.laboon.game.event.GameDeathEvent;
import br.com.laboon.game.event.GameEvent;
import br.com.laboon.game.event.GameStateChangeEvent;
import br.com.laboon.game.event.PlayerLeaveGameEvent;
import br.com.laboon.game.event.PlayerRespawnEvent;
import br.com.laboon.game.event.Subscription;
import br.com.laboon.game.match.JoinResult;
import br.com.laboon.game.match.Match;
import br.com.laboon.game.player.GamePlayer;
import br.com.laboon.battleroyale.map.BrMap;
import br.com.laboon.battleroyale.mode.BrMode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;

/**
 * Partidas do SkyWars sobre o {@link GameManager} do Laboon-Game (como o CTF): cada sala do RoomManager ganha o
 * seu {@link BrGame}, e os eventos do barramento (um só para todas as salas) vão para o dono da partida.
 */
public final class BrGameManager implements AutoCloseable {

    private final BrServices services;
    private final GameManager laboon;
    private final GameContext context;
    private final Map<String, BrGame> byRoom = new LinkedHashMap<>();
    private final Map<Match, BrGame> byMatch = new IdentityHashMap<>();
    private final List<Subscription> subscriptions = new ArrayList<>();

    public BrGameManager(BrServices services, GameContext context) {
        this.services = services;
        this.context = context;
        this.laboon = new GameManager(context);
        subscribe(GameStateChangeEvent.class, e -> game(e.match()).ifPresent(g -> {
            g.onLaboonState(e.from(), e.to());
            if (e.to() == GameState.ENDED) remove(g);
        }));
        subscribe(CountdownTickEvent.class, e -> game(e.match()).ifPresent(g -> g.onCountdownTick(e.secondsRemaining())));
        subscribe(GameDeathEvent.class, e -> game(e.match()).ifPresent(g -> g.onDeath(e)));
        subscribe(PlayerRespawnEvent.class, e -> game(e.match()).ifPresent(g -> g.onRespawn(e.player().getUniqueId())));
        subscribe(PlayerLeaveGameEvent.class, e -> game(e.match()).ifPresent(g -> g.onLaboonLeave(e.player().getUniqueId())));
    }

    private <E extends GameEvent> void subscribe(Class<E> type, Consumer<E> handler) {
        subscriptions.add(context.eventBus().subscribe(type, EventPriority.NORMAL, e -> {
            try {
                handler.accept(e);
            } catch (RuntimeException ex) {
                services.plugin().getLogger().log(Level.SEVERE, "Erro tratando " + type.getSimpleName(), ex);
            }
        }));
    }

    public GameManager laboon() {
        return laboon;
    }

    /**
     * Registra o modo no Laboon-Game. A configuração de cada partida depende do mapa da sala (capacidade pelas
     * ilhas), por isso a fábrica recebe a arena.
     */
    public void registerMode(BrMode mode, Function<Arena, Optional<BrMap>> mapOf) {
        int rejoin = services.config().get().combat().rejoinSeconds();
        int credit = services.config().get().combat().killCreditSeconds();
        laboon.registerMode(mode.id(), BrGameMode.settings(mode, null, rejoin, credit),
                arena -> new BrGameMode(BrGameMode.settings(mode, mapOf.apply(arena).orElse(null),
                        services.config().get().combat().rejoinSeconds(), services.config().get().combat().killCreditSeconds()),
                        services.config().get().combat().rejoinSeconds() > 0)
                        // ninguém vence nas jaulas nem no banho de sangue
                        .decideWhen(match -> game(match).map(BrGame::canDecideWinner).orElse(true))
                        // no banho de sangue quem morre volta de glider (o BrGame decide)
                        .respawnWhen((match, player) -> game(match).map(g -> g.canRespawn(player.getUniqueId())).orElse(false)));
    }

    public synchronized BrGame attach(Game game, String roomId, BrMap map, BrMode mode, Function<GamePlayer, JoinResult> joiner) {
        BrGame existing = byMatch.get(game.getMatch());
        if (existing != null) return existing;
        BrGame created = new BrGame(services, roomId, roomNumber(roomId), map, mode, game, joiner);
        created.placeWaitingIsland();
        byRoom.put(roomId, created);
        byMatch.put(game.getMatch(), created);
        return created;
    }

    static int roomNumber(String roomId) {
        int i = roomId.length();
        while (i > 0 && Character.isDigit(roomId.charAt(i - 1))) i--;
        try {
            return i == roomId.length() ? Math.floorMod(roomId.hashCode(), 1000) : Integer.parseInt(roomId.substring(i));
        } catch (NumberFormatException e) {
            return Math.floorMod(roomId.hashCode(), 1000);
        }
    }

    private synchronized Optional<BrGame> game(Match match) {
        return Optional.ofNullable(byMatch.get(match));
    }

    public synchronized Optional<BrGame> byRoom(String roomId) {
        return Optional.ofNullable(byRoom.get(roomId));
    }

    public synchronized Optional<BrGame> byWorld(String world) {
        return byRoom.values().stream().filter(g -> g.laboon().getArena().getWorldName().equals(world)).findFirst();
    }

    public synchronized Collection<BrGame> games() {
        return List.copyOf(byRoom.values());
    }

    public Optional<BrGame> gameOf(UUID player) {
        return services.index().gameOf(player);
    }

    /** Descarta a sala: jogadores restaurados; o RoomManager devolve o mundo em seguida. */
    public synchronized void remove(BrGame game) {
        try {
            game.dispose();
        } catch (RuntimeException e) {
            services.plugin().getLogger().log(Level.SEVERE, "Erro ao encerrar " + game.roomId(), e);
        } finally {
            byRoom.values().removeIf(g -> g == game);
            byMatch.values().removeIf(g -> g == game);
        }
    }

    /** Desligamento, parte 1: devolve os jogadores e para de ouvir o barramento. */
    public synchronized void disposeAll() {
        for (BrGame g : List.copyOf(byRoom.values())) remove(g);
        subscriptions.forEach(Subscription::unsubscribe);
        subscriptions.clear();
    }

    @Override
    public synchronized void close() {
        disposeAll();
        laboon.close();
    }
}
