package br.com.laboon.battleroyale.command;

import br.com.laboon.battleroyale.config.Messages;
import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrGameManager;
import br.com.laboon.battleroyale.game.BrServices;
import br.com.laboon.battleroyale.mode.BrMode;
import br.com.laboon.battleroyale.mode.TimelineEvent;
import br.com.laboon.battleroyale.room.BrRooms;
import br.com.laboon.battleroyale.stats.StatsService;
import br.com.laboon.battleroyale.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * {@code /battleroyale} ({@code /br}): entrar, sair, estatísticas e administração (salas, partida de teste, pular
 * fase, encerrar, reload).
 */
public final class BrCommand implements TabExecutor {

    private static final String ADMIN = "battleroyale.admin";

    private final BrServices services;
    private final BrRooms rooms;
    private final BrGameManager games;
    private final StatsService stats;
    private final Supplier<Messages> messages;
    private final Supplier<List<String>> reload;
    /** Quem já pediu uma partida de teste e espera o mapa ser gerado (evita gerar outro a cada comando). */
    private final java.util.Set<UUID> testing = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private final java.util.function.Consumer<Player> recipes;

    public BrCommand(BrServices services, BrRooms rooms, BrGameManager games, Supplier<List<String>> reload,
                     java.util.function.Consumer<Player> recipes) {
        this.recipes = recipes;
        this.services = services;
        this.rooms = rooms;
        this.games = games;
        this.stats = services.stats();
        this.messages = services.messages();
        this.reload = reload;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        String[] rest = args.length == 0 ? new String[0] : Arrays.copyOfRange(args, 1, args.length);
        switch (sub) {
            case "join", "play", "jogar", "entrar" -> join(sender, rest);
            case "leave", "sair" -> leave(sender);
            case "receitas", "recipes", "lendarios" -> {
                if (sender instanceof Player p) recipes.accept(p);
                else sender.sendMessage(Text.parse("<red>Só jogadores."));
            }
            case "stats", "status" -> stats(sender, rest);
            case "modes", "modos" -> rooms.modes().forEach(m -> sender.sendMessage(Text.parse("<gold>" + m.id() + " <gray>- "
                    + m.displayName() + " (" + m.minPlayers() + "-" + m.maxPlayers() + ", " + (m.teams() ? "duplas" : "solo") + ")")));
            case "rooms", "salas" -> {
                if (!admin(sender)) break;
                if (games.games().isEmpty()) sender.sendMessage(Text.parse("<gray>Nenhuma sala aberta."));
                for (BrGame g : games.games()) {
                    sender.sendMessage(Text.parse("<gold>#" + g.number() + " <white>" + g.roomId() + " <gray>" + g.map().worldName().orElse("?")
                            + " / " + g.mode().id() + " / " + g.phase() + " / " + g.participants().size() + " jogador(es)"));
                }
            }
            case "start", "iniciar" -> {
                if (!admin(sender)) break;
                Optional<BrGame> g = target(sender, rest);
                if (g.isPresent()) {
                    if (g.get().forceStart()) sender.sendMessage(Text.parse("<green>Partida iniciada."));
                    else sender.sendMessage(Text.parse("<red>A sala não está aguardando jogadores."));
                    break;
                }
                if (sender instanceof Player p) startTest(p, rest.length > 0 ? rest[0] : null, false);
                else sender.sendMessage(Text.parse("<red>Sala não encontrada."));
            }
            case "test", "teste" -> {
                if (!admin(sender)) break;
                if (sender instanceof Player p) startTest(p, rest.length > 0 ? rest[0] : null, true);
                else sender.sendMessage(Text.parse("<red>Só jogadores."));
            }
            case "skip", "pular" -> {
                if (!admin(sender)) break;
                Optional<BrGame> g = target(sender, rest);
                if (g.isEmpty()) {
                    sender.sendMessage(Text.parse("<red>Sala não encontrada."));
                    break;
                }
                Optional<TimelineEvent> next = g.get().skipToNext();
                sender.sendMessage(Text.parse(next.map(e -> "<green>Pulando para: <white>" + e.key())
                        .orElse("<red>Nada para pular (a partida não está em andamento).")));
            }
            case "stop", "parar" -> {
                if (!admin(sender)) break;
                target(sender, rest).ifPresentOrElse(game -> {
                    game.stop();
                    sender.sendMessage(Text.parse("<yellow>Sala " + game.roomId() + " encerrada."));
                }, () -> sender.sendMessage(Text.parse("<red>Sala não encontrada.")));
            }
            case "reload" -> {
                if (!admin(sender)) break;
                List<String> issues = reload.get();
                sender.sendMessage(Text.parse("<green>Battle Royale recarregado (" + issues.size()
                        + " aviso(s)); salas abertas mantêm a configuração."));
                issues.forEach(i -> sender.sendMessage(Text.parse("<yellow>⚠ " + i)));
            }
            default -> {
                messages.get().list("help.player").forEach(l -> sender.sendMessage(Text.parse(l)));
                if (sender.hasPermission(ADMIN)) messages.get().list("help.admin").forEach(l -> sender.sendMessage(Text.parse(l)));
            }
        }
        return true;
    }

    private void join(CommandSender sender, String[] args) {
        player(sender).ifPresent(p -> {
            if (services.index().inGame(p.getUniqueId())) {
                messages.get().send(p, "join.already");
                return;
            }
            Optional<BrMode> mode = args.length > 0 ? rooms.mode(args[0]) : Optional.of(rooms.defaultMode());
            if (mode.isEmpty()) {
                messages.get().send(p, "join.unknown-mode", "mode", args[0]);
                return;
            }
            messages.get().send(p, "join.searching", "mode", mode.get().displayName());
            rooms.join(p, mode.get().id(), null).whenComplete((outcome, error) -> {
                if (!p.isOnline()) return;
                if (error != null || outcome == null || !outcome.success()) messages.get().send(p, "join.no-room");
            });
        });
    }

    private void leave(CommandSender sender) {
        player(sender).ifPresent(p -> {
            Optional<BrGame> g = services.index().gameOf(p.getUniqueId());
            if (g.isEmpty()) {
                messages.get().send(p, "leave.not-in-game");
                return;
            }
            g.get().leave(p.getUniqueId(), true);
            messages.get().send(p, "leave.left");
        });
    }

    private void stats(CommandSender sender, String[] args) {
        UUID id;
        String name;
        if (args.length > 0 && !(sender instanceof Player self && self.getName().equalsIgnoreCase(args[0]))) {
            if (!sender.hasPermission("battleroyale.stats.others")) {
                messages.get().send(sender, "no-permission");
                return;
            }
            Optional<UUID> found = stats.findByName(args[0]);
            if (found.isEmpty()) {
                OfflinePlayer off = Bukkit.getOfflinePlayerIfCached(args[0]);
                if (off == null) {
                    sender.sendMessage(Text.parse("<red>Jogador sem estatísticas: " + args[0]));
                    return;
                }
                found = Optional.of(off.getUniqueId());
            }
            id = found.get();
            name = args[0];
        } else if (sender instanceof Player p) {
            id = p.getUniqueId();
            name = p.getName();
        } else {
            sender.sendMessage(Text.parse("<red>Uso: /br stats <jogador> [modo]"));
            return;
        }
        String scope = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "total";
        Map<String, Long> s = stats.get(id, scope);
        long kills = s.getOrDefault("kills", 0L), deaths = s.getOrDefault("deaths", 0L);
        String kd = deaths == 0 ? String.valueOf(kills) : String.format(Locale.ROOT, "%.2f", kills / (double) deaths);
        for (String line : messages.get().list("stats.lines")) {
            sender.sendMessage(Text.parse(line, "player", name, "scope", scope,
                    "games", String.valueOf(s.get("games_played")), "wins", String.valueOf(s.get("wins")),
                    "losses", String.valueOf(s.get("losses")), "kills", String.valueOf(kills), "deaths", String.valueOf(deaths),
                    "kd", kd, "best_killstreak", String.valueOf(s.get("best_killstreak")),
                    "winstreak", String.valueOf(s.get("winstreak")), "best_winstreak", String.valueOf(s.get("best_winstreak")),
                    "survival", Text.clock(s.getOrDefault("survival_seconds", 0L)),
                    "deathmatches", String.valueOf(s.getOrDefault("deathmatches", 0L)),
                    "chests", String.valueOf(s.getOrDefault("chests_opened", 0L))));
        }
    }

    /** Segundos na ilha de espera antes de a partida do {@code /br test} começar (dá tempo de usar o baú). */
    static final int TEST_DELAY = 20;

    /**
     * Partida de teste: abre uma sala nova (mundo gerado na hora) e põe você dentro. Com {@code kit} ({@code /br test})
     * você fica {@value #TEST_DELAY} s na ilha de espera, com o baú de jaulas e gliders, e recebe todos os itens
     * especiais quando as jaulas abrem; {@code /br iniciar} na sala começa na hora. Sem {@code kit} começa já.
     */
    private void startTest(Player p, String modeId, boolean kit) {
        Optional<BrMode> mode = modeId == null ? Optional.of(rooms.defaultMode()) : rooms.mode(modeId);
        if (mode.isEmpty()) {
            p.sendMessage(Text.parse("<red>Modo inválido. Modos: <white>"
                    + String.join(", ", rooms.modes().stream().map(BrMode::id).toList())));
            return;
        }
        if (services.index().inGame(p.getUniqueId())) {
            p.sendMessage(Text.parse("<red>Saia da sala atual primeiro (/br sair)."));
            return;
        }
        UUID id = p.getUniqueId();
        if (testing.contains(id)) {
            p.sendMessage(Text.parse("<yellow>O mapa da sua partida de teste ainda está sendo gerado. Aguarde."));
            return;
        }
        br.com.laboon.bukkit.game.VanishEntry.leave(p);
        // uma sala pronta e vazia do modo (a reserva gerada em segundo plano) começa na hora
        Optional<BrGame> ready = rooms.rooms().findJoinable(mode.get().id(), 1).stream()
                .filter(g -> g.getMatch().getPlayers().isEmpty())
                .map(rooms::attach).flatMap(Optional::stream)
                .filter(g -> g.phase().allowsJoin())
                .findFirst();
        if (ready.isPresent()) {
            startIn(p, ready.get(), kit);
            return;
        }
        testing.add(id);
        p.sendMessage(Text.parse("<gray>Gerando um mapa novo para a partida de teste (" + mode.get().id()
                + "). Isso leva até 2 minutos..."));
        rooms.open(mode.get()).whenComplete((game, error) -> Bukkit.getScheduler().runTask(services.plugin(), () -> {
            testing.remove(id);
            Player online = Bukkit.getPlayer(id);
            if (online == null) return;
            if (error != null || game == null || game.isEmpty()) {
                online.sendMessage(Text.parse("<red>Não foi possível abrir a sala (memória ou geração do mapa falhou)."));
                return;
            }
            startIn(online, game.get(), kit);
        }));
    }

    private void startIn(Player p, BrGame game, boolean kit) {
        if (services.index().inGame(p.getUniqueId())) {
            p.sendMessage(Text.parse("<red>Saia da sala atual primeiro (/br sair)."));
            return;
        }
        if (!game.join(p).success()) {
            p.sendMessage(Text.parse("<red>Não foi possível entrar na sala " + game.roomId() + "."));
            return;
        }
        if (!kit) {
            game.forceStart();
            p.sendMessage(Text.parse("<green>Partida de teste iniciada <gray>(sala " + game.roomId()
                    + "). Use <yellow>/br pular<gray> para avançar as fases."));
            return;
        }
        game.giveTestKitOnStart(p.getUniqueId());
        p.sendMessage(Text.parse("<green>Partida de teste <gray>(sala " + game.roomId() + ") começa em <white>"
                + TEST_DELAY + "s<gray>. Use o <light_purple>baú<gray> para escolher jaula e glider, ou <yellow>/br iniciar"
                + "<gray> para começar já. Os itens especiais chegam quando as jaulas abrirem; <yellow>/br pular"
                + "<gray> avança as fases."));
        UUID id = p.getUniqueId();
        int[] left = {TEST_DELAY};
        Bukkit.getScheduler().runTaskTimer(services.plugin(), task -> {
            Player online = Bukkit.getPlayer(id);
            boolean here = online != null && services.index().gameOf(id).filter(g -> g == game).isPresent();
            // saiu da sala, ou ela já começou (/br iniciar, sala cheia...)
            if (!here || !game.phase().lobby()) {
                task.cancel();
                return;
            }
            if (left[0] <= 0) {
                task.cancel();
                game.forceStart();
                return;
            }
            online.sendActionBar(Text.parse("<yellow>Partida de teste em <white>" + left[0]
                    + "s <dark_gray>• <gray>baú: jaula e glider"));
            left[0]--;
        }, 0L, 20L);
    }

    private Optional<BrGame> target(CommandSender sender, String[] args) {
        if (args.length > 0) {
            Optional<BrGame> byId = games.games().stream()
                    .filter(g -> g.roomId().equalsIgnoreCase(args[0]) || String.valueOf(g.number()).equals(args[0])).findFirst();
            if (byId.isPresent()) return byId;
        }
        if (sender instanceof Player p) return services.index().gameOf(p.getUniqueId());
        return Optional.empty();
    }

    private Optional<Player> player(CommandSender sender) {
        if (sender instanceof Player p) return Optional.of(p);
        sender.sendMessage(Text.parse("<red>Só jogadores."));
        return Optional.empty();
    }

    private boolean admin(CommandSender sender) {
        if (sender.hasPermission(ADMIN)) return true;
        messages.get().send(sender, "no-permission");
        return false;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> options;
        if (args.length == 1) {
            options = new ArrayList<>(List.of("entrar", "sair", "stats", "modos", "receitas"));
            if (sender.hasPermission(ADMIN)) options.addAll(List.of("salas", "iniciar", "test", "pular", "parar", "reload"));
        } else if (args.length == 2 && List.of("join", "entrar", "jogar", "play").contains(args[0].toLowerCase(Locale.ROOT))) {
            options = rooms.modes().stream().map(BrMode::id).toList();
        } else if (args.length == 2 && List.of("start", "iniciar", "test", "teste").contains(args[0].toLowerCase(Locale.ROOT))
                && sender.hasPermission(ADMIN)) {
            options = rooms.modes().stream().map(BrMode::id).toList();
        } else {
            return List.of();
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(last)).toList();
    }
}
