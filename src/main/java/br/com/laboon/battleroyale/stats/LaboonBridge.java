package br.com.laboon.battleroyale.stats;

import br.com.laboon.core.profile.ranking.RankingMetric;
import br.com.laboon.core.profile.ranking.RankingService;

import br.com.laboon.core.economy.EconomyCurrency;
import br.com.laboon.core.economy.EconomyService;
import br.com.laboon.core.missions.MissionEventContext;
import br.com.laboon.core.missions.MissionEventType;
import br.com.laboon.core.missions.MissionService;
import br.com.laboon.core.profile.Statistics;
import br.com.laboon.core.profile.StatisticsRepository;
import br.com.laboon.core.progression.ExperienceSource;
import br.com.laboon.core.progression.ProgressionGame;
import br.com.laboon.core.progression.ProgressionService;
import br.com.laboon.core.rewards.RewardService;
import br.com.laboon.core.rewards.RewardSource;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Serviços compartilhados do Laboon que o plugin Laboon registra no {@code ServicesManager}: economia (coins),
 * recompensas, progressão (XP do Battle Royale), missões e estatísticas do perfil. Tudo que acessa o banco roda fora
 * da thread principal; sem o serviço (Laboon sem banco), a operação é ignorada e o Battle Royale segue funcionando.
 */
public final class LaboonBridge {

    public static final String GAME = "battle_royale";

    private final Plugin plugin;

    public LaboonBridge(Plugin plugin) {
        this.plugin = plugin;
    }

    private static <T> Optional<T> service(Class<T> type) {
        try {
            return Optional.ofNullable(Bukkit.getServicesManager().load(type));
        } catch (RuntimeException | LinkageError e) {
            return Optional.empty();
        }
    }

    public boolean economyAvailable() {
        return service(EconomyService.class).isPresent();
    }

    /** Saldo de coins (thread de I/O; resposta na thread principal). Vazio sem economia. */
    public void balance(UUID player, Consumer<Optional<Long>> callback) {
        Optional<EconomyService> economy = service(EconomyService.class);
        if (economy.isEmpty()) {
            callback.accept(Optional.empty());
            return;
        }
        async(() -> Optional.of(economy.get().balance(player, EconomyCurrency.COINS)), callback, Optional.empty());
    }

    /** Coins de recompensa, idempotente pelo {@code rewardId} (o RewardService do Laboon não paga duas vezes). */
    public void coins(UUID player, long amount, RewardSource source, String rewardId) {
        if (amount <= 0) return;
        service(RewardService.class).ifPresent(r -> run(() -> r.giveCoins(player, amount, source, rewardId)));
    }

    public void experience(UUID player, long amount, ExperienceSource source) {
        if (amount <= 0) return;
        service(ProgressionService.class).ifPresent(p -> run(() -> p.addExperience(player, amount, ProgressionGame.BATTLE_ROYALE, source)));
    }

    public void mission(UUID player, MissionEventType type, long amount) {
        if (amount <= 0) return;
        service(MissionService.class).ifPresent(m -> run(() ->
                m.handle(new MissionEventContext(player, type, ProgressionGame.BATTLE_ROYALE, amount))));
    }

    /** Soma valores às estatísticas do perfil ({@code battle_royale}/{@code solo|doubles}), lidas pelo /profile do Laboon. */
    public void addStatistics(UUID player, String mode, Map<String, Long> add, Map<String, Long> max) {
        service(StatisticsRepository.class).ifPresent(repo -> run(() -> {
            Statistics s = repo.find(player, GAME, mode);
            add.forEach((k, v) -> {
                if (v != 0) s.add(k, v);
            });
            max.forEach((k, v) -> {
                if (v > s.get(k)) s.set(k, v);
            });
            repo.save(player, s);
        }));
    }

    /** Pontos no ranking do Laboon (geral, semanal e mensal): vitórias e abates do modo. */
    public void ranking(UUID player, String mode, boolean won, long kills) {
        service(RankingService.class).ifPresent(r -> run(() -> {
            if (won) r.addScore(player, GAME, mode, RankingMetric.WINS, 1L);
            if (kills > 0) r.addScore(player, GAME, mode, RankingMetric.KILLS, kills);
        }));
    }

    private void run(Runnable task) {
        if (!plugin.isEnabled()) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                task.run();
            } catch (RuntimeException | LinkageError e) {
                plugin.getLogger().log(Level.WARNING, "[Laboon] operação falhou", e);
            }
        });
    }

    private <T> void async(java.util.function.Supplier<T> task, Consumer<T> callback, T onError) {
        if (!plugin.isEnabled()) {
            callback.accept(onError);
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            T value;
            try {
                value = task.get();
            } catch (RuntimeException | LinkageError e) {
                plugin.getLogger().log(Level.WARNING, "[Laboon] operação falhou", e);
                value = onError;
            }
            T result = value;
            if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> callback.accept(result));
        });
    }
}
