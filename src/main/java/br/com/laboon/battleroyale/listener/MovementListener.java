package br.com.laboon.battleroyale.listener;

import br.com.laboon.game.death.DeathCause;
import br.com.laboon.battleroyale.game.BrGame;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/**
 * Vazio: abaixo do limite do mapa o jogador morre (crédito ao último atacante na janela configurada); na espera
 * ou como espectador ele volta ao ponto da sala. Teleportes para fora do mundo da sala são bloqueados.
 */
public final class MovementListener implements Listener {

    private final Guard guard;

    public MovementListener(Guard guard) {
        this.guard = guard;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event.getFrom().getBlockY() == event.getTo().getBlockY() && event.getFrom().getBlockX() == event.getTo().getBlockX()
                && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) return;
        Player p = event.getPlayer();
        guard.game(p).ifPresent(g -> {
            // espera: saiu da ilha (caiu ou passou das bordas) -> volta ao spawn de espera; criativo (staff) é livre
            if (g.phase().lobby() && p.getGameMode() != GameMode.CREATIVE && g.leftWaitingIsland(event.getTo())) {
                p.setFallDistance(0);
                p.teleport(g.lobbyLocation());
                return;
            }
            check(g, p, event.getTo().getY());
        });
    }

    static void check(BrGame g, Player p, double y) {
        if (y >= g.voidY()) return;
        if (g.phase().lobby()) {
            p.teleport(g.lobbyLocation());
        } else if (p.getGameMode() == GameMode.SPECTATOR || br.com.laboon.battleroyale.game.BrSpectators.isSpectator(p)
                || !g.phase().started() || !g.phase().playing()) {
            p.teleport(g.spectatorLocation());
        } else {
            g.match().handleDeath(p.getUniqueId(), DeathCause.VOID, null);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player p = event.getPlayer();
        guard.game(p).ifPresent(g -> {
            if (event.getTo().getWorld() != null && !event.getTo().getWorld().equals(g.world())
                    && event.getCause() != PlayerTeleportEvent.TeleportCause.PLUGIN) {
                event.setCancelled(true);
            }
        });
    }
}
