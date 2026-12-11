package br.com.laboon.battleroyale.game;

import br.com.laboon.battleroyale.config.Messages;
import br.com.laboon.battleroyale.config.BrConfig;
import br.com.laboon.battleroyale.hud.ScoreboardConfig;
import br.com.laboon.battleroyale.item.ItemFactory;
import br.com.laboon.battleroyale.loot.LootTables;
import br.com.laboon.battleroyale.stats.StatsService;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Serviços compartilhados pelas salas. Os de configuração são fornecedores: depois de um /sw reload, as próximas
 * salas usam os valores novos e as abertas continuam com os que congelaram.
 */
public record BrServices(Plugin plugin, Supplier<BrConfig> config, Supplier<Messages> messages,
                         Supplier<LootTables> loot, Supplier<ItemFactory> items,
                         StatsService stats, Supplier<ScoreboardConfig> scoreboard, Supplier<LobbyItems> lobbyItems,
                         Index index, List<GameObserver> observers) {

    /** Em que sala cada jogador está (fonte única: entradas e saídas passam pelo {@link BrGame}). */
    public static final class Index {
        private final Map<UUID, BrGame> byPlayer = new ConcurrentHashMap<>();
        private final Map<UUID, PlayerSnapshot> pendingRestore = new ConcurrentHashMap<>();

        public Optional<BrGame> gameOf(UUID player) {
            return Optional.ofNullable(byPlayer.get(player));
        }

        public boolean inGame(UUID player) {
            return byPlayer.containsKey(player);
        }

        void bind(UUID player, BrGame game) {
            byPlayer.put(player, game);
        }

        void unbind(UUID player, BrGame game) {
            byPlayer.remove(player, game);
        }

        /** Jogador que saiu desconectado da sala: o estado anterior é devolvido no próximo login. */
        void restoreLater(UUID player, PlayerSnapshot snapshot) {
            pendingRestore.put(player, snapshot);
        }

        public Optional<PlayerSnapshot> takePendingRestore(UUID player) {
            return Optional.ofNullable(pendingRestore.remove(player));
        }
    }
}
