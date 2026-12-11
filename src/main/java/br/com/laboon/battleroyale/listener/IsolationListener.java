package br.com.laboon.battleroyale.listener;

import br.com.laboon.battleroyale.game.GameObserver;
import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrServices;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Isolamento entre salas da mesma instância (como no CTF): cada jogador só vê (mundo e tab) e só lê no chat quem
 * está na mesma sala; quem não está em sala só vê quem também não está.
 */
public final class IsolationListener implements Listener, GameObserver {

    private final Plugin plugin;
    private final BrServices.Index index;

    public IsolationListener(Plugin plugin, BrServices.Index index) {
        this.plugin = plugin;
        this.index = index;
    }

    private Optional<BrGame> roomOf(UUID player) {
        return index.gameOf(player);
    }

    public void refresh(Player player) {
        if (!plugin.isEnabled()) return;
        Optional<BrGame> mine = roomOf(player.getUniqueId());
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other == player) continue;
            if (Objects.equals(mine, roomOf(other.getUniqueId()))) {
                player.showPlayer(plugin, other);
                other.showPlayer(plugin, player);
            } else {
                player.hidePlayer(plugin, other);
                other.hidePlayer(plugin, player);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        refresh(event.getPlayer());
    }

    @Override
    public void onPlayerJoined(BrGame game, UUID player) {
        Player p = Bukkit.getPlayer(player);
        if (p != null) refresh(p);
    }

    @Override
    public void onPlayerLeft(BrGame game, UUID player, boolean toLobby) {
        Player p = Bukkit.getPlayer(player);
        if (p != null) refresh(p);
    }

    @Override
    public void onRoomFinished(BrGame game, List<UUID> players) {
        for (UUID id : players) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) refresh(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Optional<BrGame> room = roomOf(event.getPlayer().getUniqueId());
        event.viewers().removeIf(v -> v instanceof Player p && !Objects.equals(room, roomOf(p.getUniqueId())));
    }
}
