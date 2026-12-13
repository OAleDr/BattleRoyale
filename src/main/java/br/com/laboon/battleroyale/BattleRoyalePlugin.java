package br.com.laboon.battleroyale;

import br.com.laboon.battleroyale.special.LegendaryListener;
import br.com.laboon.battleroyale.special.PlayerTracker;
import br.com.laboon.battleroyale.special.GearCosmetics;
import br.com.laboon.battleroyale.special.Gliders;
import br.com.laboon.battleroyale.special.RecipeBookMenu;
import br.com.laboon.battleroyale.special.SpecialItems;
import br.com.laboon.battleroyale.command.BrCommand;
import br.com.laboon.battleroyale.config.BrConfig;
import br.com.laboon.battleroyale.config.Messages;
import br.com.laboon.battleroyale.game.BrGameManager;
import br.com.laboon.battleroyale.game.BrServices;
import br.com.laboon.battleroyale.game.BrSpectators;
import br.com.laboon.battleroyale.game.BukkitGameScheduler;
import br.com.laboon.battleroyale.game.GameObserver;
import br.com.laboon.battleroyale.game.LobbyItems;
import br.com.laboon.battleroyale.hud.ScoreboardConfig;
import br.com.laboon.battleroyale.item.ItemFactory;
import br.com.laboon.battleroyale.item.ItemSpecParser;
import br.com.laboon.battleroyale.listener.BlockListener;
import br.com.laboon.battleroyale.listener.CombatListener;
import br.com.laboon.battleroyale.listener.ConnectionListener;
import br.com.laboon.battleroyale.listener.Guard;
import br.com.laboon.battleroyale.listener.InteractionListener;
import br.com.laboon.battleroyale.listener.IsolationListener;
import br.com.laboon.battleroyale.listener.MovementListener;
import br.com.laboon.battleroyale.loot.LootTables;
import br.com.laboon.battleroyale.mode.BrMode;
import br.com.laboon.battleroyale.mode.ModeLoader;
import br.com.laboon.battleroyale.room.BrRooms;
import br.com.laboon.battleroyale.room.LobbyService;
import br.com.laboon.battleroyale.stats.LaboonBridge;
import br.com.laboon.battleroyale.stats.StatsService;
import br.com.laboon.battleroyale.util.Keys;
import br.com.laboon.battleroyale.world.WorldFactory;
import br.com.laboon.bukkit.game.RoomCatalog;
import br.com.laboon.core.server.ServerRole;
import br.com.laboon.core.server.ServerType;
import br.com.laboon.core.server.catalog.CatalogGame;
import br.com.laboon.core.server.catalog.GameCatalog;
import br.com.laboon.core.server.room.RoomServices;
import br.com.laboon.game.GameContext;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;

/**
 * Laboon Battle Royale. Monta os serviços em ordem de dependência, registra listeners e o comando uma única vez e
 * desmonta tudo no desligamento (jogadores devolvidos → salas fechadas → GameManager → arquivos).
 * <p>
 * Cada sala ganha um mundo gerado na hora ({@link WorldFactory}: biomas vanilla, cavernas com minérios, ruínas,
 * Cornucópia e arena do deathmatch), apagado quando a sala fecha.
 */
public class BattleRoyalePlugin extends JavaPlugin {

    private static final String[] FILES = {"config.yml", "messages.yml", "loot.yml", "scoreboard.yml"};
    private static final String MAP_ID = "aleatorio";
    private static final String MAP_NAME = "Mapa aleatório";

    private final AtomicReference<BrConfig> config = new AtomicReference<>();
    private final AtomicReference<Messages> messages = new AtomicReference<>();
    private final AtomicReference<LootTables> loot = new AtomicReference<>();
    private final AtomicReference<ScoreboardConfig> scoreboard = new AtomicReference<>();
    private final AtomicReference<ItemFactory> items = new AtomicReference<>();
    private final AtomicReference<LobbyItems> lobbyItems = new AtomicReference<>();
    private volatile boolean joinOnConnect = true;

    private List<BrMode> modes = List.of();
    private GameContext gameContext;
    private BrGameManager games;
    private BrRooms rooms;
    private RoomCatalog catalog;
    private StatsService stats;
    private BrServices services;
    private RecipeBookMenu recipeMenu;
    private PlayerTracker tracker;
    private boolean started;

    @Override
    public void onEnable() {
        if (Bukkit.getPluginManager().getPlugin("Laboon") == null) {
            getLogger().severe("Battle Royale precisa do plugin Laboon instalado e habilitado.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        // modelo 3D da jaula: vai para a pasta que o Laboon junta no resource pack (antes de ele exportar o pack)
        try {
            var pack = new br.com.laboon.battleroyale.util.ResourcePackBootstrap(this::getResource,
                    getDataFolder().toPath(), getLogger()).copyDefaults();
            if (pack.total() > 0) getLogger().info("[ResourcePack] " + pack.total() + " arquivo(s) do resource pack copiado(s) (borda, cosméticos e lendários).");
        } catch (RuntimeException e) {
            getLogger().log(Level.WARNING, "[ResourcePack] falha ao copiar o resource pack", e);
        }
        // sem mobs naturais no lobby e na ilha de espera (os animais gerados com o mapa ficam)
        br.com.laboon.bukkit.world.NaturalMobBlocker.install(this);
        try {
            start();
            started = true;
            getLogger().info("Laboon Battle Royale " + getPluginMeta().getVersion() + " habilitado: " + modes.size()
                    + " modo(s), mapas gerados por partida.");
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Falha ao iniciar o Battle Royale; o plugin será desabilitado", e);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    private void start() {
        Keys.init(this);
        upgradeConfig();
        for (String f : FILES) if (!new File(getDataFolder(), f).exists()) saveResource(f, false);
        List<String> issues = loadConfigs();
        YamlConfiguration main = yaml("config.yml");
        modes = ModeLoader.load(main.getConfigurationSection("modes"), config.get().border(), config.get().deathmatch(), issues);
        if (modes.isEmpty()) throw new IllegalStateException("Nenhum modo habilitado em config.yml");
        issues.forEach(i -> getLogger().warning("Configuração: " + i));

        Path data = getDataFolder().toPath();
        LaboonBridge bridge = new LaboonBridge(this);
        stats = new StatsService(data.resolve("stats.yml"), getLogger(), bridge, () -> config.get().rewards());
        stats.load();
        List<GameObserver> observers = new CopyOnWriteArrayList<>();
        services = new BrServices(this, config::get, messages::get, loot::get, items::get, stats,
                scoreboard::get, lobbyItems::get, new BrServices.Index(), observers);

        gameContext = GameContext.create(new BukkitGameScheduler(this));
        games = new BrGameManager(services, gameContext);

        BrConfig.Rooms roomConfig = config.get().rooms();
        WorldFactory worlds = new WorldFactory(this, () -> config.get().world(), () -> config.get().rooms().difficulty());
        RoomServices network = network(roomConfig);
        joinOnConnect = roomConfig.joinOnConnect();
        LobbyService lobby = new LobbyService(this, () -> config.get().lobbyServer(), messages::get, network);
        rooms = new BrRooms(this, services, games, worlds, network, lobby, roomConfig, modes,
                () -> getServer().getCurrentTick() * 50L);
        IsolationListener isolation = new IsolationListener(this, services.index());
        observers.add(rooms);
        observers.add(isolation);

        Guard guard = new Guard(services);
        SpecialItems.init(this);
        SpecialItems.registerRecipes();
        Gliders.install(this);
        if (!GearCosmetics.install(this)) getLogger().info("[Cosméticos] menu de jaulas e gliders indisponível (Laboon sem as telas ou sem as texturas).");
        try {
            br.com.laboon.battleroyale.hud.BrMinimap.install(this);
            // o glider move o jogador montado: as molduras do minimapa voltam para ele a cada passo
            Gliders.afterMove(p -> br.com.laboon.battleroyale.hud.BrMinimap.get().ifPresent(m -> m.remount(p)));
        } catch (LinkageError e) {
            getLogger().info("Minimapa desligado: versão do Laboon sem minimapa.");
        }
        tracker = new PlayerTracker(services);
        tracker.start(this);
        recipeMenu = new RecipeBookMenu(messages::get, (p, l) -> LegendaryListener.craftedBy(guard, p, l));
        List<Listener> listeners = List.of(
                recipeMenu, new LegendaryListener(guard, recipeMenu, tracker),
                new ConnectionListener(this, guard, rooms, lobby, messages::get, () -> joinOnConnect),
                new CombatListener(guard), new MovementListener(guard), new BlockListener(guard, games),
                new InteractionListener(guard, p -> services.index().gameOf(p.getUniqueId()).ifPresent(g -> {
                    g.leave(p.getUniqueId(), true);
                    messages.get().send(p, "leave.left");
                })),
                isolation);
        for (Listener l : listeners) getServer().getPluginManager().registerEvents(l, this);

        PluginCommand command = getCommand("battleroyale");
        if (command == null) throw new IllegalStateException("Comando /battleroyale ausente no plugin.yml");
        BrCommand executor = new BrCommand(services, rooms, games, this::reloadAll, recipeMenu::open);
        command.setExecutor(executor);
        command.setTabCompleter(executor);

        BrSpectators.install(this, rooms); // espectador com itens (seguir, jogar novamente, lobby)
        rooms.start();

        // catálogo de jogos da rede: os lobbies mostram o Battle Royale e os modos sem configuração
        catalog = new RoomCatalog(this, ServerType.BATTLE_ROYALE,
                network == null ? null : new GameCatalog(network.redis()), network == null ? null : network.messageBus(),
                rooms.rooms().getServer(), () -> RoomCatalog.Info.load(getConfig().getConfigurationSection("catalog"), catalogDefaults()),
                this::catalogSnapshot, () -> network != null && joinOnConnect);
        catalog.start();
    }

    private static RoomCatalog.Info catalogDefaults() {
        return new RoomCatalog.Info(true, "Battle Royale", "<gold>", "GOLDEN_SWORD",
                List.of("Saia da jaula, saqueie a Cornucópia,", "minere e seja o último de pé."), "battle_royale", Map.of());
    }

    /** O Battle Royale como os lobbies o veem (thread principal; só dados em memória). Mapa sempre aleatório. */
    private CatalogGame catalogSnapshot() {
        RoomCatalog.Info info = RoomCatalog.Info.load(getConfig().getConfigurationSection("catalog"), catalogDefaults());
        List<RoomCatalog.ModeSpec> specs = new ArrayList<>();
        Map<String, List<String>> byMode = new LinkedHashMap<>();
        Map<String, String> mapNames = new HashMap<>();
        for (BrMode mode : rooms.modes()) {
            specs.add(new RoomCatalog.ModeSpec(mode.id(), mode.teamSize(), mode.minPlayers(), mode.maxPlayers(),
                    mode.displayName()));
            byMode.put(mode.id(), List.of(MAP_ID));
        }
        mapNames.put(MAP_ID, MAP_NAME);
        return RoomCatalog.build(ServerType.BATTLE_ROYALE, info, specs, byMode, mapNames);
    }

    private RoomServices network(BrConfig.Rooms rooms) {
        RoomServices network = Bukkit.getServicesManager().load(RoomServices.class);
        if (network == null) {
            if (rooms.standalone()) return null;
            throw new IllegalStateException("RoomServices do Laboon ausente (Laboon sem Redis). Sem rede, use rooms.standalone: true.");
        }
        if (network.serverType() != ServerType.BATTLE_ROYALE || network.serverRole() != ServerRole.GAME) {
            getLogger().warning("Laboon com server.type " + network.serverType() + " / server.role " + network.serverRole()
                    + ": para o proxy mandar jogadores de Battle Royale use server.type: BATTLE_ROYALE e server.role: GAME.");
        }
        return network;
    }

    /** Lê config, mensagens, loot e placar. Os modos só mudam reiniciando. */
    private List<String> loadConfigs() {
        List<String> issues = new ArrayList<>();
        BrConfig cfg = BrConfig.load(yaml("config.yml"), issues);
        config.set(cfg);
        messages.set(new Messages(yaml("messages.yml")));
        ItemSpecParser parser = new ItemSpecParser(name -> Material.matchMaterial(name) != null, cfg.balance());
        loot.set(LootTables.load(yaml("loot.yml"), parser, issues));
        scoreboard.set(ScoreboardConfig.load(yaml("scoreboard.yml"), issues));
        items.set(new ItemFactory(getLogger(), Map.of()));
        lobbyItems.set(new LobbyItems(yaml("config.yml").getConfigurationSection("lobby-items")));
        return issues;
    }

    /** Versão atual do config.yml embutido ({@code config-version}). */
    static final int CONFIG_VERSION = 6;

    /**
     * config.yml de uma versão antiga (sem {@code config-version} ou menor que {@link #CONFIG_VERSION}): vai para
     * config.yml.old e o novo é escrito (v2: mapa de 1000 blocos a partir do 0,0; v3: renascer só uma vez; v4: terreno do Terra;
     * v5: ninguém morre de verdade no banho de sangue e minimapa maior; v6: jaulas de 15 s e minimapa desligado).
     */
    private void upgradeConfig() {
        File file = new File(getDataFolder(), "config.yml");
        if (!file.exists()) return;
        int version = YamlConfiguration.loadConfiguration(file).getInt("config-version", 1);
        if (version >= CONFIG_VERSION) return;
        File old = new File(getDataFolder(), "config.yml.old");
        try {
            java.nio.file.Files.move(file.toPath(), old.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            saveResource("config.yml", false);
            getLogger().warning("config.yml da versão " + version + " trocado pelo novo (versão " + CONFIG_VERSION
                    + "); o antigo ficou em config.yml.old");
        } catch (java.io.IOException e) {
            getLogger().log(java.util.logging.Level.WARNING, "Não foi possível atualizar o config.yml", e);
        }
    }

    private YamlConfiguration yaml(String file) {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(getDataFolder(), file));
        try (var in = getResource(file)) {
            if (in != null) {
                y.setDefaults(YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)));
            }
        } catch (java.io.IOException ignored) {
            // sem padrões embutidos
        }
        return y;
    }

    /** /br reload: configurações novas valem para as próximas salas. */
    public synchronized List<String> reloadAll() {
        List<String> issues = loadConfigs();
        joinOnConnect = config.get().rooms().joinOnConnect();
        return issues;
    }

    @Override
    public void onDisable() {
        if (!started) return;
        started = false;
        if (catalog != null) catalog.close();
        try {
            if (games != null) games.disposeAll();
            if (rooms != null) rooms.close();
            if (games != null) games.close();
        } catch (RuntimeException e) {
            getLogger().log(Level.SEVERE, "Erro ao encerrar as salas", e);
        }
        if (tracker != null) tracker.stop();
        Gliders.get().ifPresent(Gliders::removeAll);
        GearCosmetics.uninstall();
        try {
            br.com.laboon.battleroyale.hud.BrMinimap.uninstall();
        } catch (LinkageError ignored) {
            // nunca ligou
        }
        SpecialItems.unregisterRecipes();
        if (stats != null) stats.close();
        if (gameContext != null) gameContext.close();
    }

    // ------------------------------------------------------------------ acesso (integrações e testes)

    public BrServices services() { return services; }
    public BrRooms rooms() { return rooms; }
    public BrGameManager games() { return games; }
    public List<BrMode> modes() { return modes; }
}
