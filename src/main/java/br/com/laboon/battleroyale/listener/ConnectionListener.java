package br.com.laboon.battleroyale.listener;

import br.com.laboon.battleroyale.config.Messages;
import br.com.laboon.battleroyale.room.LobbyService;
import br.com.laboon.battleroyale.room.BrRooms;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Entrada pela rede (como no CTF): a reserva do proxy é lida no pré-login (Redis) e o jogador entra na sala no
 * join; sem sala, volta ao lobby. Quem sai durante a partida é eliminado (ou fica aguardando reconexão, se
 * {@code combat.rejoin-seconds} > 0); quem volta dentro do prazo continua na partida.
 */
public final class ConnectionListener implements Listener {

    private final Plugin plugin;
    private final Guard guard;
    private final BrRooms rooms;
    private final LobbyService lobby;
    private final Supplier<Messages> messages;
    private final BooleanSupplier joinOnConnect;
    private final Map<UUID, String> assigned = new ConcurrentHashMap<>();

    public ConnectionListener(Plugin plugin, Guard guard, BrRooms rooms, LobbyService lobby,
                              Supplier<Messages> messages, BooleanSupplier joinOnConnect) {
        this.plugin = plugin;
        this.guard = guard;
        this.rooms = rooms;
        this.lobby = lobby;
        this.messages = messages;
        this.joinOnConnect = joinOnConnect;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        try {
            rooms.network().flatMap(n -> n.rooms().claimAssignment(event.getUniqueId()))
                    .ifPresent(room -> assigned.put(event.getUniqueId(), room));
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Sala reservada de " + event.getName() + " ilegível: " + e.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        String room = assigned.remove(p.getUniqueId());
        guard.services().index().takePendingRestore(p.getUniqueId()).ifPresent(s -> s.restore(p));
        if (guard.game(p).map(g -> g.rejoin(p)).orElse(false)) return;
        if (room == null && !joinOnConnect.getAsBoolean()) return;
        // staff em /vanish: entra sem ir para sala (abrir partida de teste)
        if (br.com.laboon.bukkit.game.VanishEntry.skipRoom(p)) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline()) br.com.laboon.bukkit.game.VanishEntry.place(p,
                        "§7Battle Royale · partida de teste: §e/br start");
            });
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || guard.services().index().inGame(p.getUniqueId())) return;
            Holding.place(p);
            var joining = rooms.join(p, null, room);
            // sem sala pronta o mapa está sendo gerado: avisa em vez de deixar o jogador parado sem saber
            if (!joining.isDone()) messages.get().send(p, "join.generating");
            joining.whenComplete((outcome, error) -> {
                if (error == null && outcome != null && outcome.success()) return;
                if (!p.isOnline()) return;
                messages.get().send(p, "join.no-room");
                if (rooms.network().isPresent()) lobby.sendToLobby(p);
            });
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        quit(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKick(PlayerKickEvent event) {
        quit(event.getPlayer());
    }

    private void quit(Player p) {
        assigned.remove(p.getUniqueId());
        guard.game(p).ifPresent(g -> g.disconnect(p.getUniqueId()));
    }
}
