package br.com.laboon.battleroyale.game;

import br.com.laboon.game.Game;
import br.com.laboon.game.GameState;
import br.com.laboon.game.arena.SpawnPoint;
import br.com.laboon.game.death.DeathCause;
import br.com.laboon.game.death.DeathContext;
import br.com.laboon.game.event.GameDeathEvent;
import br.com.laboon.game.geometry.Coordinate;
import br.com.laboon.game.match.JoinResult;
import br.com.laboon.game.match.Match;
import br.com.laboon.game.match.MatchResult;
import br.com.laboon.game.player.GamePlayer;
import br.com.laboon.game.player.PlayerState;
import br.com.laboon.game.team.GameTeam;
import br.com.laboon.game.team.TeamColor;
import br.com.laboon.battleroyale.config.BrConfig;
import br.com.laboon.battleroyale.config.Messages;
import br.com.laboon.battleroyale.hud.BrScoreboards;
import br.com.laboon.battleroyale.hud.ScoreboardConfig;
import br.com.laboon.battleroyale.loot.ChestService;
import br.com.laboon.battleroyale.loot.LootPhase;
import br.com.laboon.battleroyale.map.BrMap;
import br.com.laboon.battleroyale.mode.BorderSettings;
import br.com.laboon.battleroyale.mode.BrMode;
import br.com.laboon.battleroyale.mode.DeathmatchSettings;
import br.com.laboon.battleroyale.mode.Timeline;
import br.com.laboon.battleroyale.mode.TimelineEvent;
import br.com.laboon.battleroyale.stats.MatchOutcome;
import br.com.laboon.battleroyale.util.Coords;
import br.com.laboon.battleroyale.util.Text;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import br.com.laboon.battleroyale.special.GearCosmetics;
import br.com.laboon.battleroyale.special.Gliders;
import br.com.laboon.battleroyale.special.Legendary;
import br.com.laboon.battleroyale.special.SpecialItems;
import br.com.laboon.game.death.DeathOutcome;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.logging.Level;

/**
 * Uma partida de Battle Royale numa sala: a partida do Laboon-Game ({@link Match}: jogadores, times, contagem,
 * mortes, eliminação, vencedor) mais o que é próprio do modo, no estilo dos Hunger Games clássicos:
 * <pre>
 * WAITING → STARTING → CAGES (jaulas em volta da Cornucópia)
 *   → BLOODBATH (PvP, 2 min) → MINING (sem PvP, 10 min) → BATTLE (PvP de volta + refill da Cornucópia)
 *   → BORDER (a borda fecha) → DEATHMATCH_CAGES (arena, parados) → DEATHMATCH → ENDING → RESETTING
 * </pre>
 * O deathmatch também começa antes do horário quando sobram poucos vivos com o PvP liberado. Tudo roda na thread
 * principal e o que é da sala (mundo, baús, jaulas, borda, placar) pertence só a ela.
 */
public final class BrGame {

    private static final String CAGE_TIMER = "br-cages";
    /** Espera, com as jaulas fechadas, até o mapa em volta de cada um chegar ao jogo dele. */
    private static final String CAGE_CHUNKS_TIMER = "br-cage-chunks";
    /** Limite dessa espera (segundos): depois dela as jaulas abrem de qualquer jeito. */
    static final int CHUNK_WAIT_MAX_SECONDS = 20;
    /** Raio máximo (chunks) que precisa ter chegado ao jogador antes de abrir. */
    static final int CHUNK_WAIT_RADIUS = 8;
    private static final String CLOCK_TIMER = "br-clock";
    private static final String DEATHMATCH_TIMER = "br-deathmatch";

    private final BrServices services;
    private final String roomId;
    private final int number;
    private final BrMap map;
    private final BrMode mode;
    private final Game game;
    private final Match match;
    private final Function<GamePlayer, JoinResult> joiner;
    private final BrConfig config;
    private final Map<UUID, BrParticipant> participants = new LinkedHashMap<>();
    private final Set<UUID> leaving = new HashSet<>();
    /** Quem recebe todos os itens especiais quando as jaulas abrem ({@code /br test}). */
    private final Set<UUID> testKit = new HashSet<>();
    private final Set<Long> placed = new HashSet<>();
    private final CageService cages;
    private final CircleBorder border;
    private final BrScoreboards boards;
    private final BossBar bar = BossBar.bossBar(net.kyori.adventure.text.Component.empty(), 1f, BossBar.Color.YELLOW,
            BossBar.Overlay.PROGRESS);
    private BrPhase phase = BrPhase.WAITING;
    private ChestService chests;
    private int elapsed;
    private int countdown;
    private int refills;
    /** Segundo do deathmatch antecipado (aviso já dado), ou -1. */
    private int deathmatchAt = -1;
    /** O que já foi avisado da borda em etapas: etapa andando e se estava parada (para avisar só nas trocas). */
    private int borderStageSeen;
    private boolean borderPauseSeen;
    /** Segundo em que a luta na arena acaba por tempo, ou -1. */
    private int deathmatchEndsAt = -1;
    private boolean disposed;

    /** Ilha de espera colada acima da Cornucópia; some quando os jogadores vão para as jaulas. */
    private br.com.laboon.bukkit.game.WaitingIsland.Placement waitingIsland;
    /** Plataforma de vidro de reserva quando não há ilha de espera. */
    private final List<Block> platform = new ArrayList<>();

    public BrGame(BrServices services, String roomId, int number, BrMap map, BrMode mode, Game game,
                  Function<GamePlayer, JoinResult> joiner) {
        this.services = services;
        this.roomId = roomId;
        this.number = number;
        this.map = map;
        this.mode = mode;
        this.game = game;
        this.match = game.getMatch();
        this.joiner = joiner;
        this.config = services.config().get();
        this.cages = new CageService(net.kyori.adventure.key.Key.key(config.cages().model()), services.plugin().getLogger());
        this.border = new CircleBorder(services.plugin(), new org.bukkit.NamespacedKey("battleroyale", "border"), this::world,
                this::online, () -> phase.playing() ? alivePlayers() : List.of());
        this.boards = new BrScoreboards(services.plugin().getLogger());
    }

    /** Cola a ilha de espera ({@code waiting-island} do config) acima do centro; sem ela, uma plataforma de vidro. */
    void placeWaitingIsland() {
        if (world() == null) return;
        if (services.plugin() instanceof org.bukkit.plugin.java.JavaPlugin plugin) {
            try {
                waitingIsland = br.com.laboon.bukkit.game.WaitingIsland.of(plugin).map(i -> i.paste(lobbyLocation())).orElse(null);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "[Sala " + roomId + "] ilha de espera não colada", e);
            }
        }
        if (waitingIsland != null) return;
        Block feet = lobbyLocation().getBlock();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                Block b = feet.getRelative(dx, -1, dz);
                if (!b.getType().isAir()) continue;
                b.setType(Math.abs(dx) == 4 || Math.abs(dz) == 4 ? Material.YELLOW_STAINED_GLASS : Material.WHITE_STAINED_GLASS, false);
                platform.add(b);
            }
        }
    }

    /** O bloco é da ilha de espera ainda colada. */
    public boolean isWaitingIslandBlock(Block block) {
        return (waitingIsland != null && waitingIsland.contains(block)) || platform.contains(block);
    }

    /** O jogador saiu da área de espera (caiu ou passou das bordas). */
    public boolean leftWaitingIsland(Location at) {
        if (waitingIsland != null) return waitingIsland.left(at);
        Location lobby = lobbyLocation();
        return !platform.isEmpty() && (at.getY() < lobby.getY() - 4 || Math.abs(at.getX() - lobby.getX()) > 6
                || Math.abs(at.getZ() - lobby.getZ()) > 6);
    }

    private void removeWaitingIsland() {
        if (waitingIsland != null) waitingIsland.remove(services.plugin());
        waitingIsland = null;
        for (Block b : platform) b.setType(Material.AIR, false);
        platform.clear();
    }

    // ------------------------------------------------------------------ consulta

    public String roomId() { return roomId; }
    public int number() { return number; }
    public BrMap map() { return map; }
    public BrMode mode() { return mode; }
    public Game laboon() { return game; }
    public Match match() { return match; }
    public BrPhase phase() { return phase; }
    public CircleBorder border() { return border; }
    public int elapsed() { return elapsed; }
    public int refills() { return refills; }
    public CageService cages() { return cages; }
    public Optional<ChestService> chests() { return Optional.ofNullable(chests); }

    /** Fase do loot agora: a dos baús de ruína abertos pela primeira vez (depois do refill, a tabela de refill). */
    public LootPhase lootPhase() { return refills > 0 ? LootPhase.REFILL : LootPhase.INITIAL; }
    public boolean disposed() { return disposed; }

    public World world() {
        return Bukkit.getWorld(game.getArena().getWorldName());
    }

    public Collection<BrParticipant> participants() {
        return List.copyOf(participants.values());
    }

    public Optional<BrParticipant> participant(UUID id) {
        return Optional.ofNullable(participants.get(id));
    }

    /** Jogadores ainda na disputa e online. */
    public List<Player> alivePlayers() {
        List<Player> out = new ArrayList<>();
        for (BrParticipant p : participants.values()) {
            if (p.laboon().getState() != PlayerState.PLAYING) continue;
            Player pl = Bukkit.getPlayer(p.id());
            if (pl != null) out.add(pl);
        }
        return out;
    }

    public List<Player> online() {
        List<Player> out = new ArrayList<>();
        for (UUID id : participants.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) out.add(p);
        }
        return out;
    }

    /** Dois jogadores são da mesma dupla (fogo amigo). */
    public boolean sameTeam(UUID a, UUID b) {
        if (!match.isTeamGame()) return false;
        Optional<GameTeam> ta = match.findTeam(a), tb = match.findTeam(b);
        return ta.isPresent() && tb.isPresent() && ta.get().getColor() == tb.get().getColor();
    }

    /** Lados ainda na disputa: jogadores vivos no solo, duplas com alguém vivo nas duplas. */
    public int sidesAlive() {
        return sidesAliveWithout(null);
    }

    /** Lados que continuariam na disputa se {@code gone} saísse dela ({@code null}: ninguém sai). */
    int sidesAliveWithout(UUID gone) {
        Set<Object> sides = new HashSet<>();
        for (BrParticipant p : participants.values()) {
            if (p.id().equals(gone)) continue;
            PlayerState st = p.laboon().getState();
            if (st != PlayerState.PLAYING && st != PlayerState.DISCONNECTED) continue;
            sides.add(match.isTeamGame() ? match.findTeam(p.id()).<Object>map(GameTeam::getColor).orElse(p.id()) : p.id());
        }
        return sides.size();
    }

    /** Altura abaixo da qual o jogador morre no vazio. */
    public double voidY() {
        World w = world();
        return (w == null ? -64 : w.getMinHeight()) - config.combat().voidMargin();
    }

    public Location lobbyLocation() {
        return Coords.location(world(), map.lobby());
    }

    /** Onde os espectadores ficam: em cima da Cornucópia, ou da arena durante o deathmatch. */
    public Location spectatorLocation() {
        if (inDeathmatch()) {
            Coordinate c = map.deathmatchCenter();
            return new Location(world(), c.x(), c.y() + 10, c.z(), 0, 60);
        }
        return Coords.location(world(), map.spectator());
    }

    public boolean inDeathmatch() {
        return phase == BrPhase.DEATHMATCH_CAGES || phase == BrPhase.DEATHMATCH
                || (phase == BrPhase.ENDING && deathmatchEndsAt >= 0);
    }

    /**
     * Na arena do deathmatch só se quebra o que os jogadores colocaram (o chão e as paredes da arena ficam).
     */
    public boolean protectedBlock(Block block) {
        if (!map.inDeathmatchArena(block.getX(), block.getY(), block.getZ())) return false;
        return !placed.contains(block.getBlockKey());
    }

    /** Bloco colocado por um jogador nesta partida. */
    public void markPlaced(Block block) {
        placed.add(block.getBlockKey());
    }

    public Messages messages() {
        return services.messages().get();
    }

    // ------------------------------------------------------------------ entrada e saída

    public JoinOutcome join(Player player) {
        if (disposed || !phase.allowsJoin()) return JoinOutcome.NOT_JOINABLE;
        if (participants.containsKey(player.getUniqueId()) || services.index().inGame(player.getUniqueId())) {
            return JoinOutcome.ALREADY_IN_GAME;
        }
        BrParticipant p = new BrParticipant(player, PlayerSnapshot.capture(player));
        participants.put(p.id(), p);
        JoinResult result = joiner.apply(p.laboon());
        if (!result.isSuccess()) {
            participants.remove(p.id());
            return switch (result) {
                case FULL -> JoinOutcome.FULL;
                case ALREADY_JOINED -> JoinOutcome.ALREADY_IN_GAME;
                case CANCELLED -> JoinOutcome.CANCELLED;
                default -> JoinOutcome.NOT_JOINABLE;
            };
        }
        services.index().bind(p.id(), this);
        pairUp(p);
        PlayerSnapshot.reset(player);
        player.setGameMode(GameMode.ADVENTURE);
        player.teleport(lobbyLocation());
        services.lobbyItems().get().give(player, messages());
        boards.add(player, services.scoreboard().get().title());
        player.showBossBar(bar);
        services.observers().forEach(o -> o.onPlayerJoined(this, p.id()));
        messages().broadcast(online(), "join.joined", "player", player.getName(),
                "players", String.valueOf(match.getPlayers().size()), "max", String.valueOf(match.getSettings().maxPlayers()));
        refreshBoards();
        return JoinOutcome.JOINED;
    }

    /** Duplas: o jogador completa a dupla incompleta; sem nenhuma, abre a próxima. */
    private void pairUp(BrParticipant p) {
        if (!match.isTeamGame()) return;
        List<GameTeam> teams = match.getTeams();
        Optional<GameTeam> target = teams.stream().filter(t -> t.size() > 0 && t.size() < mode.teamSize()).findFirst()
                .or(() -> teams.stream().filter(t -> t.size() == 0).findFirst());
        target.ifPresent(t -> {
            if (match.joinTeam(p.laboon(), t.getColor())) p.team(t.getColor());
        });
    }

    /**
     * Sai da sala. Com a partida começada, sair conta como eliminação (crédito ao último atacante dentro da
     * janela de abate).
     *
     * @param toLobby voltar ao lobby da rede (saída por vontade própria)
     */
    public void leave(UUID id, boolean toLobby) {
        BrParticipant p = participants.get(id);
        if (p == null) return;
        leaving.add(id);
        try {
            if (phase.started() && match.getState() == GameState.RUNNING && p.laboon().getState() == PlayerState.PLAYING) {
                match.handleDeath(id, DeathCause.DISCONNECT, null);
            }
            if (match.findPlayer(id).isPresent()) match.removePlayer(id);
        } catch (RuntimeException e) {
            services.plugin().getLogger().log(Level.WARNING, "Erro ao tirar " + p.name() + " da sala " + roomId, e);
        }
        finish(p, toLobby);
    }

    /**
     * Desconexão: com reconexão ligada e a partida em andamento, o jogador fica na partida pelo tempo configurado;
     * senão sai (e é eliminado).
     */
    public void disconnect(UUID id) {
        BrParticipant p = participants.get(id);
        if (p == null) return;
        if ((phase.playing() || phase.caged()) && phase.started() && config.combat().rejoinSeconds() > 0
                && p.laboon().getState() == PlayerState.PLAYING && match.disconnect(id)) {
            boards.remove(id);
            messages().broadcast(online(), "rejoin.disconnected", "player", p.name(),
                    "seconds", String.valueOf(config.combat().rejoinSeconds()));
            return;
        }
        leave(id, false);
    }

    /** Reconexão dentro do prazo. No deathmatch o jogador volta direto para a arena. */
    public boolean rejoin(Player player) {
        BrParticipant p = participants.get(player.getUniqueId());
        if (p == null || p.laboon().getState() != PlayerState.DISCONNECTED || !match.reconnect(player.getUniqueId())) return false;
        p.laboon().setHandle(player);
        boards.add(player, services.scoreboard().get().title());
        player.showBossBar(bar);
        if (phase.playing()) minimap(m -> m.show(player, this));
        if (inDeathmatch() && !map.inDeathmatchArena(player.getLocation().getBlockX(), player.getLocation().getBlockY(),
                player.getLocation().getBlockZ())) {
            Coordinate c = map.deathmatchCenter();
            player.teleport(new Location(world(), c.x(), c.y(), c.z()));
        }
        services.observers().forEach(o -> o.onPlayerJoined(this, p.id()));
        messages().broadcast(online(), "rejoin.back", "player", player.getName());
        refreshTeams();
        refreshBoards();
        return true;
    }

    /** O Laboon-Game tirou o jogador (prazo de reconexão esgotado). */
    void onLaboonLeave(UUID id) {
        if (leaving.contains(id)) return;
        BrParticipant p = participants.get(id);
        if (p == null) return;
        if (phase.started()) messages().broadcast(online(), "death.timeout", "player", p.name());
        finish(p, false);
    }

    private void finish(BrParticipant p, boolean toLobby) {
        participants.remove(p.id());
        leaving.remove(p.id());
        boards.remove(p.id());
        cages.remove(p.id());
        services.index().unbind(p.id(), this);
        if (phase.started() && !p.recorded()) record(p, false, false);
        Player pl = Bukkit.getPlayer(p.id());
        if (pl != null) {
            pl.hideBossBar(bar);
            minimap(m -> m.hide(pl));
            BrSpectators.leave(pl);
        }
        if (pl != null && pl.isOnline()) restore(pl, p);
        else services.index().restoreLater(p.id(), p.snapshot());
        services.observers().forEach(o -> o.onPlayerLeft(this, p.id(), toLobby));
        if (phase.lobby() && pl != null) {
            messages().broadcast(online(), "join.left", "player", p.name(),
                    "players", String.valueOf(match.getPlayers().size()), "max", String.valueOf(match.getSettings().maxPlayers()));
        }
        refreshBoards();
    }

    private void restore(Player pl, BrParticipant p) {
        try {
            p.snapshot().restore(pl);
        } catch (RuntimeException e) {
            services.plugin().getLogger().log(Level.WARNING, "Falha ao restaurar " + p.name(), e);
            PlayerSnapshot.reset(pl);
            pl.teleport(Bukkit.getWorlds().getFirst().getSpawnLocation());
        }
    }

    // ------------------------------------------------------------------ eventos do Laboon-Game

    void onLaboonState(GameState from, GameState to) {
        switch (to) {
            case STARTING -> {
                phase = BrPhase.STARTING;
                countdown = mode.countdown();
                refreshBoards();
            }
            case WAITING -> {
                if (from == GameState.STARTING) {
                    phase = BrPhase.WAITING;
                    messages().broadcast(online(), "countdown.cancelled", "min", String.valueOf(match.getSettings().minPlayers()));
                    refreshBoards();
                }
            }
            case RUNNING -> startCages();
            case ENDING -> onEnding();
            case ENDED -> {
                // o BrGameManager descarta a sala (dispose) e o RoomManager apaga o mundo
            }
        }
    }

    void onCountdownTick(int seconds) {
        countdown = seconds;
        Set<Integer> announce = new HashSet<>();
        for (String s : messages().list("countdown.announce")) {
            try {
                announce.add(Integer.parseInt(s.trim()));
            } catch (NumberFormatException ignored) {
                // valor inválido no messages.yml
            }
        }
        if (announce.contains(seconds)) {
            for (Player p : online()) {
                messages().send(p, "countdown.tick", "seconds", String.valueOf(seconds));
                if (seconds <= 5) {
                    messages().title(p, "titles.countdown", 0, 25, 5, "seconds", String.valueOf(seconds));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1f);
                }
            }
        }
        refreshBoards();
    }

    // ------------------------------------------------------------------ jaulas em volta da Cornucópia

    private void startCages() {
        phase = BrPhase.CAGES;
        World world = world();
        long seed = config.loot().seed() != 0 ? config.loot().seed() ^ roomId.hashCode() : ThreadLocalRandom.current().nextLong();
        chests = new ChestService(world, map, mode.id(), mode.lootTable(), services.loot().get(), services.items().get(),
                seed, services.plugin().getLogger());
        int filled = chests.fill(LootPhase.INITIAL, config.loot().refillPolicy());
        services.plugin().getLogger().info("[Sala " + roomId + "] " + world.getName() + "/" + mode.id() + ": " + filled
                + " baús abastecidos (semente do loot " + seed + ")");
        for (BrParticipant p : participants.values()) {
            Player pl = Bukkit.getPlayer(p.id());
            Optional<SpawnPoint> spawn = match.getSpawn(p.id());
            if (pl == null || spawn.isEmpty()) continue;
            p.island(BrMap.islandOf(spawn.get()));
            match.findTeam(p.id()).ifPresent(t -> p.team(t.getColor()));
            Location at = new Location(world, spawn.get().x(), spawn.get().y(), spawn.get().z(), spawn.get().yaw(), 0);
            PlayerSnapshot.reset(pl);
            pl.setGameMode(GameMode.SURVIVAL);
            pl.teleport(cages.build(p.id(), at, cageColor(p), GearCosmetics.cage(pl, cages.defaultModel())));
        }
        refreshTeams();
        removeWaitingIsland();
        messages().broadcast(online(), "cages.closed", "seconds", String.valueOf(mode.cageSeconds()));
        if (mode.cageSeconds() <= 0) {
            openCages();
        } else {
            countdown = mode.cageSeconds();
            match.getTimers().countdown(CAGE_TIMER, mode.cageSeconds())
                    .onTick(this::cageTick)
                    .onComplete(this::openWhenLoaded)
                    .start();
        }
        refreshBoards();
    }

    /** Cor das gemas da jaula: a da dupla; solo (ou sem cor por dupla) usa a do config. */
    private org.bukkit.Color cageColor(BrParticipant p) {
        if (!config.cages().teamColored() || !mode.teams() || p.team() == null) return config.cages().color();
        return switch (p.team()) {
            case RED -> org.bukkit.Color.fromRGB(0xEF4444);
            case BLUE -> org.bukkit.Color.fromRGB(0x3B82F6);
            case GREEN -> org.bukkit.Color.fromRGB(0x16A34A);
            case YELLOW -> org.bukkit.Color.fromRGB(0xFACC15);
            case AQUA -> org.bukkit.Color.fromRGB(0x22D3EE);
            case WHITE -> org.bukkit.Color.fromRGB(0xF8FAFC);
            case PINK -> org.bukkit.Color.fromRGB(0xF472B6);
            case GRAY -> org.bukkit.Color.fromRGB(0x9CA3AF);
            case ORANGE -> org.bukkit.Color.fromRGB(0xF97316);
            case PURPLE -> org.bukkit.Color.fromRGB(0xA855F7);
            case LIME -> org.bukkit.Color.fromRGB(0x84CC16);
            case BLACK -> org.bukkit.Color.fromRGB(0x374151);
        };
    }

    private void cageTick(int seconds) {
        if (phase != BrPhase.CAGES) return;
        countdown = seconds;
        for (Player p : online()) {
            messages().title(p, "titles.cages", 0, 25, 0, "seconds", String.valueOf(seconds));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1f);
        }
        refreshBoards();
    }

    /**
     * Fim da contagem das jaulas: abre quando o mapa em volta de todos já chegou ao jogo de cada um (os chunks até a
     * distância de visão, no máximo {@value #CHUNK_WAIT_RADIUS}). Quem ainda está carregando vê "carregando o mapa";
     * depois de {@value #CHUNK_WAIT_MAX_SECONDS}s abre de qualquer jeito.
     */
    private void openWhenLoaded() {
        if (phase != BrPhase.CAGES) return;
        if (waitingForChunks().isEmpty()) {
            openCages();
            return;
        }
        match.getTimers().countdown(CAGE_CHUNKS_TIMER, CHUNK_WAIT_MAX_SECONDS)
                .onTick(left -> {
                    if (phase != BrPhase.CAGES) return;
                    List<Player> loading = waitingForChunks();
                    if (loading.isEmpty()) {
                        match.getTimers().cancel(CAGE_CHUNKS_TIMER);
                        openCages();
                        return;
                    }
                    for (Player p : online()) {
                        messages().title(p, loading.contains(p) ? "titles.loading" : "titles.loading-others", 0, 25, 0);
                    }
                })
                .onComplete(() -> {
                    if (phase != BrPhase.CAGES) return;
                    services.plugin().getLogger().info("[Sala " + roomId + "] jaulas abertas sem esperar o mapa de: "
                            + waitingForChunks().stream().map(Player::getName).toList());
                    openCages();
                })
                .start();
    }

    /** Jogadores nas jaulas que ainda não receberam os chunks em volta (lista vazia: todos prontos). */
    private List<Player> waitingForChunks() {
        List<Player> out = new ArrayList<>();
        for (Player p : alivePlayers()) if (!chunksArrived(p)) out.add(p);
        return out;
    }

    /** Os chunks em volta do jogador, até a distância de visão dele (máx. {@value #CHUNK_WAIT_RADIUS}), já foram enviados. */
    static boolean chunksArrived(Player p) {
        try {
            int view = p.getViewDistance();
            int client = p.getClientViewDistance();
            int radius = Math.min(CHUNK_WAIT_RADIUS, client > 0 ? Math.min(view, client) : view) - 1;
            if (radius < 1) return true;
            int cx = p.getLocation().getBlockX() >> 4, cz = p.getLocation().getBlockZ() >> 4;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dz * dz > radius * radius) continue;
                    if (!p.isChunkSent(org.bukkit.Chunk.getChunkKey(cx + dx, cz + dz))) return false;
                }
            }
            return true;
        } catch (RuntimeException | LinkageError e) {
            return true; // servidor sem essa informação (ex.: testes): não espera
        }
    }

    /** As jaulas abrem todas juntas: começa o banho de sangue (PvP), a borda aparece e o relógio corre. */
    void openCages() {
        if (phase != BrPhase.CAGES || match.getState() != GameState.RUNNING) return;
        cages.removeAll();
        phase = BrPhase.BLOODBATH;
        elapsed = 0;
        setupBorder();
        for (Player pl : alivePlayers()) {
            SpecialItems.discover(pl);
            if (isEmpty(pl.getInventory().getHelmet())) pl.getInventory().setHelmet(SpecialItems.helmet(messages()));
            if (testKit.remove(pl.getUniqueId())) giveTestKit(pl);
            messages().title(pl, "titles.start", 5, 40, 10);
            pl.playSound(pl.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.4f);
        }
        for (Player pl : online()) minimap(m -> m.show(pl, this));
        messages().broadcast(online(), "cages.opened",
                "time", Text.clock(mode.timeline().secondOf(TimelineEvent.PVP_OFF).orElse(0)));
        match.getTimers().interval(CLOCK_TIMER, Duration.ofSeconds(1)).onTick(n -> tick()).start();
        refreshBoards();
    }

    /** Partida de teste: este jogador ganha todos os itens especiais quando as jaulas abrirem. */
    public void giveTestKitOnStart(UUID id) {
        testKit.add(id);
    }

    /** Todos os lendários, a bússola rastreadora, o livro de receitas e flechas para o arco (o elmo todos já têm). */
    private void giveTestKit(Player pl) {
        List<ItemStack> items = new ArrayList<>();
        for (Legendary l : Legendary.values()) items.add(SpecialItems.legendary(l));
        items.add(SpecialItems.playerCompass(messages()));
        items.add(SpecialItems.recipeBook(messages()));
        items.add(new ItemStack(Material.ARROW, 64));
        pl.getInventory().addItem(items.toArray(ItemStack[]::new)).values()
                .forEach(left -> pl.getWorld().dropItemNaturally(pl.getLocation(), left));
        pl.sendMessage(Text.parse("<gold>Partida de teste: <yellow>você recebeu todos os itens especiais."));
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir();
    }

    /** Minimapa do Laboon, se houver (um Laboon antigo sem a API não derruba a partida). */
    private static void minimap(java.util.function.Consumer<br.com.laboon.battleroyale.hud.BrMinimap> action) {
        try {
            br.com.laboon.battleroyale.hud.BrMinimap.get().ifPresent(action);
        } catch (LinkageError ignored) {
            // sem minimapa
        }
    }

    private void setupBorder() {
        World w = world();
        if (w == null) return;
        BorderSettings b = mode.border();
        border.set(map.center().x(), map.center().z(), map.borderRadius(), b.damage(), b.buffer());
    }

    // ------------------------------------------------------------------ relógio e fases

    /** Um segundo de partida: avisos, fases, deathmatch, fim por tempo, barra e placar (uma tarefa por sala). */
    void tick() {
        if (!phase.clockRunning() || match.getState() != GameState.RUNNING) return;
        elapsed++;
        for (Timeline.Action action : mode.timeline().due(elapsed)) {
            if (skipped(action.event())) continue;
            switch (action) {
                case Timeline.Warning w -> messages().broadcast(online(), "events." + w.event().key() + ".warning",
                        "seconds", String.valueOf(w.secondsLeft()), "time", Text.clock(w.secondsLeft()));
                case Timeline.Trigger t -> trigger(t.event());
            }
            if (match.getState() != GameState.RUNNING) return;
        }
        borderStages();
        earlyDeathmatch();
        if (deathmatchAt >= 0 && elapsed >= deathmatchAt && !inDeathmatch()) startDeathmatch();
        if (deathmatchEndsAt >= 0 && elapsed >= deathmatchEndsAt && phase == BrPhase.DEATHMATCH) {
            endByTime();
            return;
        }
        refreshBar();
        refreshBoards();
    }

    /** Depois que o deathmatch começa, os eventos de antes dele (e o fim do horário normal) não valem mais. */
    /** Próximo evento da linha do tempo que ainda vale (os do fim são pulados quando o deathmatch já foi marcado). */
    private Optional<Timeline.Next> nextUnskipped() {
        int cursor = elapsed;
        Optional<Timeline.Next> next = mode.timeline().next(cursor);
        while (next.isPresent() && skipped(next.get().event())) {
            cursor += next.get().secondsLeft();
            next = mode.timeline().next(cursor);
        }
        int base = cursor;
        return next.map(n -> new Timeline.Next(n.event(), base + n.secondsLeft() - elapsed));
    }

    private boolean skipped(TimelineEvent event) {
        if (!inDeathmatch() && deathmatchAt < 0) return false;
        return event == TimelineEvent.BORDER || event == TimelineEvent.DEATHMATCH || event == TimelineEvent.END
                || event == TimelineEvent.PVP_OFF;
    }

    void trigger(TimelineEvent event) {
        switch (event) {
            case PVP_OFF -> pvpOff();
            case PVP_ON -> pvpOn();
            case REFILL -> refill();
            case BORDER -> startBorder();
            case DEATHMATCH -> {
                if (!inDeathmatch()) startDeathmatch();
            }
            case END -> endByTime();
        }
    }

    private void announce(String key, Sound sound, float pitch, String... placeholders) {
        for (Player p : online()) {
            messages().send(p, "events." + key + ".now", placeholders);
            messages().title(p, "titles." + key, 5, 40, 10, placeholders);
            p.playSound(p.getLocation(), sound, 1f, pitch);
        }
    }

    private void pvpOff() {
        if (phase != BrPhase.BLOODBATH) return;
        phase = BrPhase.MINING;
        int back = mode.timeline().secondOf(TimelineEvent.PVP_ON).orElse(elapsed) - elapsed;
        announce("pvp-off", Sound.BLOCK_BEACON_DEACTIVATE, 1f, "time", Text.clock(Math.max(0, back)));
    }

    private void pvpOn() {
        if (phase != BrPhase.BLOODBATH && phase != BrPhase.MINING) return;
        phase = BrPhase.BATTLE;
        announce("pvp-on", Sound.ENTITY_WITHER_SPAWN, 1.2f);
    }

    private void refill() {
        if (chests == null) return;
        int n = chests.fill(LootPhase.REFILL, config.loot().refillPolicy());
        refills++;
        announce("refill", Sound.BLOCK_CHEST_OPEN, 1f, "chests", String.valueOf(n));
    }

    private void startBorder() {
        if (phase == BrPhase.BORDER || inDeathmatch()) return;
        phase = BrPhase.BORDER;
        BorderSettings b = mode.border();
        World w = world();
        border.shrinkStaged(b.finalRadius(), b.shrinkSeconds(), b.stages(), b.pauseSeconds());
        borderStageSeen = 1;
        borderPauseSeen = false;
        announce("border", Sound.BLOCK_END_PORTAL_SPAWN, 1.4f, "radius", String.valueOf((int) Math.round(border.targetRadius())),
                "time", Text.clock(border.secondsToChange()), "stage", "1", "stages", String.valueOf(border.stages()),
                "final", String.valueOf((int) b.finalRadius()));
    }

    /** Borda em etapas: avisa quando ela para, 10 s antes de voltar a fechar e quando volta. */
    private void borderStages() {
        if (phase != BrPhase.BORDER || border.stages() <= 1) return;
        boolean paused = border.paused();
        int stage = border.stage();
        String[] values = {"stage", String.valueOf(stage), "stages", String.valueOf(border.stages()),
                "radius", String.valueOf((int) Math.round(border.targetRadius())), "time", Text.clock(border.secondsToChange())};
        if (paused && !borderPauseSeen) {
            borderPauseSeen = true;
            for (Player p : online()) {
                messages().send(p, "border-stages.pause", values);
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.8f, 1.2f);
            }
        } else if (paused && border.secondsToChange() == 10) {
            messages().broadcast(online(), "border-stages.soon", values);
        } else if (!paused && border.shrinking() && stage > borderStageSeen) {
            borderStageSeen = stage;
            borderPauseSeen = false;
            for (Player p : online()) {
                messages().send(p, "border-stages.moving", values);
                messages().title(p, "titles.border-stage", 5, 40, 10, values);
                p.playSound(p.getLocation(), Sound.BLOCK_END_PORTAL_SPAWN, 0.7f, 1.6f);
            }
        }
    }

    /** Com o PvP liberado e poucos lados vivos, o deathmatch é antecipado (com aviso). */
    private void earlyDeathmatch() {
        DeathmatchSettings dm = mode.deathmatch();
        if (dm.players() <= 0 || deathmatchAt >= 0 || inDeathmatch()) return;
        if (phase != BrPhase.BATTLE && phase != BrPhase.BORDER) return;
        int sides = sidesAlive();
        if (sides < 2 || sides > dm.players()) return;
        deathmatchAt = elapsed + dm.warning();
        messages().broadcast(online(), "deathmatch.early", "alive", String.valueOf(sides),
                "seconds", String.valueOf(dm.warning()), "time", Text.clock(dm.warning()));
        for (Player p : online()) p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.8f);
    }

    /** Leva os sobreviventes para a arena, presos nas jaulas por alguns segundos. */
    private void startDeathmatch() {
        if (inDeathmatch() || match.getState() != GameState.RUNNING) return;
        World w = world();
        if (w == null) return;
        DeathmatchSettings dm = mode.deathmatch();
        phase = BrPhase.DEATHMATCH_CAGES;
        deathmatchAt = elapsed;
        Coordinate c = map.deathmatchCenter();
        border.set(c.x(), c.z(), map.deathmatchRadius() + 1, mode.border().damage(), mode.border().buffer());
        List<Coordinate> spots = map.deathmatchSpawns();
        // duplas lado a lado: ordena por time antes de distribuir as posições
        List<BrParticipant> alive = participants.values().stream()
                .filter(p -> p.laboon().getState() == PlayerState.PLAYING || p.laboon().getState() == PlayerState.DISCONNECTED)
                .sorted(Comparator.comparing((BrParticipant p) -> p.team() == null ? 99 : p.team().ordinal()))
                .toList();
        int step = Math.max(1, spots.size() / Math.max(1, alive.size()));
        int i = 0;
        for (BrParticipant p : alive) {
            p.deathmatch(true);
            Player pl = Bukkit.getPlayer(p.id());
            Coordinate spot = spots.get((i++ * step) % spots.size());
            if (pl == null) continue;
            Location at = new Location(w, spot.x(), spot.y(), spot.z(), spot.yaw(), 0);
            pl.setFallDistance(0);
            pl.teleport(cages.build(p.id(), at, config.cages().deathmatchColor(), GearCosmetics.cage(pl, cages.defaultModel())));
        }
        for (Player p : online()) {
            if (alive.stream().noneMatch(a -> a.id().equals(p.getUniqueId())) || BrSpectators.isSpectator(p)) {
                p.teleport(spectatorLocation());
            }
            messages().title(p, "titles.deathmatch-cages", 5, 40, 10, "seconds", String.valueOf(dm.freezeSeconds()));
            p.playSound(p.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, 1f, 1f);
        }
        messages().broadcast(online(), "deathmatch.teleport", "alive", String.valueOf(alive.size()),
                "seconds", String.valueOf(dm.freezeSeconds()));
        if (dm.freezeSeconds() <= 0) {
            fight();
        } else {
            countdown = dm.freezeSeconds();
            match.getTimers().countdown(DEATHMATCH_TIMER, dm.freezeSeconds()).onTick(s -> {
                countdown = s;
                if (s <= 5) for (Player p : online()) {
                    messages().title(p, "titles.countdown", 0, 25, 5, "seconds", String.valueOf(s));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1f);
                }
            }).onComplete(this::fight).start();
        }
        refreshBoards();
    }

    private void fight() {
        if (phase != BrPhase.DEATHMATCH_CAGES || match.getState() != GameState.RUNNING) return;
        cages.removeAll();
        phase = BrPhase.DEATHMATCH;
        DeathmatchSettings dm = mode.deathmatch();
        deathmatchEndsAt = elapsed + dm.duration();
        World w = world();
        border.shrink(dm.finalRadius(), dm.shrinkSeconds());
        announce("deathmatch", Sound.ENTITY_ENDER_DRAGON_GROWL, 0.8f, "time", Text.clock(dm.duration()));
    }

    /** Fim por tempo: sobreviventes, depois eliminações, depois vida; empate se persistir. */
    void endByTime() {
        if (match.getState() != GameState.RUNNING) return;
        messages().broadcast(online(), "events.end.now");
        Map<String, List<BrParticipant>> sides = new LinkedHashMap<>();
        for (BrParticipant p : participants.values()) {
            String side = match.isTeamGame() ? match.findTeam(p.id()).map(t -> t.getColor().name()).orElse(p.id().toString())
                    : p.id().toString();
            sides.computeIfAbsent(side, k -> new ArrayList<>()).add(p);
        }
        List<VictoryResolver.Contender> contenders = new ArrayList<>();
        sides.forEach((side, members) -> {
            int alive = 0, kills = 0;
            double health = 0;
            for (BrParticipant m : members) {
                kills += m.kills();
                if (m.laboon().getState() == PlayerState.PLAYING || m.laboon().getState() == PlayerState.DISCONNECTED) {
                    alive++;
                    Player pl = Bukkit.getPlayer(m.id());
                    if (pl != null) health += pl.getHealth();
                }
            }
            contenders.add(new VictoryResolver.Contender(side, alive, kills, health));
        });
        Optional<VictoryResolver.Contender> winner = VictoryResolver.resolve(contenders);
        MatchResult result;
        if (winner.isEmpty()) {
            result = MatchResult.draw(match.getEliminatedPlayers());
        } else if (match.isTeamGame()) {
            String color = winner.get().id();
            result = match.getTeams().stream().filter(t -> t.getColor().name().equals(color)).findFirst()
                    .map(t -> MatchResult.forTeam(t, match.getEliminatedPlayers()))
                    .orElse(MatchResult.draw(match.getEliminatedPlayers()));
        } else {
            UUID id = UUID.fromString(winner.get().id());
            result = MatchResult.forPlayers(match.findPlayer(id).stream().toList(), match.getEliminatedPlayers());
        }
        match.end(result);
    }

    // ------------------------------------------------------------------ mortes

    void onDeath(GameDeathEvent event) {
        DeathContext c = event.context();
        BrParticipant victim = participants.get(c.victim().getUniqueId());
        if (victim == null) return;
        Gliders.get().ifPresent(ps -> ps.remove(victim.id(), false)); // morreu ainda no ar
        BrParticipant killer = c.killer() == null || c.killer().getUniqueId().equals(victim.id()) ? null
                : participants.get(c.killer().getUniqueId());
        if (event.outcome() == DeathOutcome.RESPAWN) {
            // no banho de sangue quem cai volta de glider: não morreu de verdade, então não vale abate
            onRespawnDeath(victim, killer, c);
            return;
        }
        if (killer != null) {
            killer.addKill();
            Player kp = Bukkit.getPlayer(killer.id());
            if (kp != null) kp.playSound(kp.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
        }
        victim.died(elapsed);
        String cause = switch (c.cause()) {
            case VOID -> "void";
            case DISCONNECT -> "disconnect";
            case PLAYER_KILL, PROJECTILE -> "killed";
            case FALL -> "fall";
            case LAVA, FIRE -> "fire";
            default -> "generic";
        };
        String key = "death." + cause + (killer != null && !cause.equals("killed") ? "-killed" : "");
        int alive = (int) participants.values().stream().filter(p -> p.laboon().isAlive() && !p.id().equals(victim.id())).count();
        messages().broadcast(online(), key, "victim", victim.name(), "killer", killer == null ? "" : killer.name(),
                "alive", String.valueOf(alive));
        // o "canhão" dos Hunger Games: todos ouvem quando alguém cai
        for (Player p : online()) p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 0.6f);
        Player vp = Bukkit.getPlayer(victim.id());
        if (vp != null && vp.isOnline()) {
            Location at = vp.getLocation();
            dropInventory(vp, at, c);
            PlayerSnapshot.reset(vp);
            if (c.cause() != DeathCause.DISCONNECT) {
                if (at.getY() <= voidY() + 2 || c.cause() == DeathCause.VOID) vp.teleport(spectatorLocation());
                BrSpectators.enter(vp, this);
                messages().title(vp, "titles.death", 5, 40, 10, "killer", killer == null ? "" : killer.name(),
                        "place", String.valueOf(alive + 1));
                if (!BrSpectators.hasKit()) messages().send(vp, "spectator.info");
            }
        }
        refreshBoards();
    }

    /** Os itens de quem morreu ficam no chão (menos os itens do lobby e o kit de quem renasce). */
    private void dropInventory(Player vp, Location at, DeathContext c) {
        if (!config.combat().dropItemsOnDeath() || c.cause() == DeathCause.VOID || at.getY() <= voidY()) return;
        for (ItemStack item : vp.getInventory().getContents()) {
            if (item == null || item.getType().isAir() || LobbyItems.actionOf(item).isPresent()) continue;
            if (SpecialItems.keptOnDeath(item)) continue;
            vp.getWorld().dropItemNaturally(at, item.clone());
        }
        int xp = Math.min(vp.getTotalExperience(), 100);
        if (xp > 0) vp.getWorld().spawn(at, org.bukkit.entity.ExperienceOrb.class, orb -> orb.setExperience(xp));
    }

    // ------------------------------------------------------------------ renascer de glider (1º PvP)

    /**
     * Quem morre no banho de sangue (do abrir das jaulas até o PvP desligar) volta ao jogo caindo de glider,
     * sem os itens: só a bússola de minérios e o livro de receitas dos lendários. Nessa fase ninguém morre de
     * verdade: não vale abate e ninguém vence por ela. {@code respawn.max} limita as voltas ({@code 0} = sem limite,
     * o padrão). Quem saiu do servidor não volta.
     */
    public boolean canRespawn(UUID id) {
        BrConfig.Respawn r = config.respawn();
        if (r == null || !r.enabled() || phase != BrPhase.BLOODBATH || disposed) return false;
        BrParticipant p = participants.get(id);
        if (p == null) return false;
        Player pl = Bukkit.getPlayer(id);
        if (pl == null || !pl.isOnline()) return false;
        return r.max() <= 0 || p.respawns() < r.max();
    }

    private void onRespawnDeath(BrParticipant victim, BrParticipant killer, DeathContext c) {
        victim.respawned();
        messages().broadcast(online(), killer == null ? "respawn.broadcast" : "respawn.broadcast-killed",
                "victim", victim.name(), "killer", killer == null ? "" : killer.name());
        Player vp = Bukkit.getPlayer(victim.id());
        if (vp == null || !vp.isOnline()) return;
        dropInventory(vp, vp.getLocation(), c);
        PlayerSnapshot.reset(vp);
        vp.playSound(vp.getLocation(), Sound.ENTITY_PLAYER_HURT, 1f, 0.7f);
        messages().title(vp, "respawn.screen", 0, 40, 10, "killer", killer == null ? "" : killer.name());
    }

    /** O Laboon-Game devolveu o jogador à partida (estado "jogando"): cai do céu com o glideras. */
    void onRespawn(UUID id) {
        BrParticipant p = participants.get(id);
        Player pl = Bukkit.getPlayer(id);
        World w = world();
        if (p == null || pl == null || !pl.isOnline() || w == null || disposed) return;
        pl.teleport(airDrop(w));
        pl.setGameMode(org.bukkit.GameMode.SURVIVAL);
        pl.setFallDistance(0);
        pl.getInventory().clear();
        pl.getInventory().setItem(0, SpecialItems.playerCompass(messages()));
        pl.getInventory().setItem(1, SpecialItems.recipeBook(messages()));
        pl.getInventory().setHelmet(SpecialItems.helmet(messages()));
        SpecialItems.discover(pl);
        Color color = mode.teams() && p.team() != null ? cageColor(p) : null;
        net.kyori.adventure.key.Key glider = GearCosmetics.glider(pl, net.kyori.adventure.key.Key.key(config.respawn().model()));
        Gliders.get().ifPresent(ps -> ps.deploy(pl, glider, color));
        messages().send(pl, "respawn.info");
        refreshBoards();
    }

    /** Ponto no céu dentro da borda, longe do centro (a Cornucópia) e acima do terreno. */
    private Location airDrop(World w) {
        var c = map.center();
        double radius = Math.max(16, Math.min(border.active() ? border.radius() : map.borderRadius(), map.borderRadius()) - 8);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double angle = r.nextDouble(Math.PI * 2);
        double dist = radius * r.nextDouble(0.2, 0.75);
        int x = (int) Math.floor(c.x() + Math.cos(angle) * dist);
        int z = (int) Math.floor(c.z() + Math.sin(angle) * dist);
        int ground;
        try {
            ground = w.getHighestBlockYAt(x, z);
        } catch (RuntimeException e) {
            ground = (int) c.y();
        }
        int y = Math.min(ground + config.respawn().height(), w.getMaxHeight() - 8);
        float yaw = (float) Math.toDegrees(Math.atan2(-(c.x() - x), c.z() - z));
        return new Location(w, x + 0.5, y, z + 0.5, yaw, 10);
    }

    /** Um baú do mapa foi aberto por um jogador vivo (estatística). */
    public void openedChest(UUID player) {
        participant(player).filter(p -> p.laboon().getState() == PlayerState.PLAYING).ifPresent(BrParticipant::openedChest);
    }

    // ------------------------------------------------------------------ fim

    private void onEnding() {
        phase = BrPhase.ENDING;
        match.getTimers().cancel(CLOCK_TIMER);
        match.getTimers().cancel(DEATHMATCH_TIMER);
        match.getTimers().cancel(CAGE_TIMER);
        match.getTimers().cancel(CAGE_CHUNKS_TIMER);
        cages.removeAll();
        World w = world();
        border.freeze();
        MatchResult result = match.getResult().orElse(MatchResult.draw(match.getEliminatedPlayers()));
        boolean draw = result.isDraw();
        List<BrParticipant> winners = participants.values().stream().filter(p -> result.isWinner(p.id())).toList();
        String winnerText = draw ? messages().raw("results.draw-name")
                : String.join(" & ", winners.stream().map(BrParticipant::name).toList());
        int winnerKills = winners.stream().mapToInt(BrParticipant::kills).sum();
        List<BrParticipant> top = participants.values().stream().sorted(Comparator.comparingInt(BrParticipant::kills).reversed())
                .limit(3).toList();
        for (Player p : online()) {
            boolean won = result.isWinner(p.getUniqueId());
            messages().title(p, draw ? "titles.draw" : won ? "titles.victory" : "titles.defeat", 5, 80, 20, "winner", winnerText);
            for (String line : messages().list("results.lines")) {
                p.sendMessage(Text.parse(line, "winner", winnerText, "winner_kills", String.valueOf(winnerKills),
                        "mode", mode.displayName(), "time", Text.clock(elapsed),
                        "first", top.size() > 0 ? top.get(0).name() + " (" + top.get(0).kills() + ")" : "-",
                        "second", top.size() > 1 ? top.get(1).name() + " (" + top.get(1).kills() + ")" : "-",
                        "third", top.size() > 2 ? top.get(2).name() + " (" + top.get(2).kills() + ")" : "-",
                        "kills", String.valueOf(participant(p.getUniqueId()).map(BrParticipant::kills).orElse(0))));
            }
            if (won) {
                p.setInvulnerable(true);
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 0.8f);
            } else {
                BrSpectators.enter(p, this);
            }
        }
        if (!draw) celebrate(winners);
        for (BrParticipant p : participants.values()) {
            if (!p.recorded()) record(p, result.isWinner(p.id()), draw);
        }
        refreshBar();
        refreshBoards();
    }

    /** Mensagem especial e fogos em volta de quem venceu. */
    private void celebrate(List<BrParticipant> winners) {
        String names = String.join(" & ", winners.stream().map(BrParticipant::name).toList());
        messages().broadcast(online(), "victory.broadcast", "winner", names, "time", Text.clock(elapsed),
                "kills", String.valueOf(winners.stream().mapToInt(BrParticipant::kills).sum()));
        for (BrParticipant wp : winners) {
            Player pl = Bukkit.getPlayer(wp.id());
            if (pl == null) continue;
            for (int i = 0; i < 5; i++) {
                long delay = i * 12L;
                Bukkit.getScheduler().runTaskLater(services.plugin(), () -> {
                    if (!pl.isOnline() || disposed) return;
                    Location at = pl.getLocation().add(ThreadLocalRandom.current().nextDouble(-3, 3), 1,
                            ThreadLocalRandom.current().nextDouble(-3, 3));
                    pl.getWorld().spawn(at, Firework.class, fw -> {
                        var meta = fw.getFireworkMeta();
                        meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE)
                                .withColor(Color.fromRGB(0xFFC233), Color.fromRGB(0xFF7A1A)).withFade(Color.WHITE)
                                .trail(true).flicker(true).build());
                        meta.setPower(1);
                        fw.setFireworkMeta(meta);
                    });
                }, delay);
            }
        }
    }

    private void record(BrParticipant p, boolean won, boolean draw) {
        p.recorded(true);
        long survived = p.died() ? Math.max(0, p.survivedUntil()) : elapsed;
        try {
            services.stats().record(new MatchOutcome(p.id(), p.name(), roomId, mode.id(), mode.category(), won, draw,
                    p.kills(), p.died(), survived, p.deathmatch(), p.chestsOpened()));
        } catch (RuntimeException e) {
            services.plugin().getLogger().log(Level.WARNING, "Falha ao registrar estatísticas de " + p.name(), e);
        }
    }

    /**
     * Fim da sala: devolve todos os jogadores (restaurados) e tira as jaulas. Depois disso o RoomManager do
     * Laboon-Game devolve a arena e o mundo gerado é apagado.
     */
    public void dispose() {
        if (disposed) return;
        disposed = true;
        phase = BrPhase.RESETTING;
        try {
            border.stop();
            cages.removeAll();
            removeWaitingIsland();
        } catch (RuntimeException e) {
            services.plugin().getLogger().log(Level.WARNING, "Falha ao limpar a sala " + roomId, e);
        }
        List<UUID> players = new ArrayList<>(participants.keySet());
        for (BrParticipant p : List.copyOf(participants.values())) {
            participants.remove(p.id());
            boards.remove(p.id());
            services.index().unbind(p.id(), this);
            Player pl = Bukkit.getPlayer(p.id());
            Gliders.get().ifPresent(ps -> ps.remove(p.id(), false));
            if (pl != null) {
                pl.hideBossBar(bar);
                minimap(m -> m.hide(pl));
                BrSpectators.leave(pl);
            }
            if (pl != null && pl.isOnline()) restore(pl, p);
            else services.index().restoreLater(p.id(), p.snapshot());
        }
        boards.clear();
        services.observers().forEach(o -> o.onRoomFinished(this, players));
    }

    /** Para a partida (admin/desligamento). */
    public void stop() {
        if (match.getState() != GameState.ENDED) match.stop();
    }

    /** Começa já (admin). */
    public boolean forceStart() {
        if (!phase.lobby() || match.getPlayers().isEmpty()) return false;
        match.start();
        return true;
    }

    /** Pula para o próximo evento da linha do tempo (admin, para testar as fases). */
    public Optional<TimelineEvent> skipToNext() {
        if (!phase.clockRunning()) return Optional.empty();
        if (deathmatchAt > elapsed && !inDeathmatch()) {
            elapsed = deathmatchAt - 1;
            tick();
            return Optional.of(TimelineEvent.DEATHMATCH);
        }
        Optional<Timeline.Next> next = nextUnskipped();
        if (next.isEmpty()) return Optional.empty();
        elapsed += next.get().secondsLeft() - 1;
        tick();
        return Optional.of(next.get().event());
    }

    // ------------------------------------------------------------------ barra, placar e times

    /** O que vem a seguir e quanto falta (barra do topo e placar). */
    private Optional<Timeline.Next> nextEvent() {
        if (phase == BrPhase.CAGES) {
            return Optional.of(new Timeline.Next(TimelineEvent.PVP_OFF, mode.timeline().secondOf(TimelineEvent.PVP_OFF).orElse(0)));
        }
        if (phase == BrPhase.DEATHMATCH && deathmatchEndsAt >= 0) {
            return Optional.of(new Timeline.Next(TimelineEvent.END, Math.max(0, deathmatchEndsAt - elapsed)));
        }
        if (deathmatchAt > elapsed && !inDeathmatch()) {
            return Optional.of(new Timeline.Next(TimelineEvent.DEATHMATCH, deathmatchAt - elapsed));
        }
        Optional<Timeline.Next> next = nextUnskipped();
        if (next.isPresent() && next.get().event() == TimelineEvent.REFILL
                && mode.timeline().secondOf(TimelineEvent.PVP_ON).equals(mode.timeline().secondOf(TimelineEvent.REFILL))) {
            return Optional.of(new Timeline.Next(TimelineEvent.PVP_ON, next.get().secondsLeft()));
        }
        return next;
    }

    private void refreshBar() {
        if (disposed) return;
        String key;
        String[] values;
        float progress = 1f;
        BossBar.Color color;
        switch (phase) {
            case WAITING, STARTING, RESETTING -> {
                key = "bossbar.waiting";
                color = BossBar.Color.YELLOW;
            }
            case CAGES, DEATHMATCH_CAGES -> {
                key = "bossbar.cages";
                color = BossBar.Color.WHITE;
                progress = Math.max(0f, Math.min(1f, countdown / (float) Math.max(1,
                        phase == BrPhase.CAGES ? mode.cageSeconds() : mode.deathmatch().freezeSeconds())));
            }
            case ENDING -> {
                key = "bossbar.ending";
                color = BossBar.Color.GREEN;
            }
            default -> {
                key = "bossbar.next";
                color = phase.pvp() ? BossBar.Color.RED : BossBar.Color.BLUE;
            }
        }
        if (phase == BrPhase.BORDER && border.stages() > 1 && (border.shrinking() || border.paused())) {
            boolean paused = border.paused();
            bar.name(messages().get(paused ? "bossbar.border-paused" : "bossbar.border-moving",
                    "stage", String.valueOf(border.stage()), "stages", String.valueOf(border.stages()),
                    "radius", String.valueOf((int) Math.round(border.targetRadius())),
                    "time", Text.clock(border.secondsToChange()), "alive", String.valueOf(sidesAlive())));
            bar.progress(Math.max(0f, Math.min(1f, border.segmentLeft())));
            bar.color(paused ? BossBar.Color.BLUE : BossBar.Color.RED);
            return;
        }
        Optional<Timeline.Next> next = nextEvent();
        String eventName = next.map(n -> messages().raw("events." + n.event().key() + ".name")).orElse(messages().raw("events.none"));
        String eventTime = next.map(n -> Text.clock(n.secondsLeft())).orElse("--:--");
        if (key.equals("bossbar.next") && next.isPresent()) {
            int total = segmentLength(next.get());
            progress = Math.max(0f, Math.min(1f, next.get().secondsLeft() / (float) Math.max(1, total)));
        }
        values = new String[]{"phase", messages().raw("states." + phase.name().toLowerCase(Locale.ROOT)), "event", eventName,
                "event_time", eventTime, "seconds", String.valueOf(countdown), "alive", String.valueOf(sidesAlive())};
        bar.name(messages().get(key, values));
        bar.progress(progress);
        bar.color(color);
    }

    /** Duração do trecho atual até o próximo evento (para a barra encher e esvaziar certinho). */
    private int segmentLength(Timeline.Next next) {
        int target = elapsed + next.secondsLeft();
        int start = 0;
        for (TimelineEvent e : TimelineEvent.values()) {
            int at = mode.timeline().secondOf(e).orElse(0);
            if (at > start && at < target && at <= elapsed) start = at;
        }
        if (deathmatchAt >= 0 && next.event() == TimelineEvent.DEATHMATCH) return mode.deathmatch().warning();
        if (deathmatchEndsAt >= 0 && next.event() == TimelineEvent.END) return mode.deathmatch().duration();
        return Math.max(1, target - start);
    }

    private void refreshTeams() {
        if (!mode.teams()) return;
        Map<String, BrScoreboards.TeamLabel> labels = new LinkedHashMap<>();
        for (BrParticipant p : participants.values()) {
            TeamColor t = p.team();
            if (t == null) continue;
            labels.put(p.name(), new BrScoreboards.TeamLabel(t.name().toLowerCase(Locale.ROOT), t.rgb(),
                    String.valueOf((char) ('A' + t.ordinal()))));
        }
        boards.teams(labels);
    }

    public void refreshBoards() {
        if (disposed) return;
        if (!phase.clockRunning()) refreshBar();
        ScoreboardConfig sc = services.scoreboard().get();
        ScoreboardConfig.Stage stage = switch (phase) {
            case WAITING -> ScoreboardConfig.Stage.WAITING;
            case STARTING -> ScoreboardConfig.Stage.STARTING;
            case CAGES, BLOODBATH, MINING, BATTLE, BORDER -> ScoreboardConfig.Stage.GAME;
            case DEATHMATCH_CAGES, DEATHMATCH -> ScoreboardConfig.Stage.DEATHMATCH;
            case ENDING, RESETTING -> ScoreboardConfig.Stage.ENDING;
        };
        int alive = (int) participants.values().stream().filter(p -> p.laboon().isAlive()).count();
        int teamsAlive = match.isTeamGame() ? (int) match.getTeams().stream().filter(t -> !t.isEliminated()).count() : alive;
        Optional<Timeline.Next> next = nextEvent();
        String eventName = next.map(n -> messages().raw("events." + n.event().key() + ".name")).orElse(messages().raw("events.none"));
        String eventTime = next.map(n -> Text.clock(n.secondsLeft())).orElse("--:--");
        String date = LocalDate.now().format(DateTimeFormatter.ofPattern(sc.dateFormat()));
        String state = Text.formatted(messages().raw("states." + phase.name().toLowerCase(Locale.ROOT)));
        World w = world();
        String borderSize = !border.active() ? String.valueOf(map.borderRadius()) : String.valueOf((int) Math.round(border.radius()));
        String pvp = Text.formatted(messages().raw(phase.pvp() ? "states.pvp-on" : "states.pvp-off"));
        boards.render(sc.lines().get(stage), player -> {
            Optional<BrParticipant> me = participant(player.getUniqueId());
            return new String[]{"mode", mode.displayName(),
                    "players", String.valueOf(match.getPlayers().size()), "max", String.valueOf(match.getSettings().maxPlayers()),
                    "min", String.valueOf(match.getSettings().minPlayers()),
                    "alive", String.valueOf(alive), "teams", String.valueOf(teamsAlive),
                    "kills", String.valueOf(me.map(BrParticipant::kills).orElse(0)),
                    "time", Text.clock(elapsed), "event", eventName, "event_time", eventTime,
                    "countdown", String.valueOf(countdown), "room", String.valueOf(number), "date", date,
                    "state", state, "border", borderSize, "pvp", pvp};
        });
    }

    @Override
    public String toString() {
        return "BrGame[" + roomId + ", " + map.worldName().orElse("?") + ", " + mode.id() + ", " + phase + ", "
                + participants.size() + " jogadores]";
    }
}
