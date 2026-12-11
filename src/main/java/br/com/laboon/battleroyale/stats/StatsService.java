package br.com.laboon.battleroyale.stats;

import br.com.laboon.core.missions.MissionEventType;
import br.com.laboon.core.progression.ExperienceSource;
import br.com.laboon.core.rewards.RewardSource;
import br.com.laboon.battleroyale.config.BrConfig;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Estatísticas do Battle Royale. Ficam em dois lugares:
 * <ul>
 *     <li>no perfil do Laboon ({@code battle_royale}/{@code solo|doubles}, mostrado no /perfil e no lobby), pelo
 *     {@link LaboonBridge};</li>
 *     <li>em {@code stats.yml}, por modo (solo, duplas...), para o /br stats funcionar mesmo sem banco.</li>
 * </ul>
 * As recompensas (coins e XP) e as missões também saem daqui, uma vez por partida (ids idempotentes no
 * RewardService do Laboon).
 */
public final class StatsService implements AutoCloseable {

    public static final List<String> KEYS = List.of("games_played", "wins", "losses", "draws", "kills", "deaths",
            "best_killstreak", "survival_seconds", "deathmatches", "chests_opened", "winstreak", "best_winstreak");

    private final Path file;
    private final Logger logger;
    private final LaboonBridge laboon;
    private final Supplier<BrConfig.Rewards> rewards;
    private final YamlConfiguration data = new YamlConfiguration();
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "BattleRoyale-Stats");
        t.setDaemon(true);
        return t;
    });

    public StatsService(Path file, Logger logger, LaboonBridge laboon, Supplier<BrConfig.Rewards> rewards) {
        this.file = file;
        this.logger = logger;
        this.laboon = laboon;
        this.rewards = rewards;
    }

    public synchronized void load() {
        if (!Files.exists(file)) return;
        try {
            data.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException e) {
            logger.log(Level.WARNING, "stats.yml ilegível; começando do zero", e);
        }
    }

    /** Registra a partida de um jogador: estatísticas, recompensas e missões. */
    public void record(MatchOutcome o) {
        Map<String, Long> add = new LinkedHashMap<>();
        add.put("games_played", 1L);
        add.put("wins", o.won() ? 1L : 0L);
        add.put("losses", !o.won() && !o.draw() ? 1L : 0L);
        add.put("draws", o.draw() ? 1L : 0L);
        add.put("kills", (long) o.kills());
        add.put("deaths", o.died() ? 1L : 0L);
        add.put("survival_seconds", o.survivalSeconds());
        add.put("deathmatches", o.deathmatch() ? 1L : 0L);
        add.put("chests_opened", (long) o.chestsOpened());
        long streak;
        synchronized (this) {
            String base = "players." + o.player() + ".";
            data.set(base + "name", o.name());
            for (String scope : List.of(o.modeId(), "total")) {
                String p = base + scope + ".";
                add.forEach((k, v) -> data.set(p + k, data.getLong(p + k) + v));
                long ws = o.won() ? data.getLong(p + "winstreak") + 1 : 0;
                data.set(p + "winstreak", ws);
                data.set(p + "best_winstreak", Math.max(ws, data.getLong(p + "best_winstreak")));
                data.set(p + "best_killstreak", Math.max(o.kills(), data.getLong(p + "best_killstreak")));
            }
            streak = data.getLong(base + o.modeId() + ".winstreak");
        }
        saveAsync();

        Map<String, Long> max = new LinkedHashMap<>();
        max.put("best_killstreak", (long) o.kills());
        laboon.addStatistics(o.player(), o.category(), add, max);
        laboon.ranking(o.player(), o.category(), o.won(), o.kills());

        BrConfig.Rewards r = rewards.get();
        String id = "battle_royale:" + o.roomId() + ":" + o.player() + ":";
        laboon.coins(o.player(), r.coinsParticipation(), RewardSource.GAME_OBJECTIVE, id + "participation");
        laboon.coins(o.player(), r.coinsKill() * o.kills(), RewardSource.GAME_OBJECTIVE, id + "kills");
        if (o.won()) laboon.coins(o.player(), r.coinsWin(), RewardSource.GAME_WIN, id + "win");
        laboon.experience(o.player(), r.xpParticipation(), o.won() ? ExperienceSource.GAME_WIN : ExperienceSource.GAME_LOSS);
        laboon.experience(o.player(), r.xpKill() * o.kills(), ExperienceSource.GAME_OBJECTIVE);
        if (o.won()) laboon.experience(o.player(), r.xpWin(), ExperienceSource.GAME_WIN);
        laboon.mission(o.player(), MissionEventType.PLAY_GAME, 1);
        laboon.mission(o.player(), MissionEventType.KILL_PLAYER, o.kills());
        laboon.mission(o.player(), MissionEventType.SURVIVE_TIME, o.survivalSeconds());
        if (o.won()) laboon.mission(o.player(), MissionEventType.WIN_GAME, 1);
        logger.fine("Estatísticas de " + o.name() + " gravadas (sequência " + streak + ")");
    }

    /** Valores de um jogador num escopo (id do modo ou {@code total}). */
    public synchronized Map<String, Long> get(UUID player, String scope) {
        Map<String, Long> out = new LinkedHashMap<>();
        ConfigurationSection s = data.getConfigurationSection("players." + player + "." + scope);
        for (String k : KEYS) out.put(k, s == null ? 0L : s.getLong(k));
        if (s != null) for (String k : s.getKeys(false)) out.putIfAbsent(k, s.getLong(k));
        return out;
    }

    public synchronized java.util.Optional<UUID> findByName(String name) {
        ConfigurationSection players = data.getConfigurationSection("players");
        if (players == null) return java.util.Optional.empty();
        for (String id : players.getKeys(false)) {
            if (name.equalsIgnoreCase(players.getString(id + ".name"))) return java.util.Optional.of(UUID.fromString(id));
        }
        return java.util.Optional.empty();
    }

    private void saveAsync() {
        String snapshot;
        synchronized (this) {
            snapshot = data.saveToString();
        }
        io.execute(() -> write(snapshot));
    }

    private void write(String yaml) {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, yaml, StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.log(Level.WARNING, "Falha ao gravar stats.yml", e);
        }
    }

    @Override
    public void close() {
        saveAsync();
        io.shutdown();
        try {
            io.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
