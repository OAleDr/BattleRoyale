package br.com.laboon.battleroyale.listener;

import br.com.laboon.game.death.DeathCause;
import br.com.laboon.game.player.PlayerState;
import br.com.laboon.battleroyale.game.BrGame;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;

/**
 * Combate: PvP só nas fases com PvP (banho de sangue, batalha, borda e deathmatch), sem fogo amigo nem dano entre salas; todo dano de um jogador em outro é
 * registrado no {@code DamageTracker} do Laboon-Game (crédito da eliminação, inclusive empurrão para o vazio). Dano
 * letal vira {@code Match.handleDeath} (sem tela de morte).
 */
public final class CombatListener implements Listener {

    private final Guard guard;

    public CombatListener(Guard guard) {
        this.guard = guard;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Optional<BrGame> game = guard.game(victim);
        Player attacker = Guard.attacker(event.getDamager());
        if (game.isEmpty()) {
            if (attacker != null && guard.game(attacker).isPresent()) event.setCancelled(true);
            return;
        }
        BrGame g = game.get();
        if (attacker == null) {
            if (!guard.playing(g, victim)) event.setCancelled(true);
            return;
        }
        if (attacker.equals(victim)) return; // próprio TNT/flecha
        if (guard.game(attacker).orElse(null) != g || !guard.playing(g, attacker) || !guard.playing(g, victim)
                || !g.phase().pvp() || g.sameTeam(attacker.getUniqueId(), victim.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        g.match().recordDamage(victim.getUniqueId(), attacker.getUniqueId());
    }

    /** Bolas de neve e ovos (dano zero) também contam para o crédito do empurrão. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!(event.getHitEntity() instanceof Player victim)) return;
        Projectile proj = event.getEntity();
        if (!(proj.getShooter() instanceof Player shooter) || shooter.equals(victim)) return;
        guard.game(victim).filter(g -> guard.game(shooter).orElse(null) == g)
                .filter(g -> g.phase().pvp() && guard.playing(g, victim) && guard.playing(g, shooter)
                        && !g.sameTeam(shooter.getUniqueId(), victim.getUniqueId()))
                .ifPresent(g -> g.match().recordDamage(victim.getUniqueId(), shooter.getUniqueId()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Optional<BrGame> game = guard.game(victim);
        if (game.isEmpty()) {
            // fora de sala (esperando o mapa ser gerado): nada machuca, e quem cair ou ficar preso volta ao spawn
            event.setCancelled(true);
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID
                    || event.getCause() == EntityDamageEvent.DamageCause.SUFFOCATION) {
                Holding.place(victim);
            }
            return;
        }
        BrGame g = game.get();
        if (!guard.playing(g, victim) || victim.isInvulnerable()) {
            event.setCancelled(true);
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
                victim.teleport(g.phase().lobby() ? g.lobbyLocation() : g.spectatorLocation());
            }
            return;
        }
        if (event.getFinalDamage() < victim.getHealth() || holdsTotem(victim)) return;
        event.setCancelled(true);
        Entity damager = event instanceof EntityDamageByEntityEvent by ? by.getDamager() : null;
        Player killer = damager == null ? null : Guard.attacker(damager);
        if (killer != null && !killer.equals(victim)) g.match().recordDamage(victim.getUniqueId(), killer.getUniqueId());
        g.match().handleDeath(victim.getUniqueId(), toDeathCause(event.getCause(), killer != null), weapon(killer));
    }

    /** Salvaguarda: uma morte vanilla de participante nunca deixa itens ou tela de morte para trás. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onVanillaDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        guard.game(p).ifPresent(g -> {
            event.setCancelled(true);
            if (g.participant(p.getUniqueId()).map(sp -> sp.laboon().getState() == PlayerState.PLAYING).orElse(false)) {
                g.match().handleDeath(p.getUniqueId(), DeathCause.UNKNOWN, null);
            }
        });
    }

    private static boolean holdsTotem(Player p) {
        return p.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                || p.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING;
    }

    private static String weapon(Player killer) {
        if (killer == null) return null;
        ItemStack hand = killer.getInventory().getItemInMainHand();
        return hand.getType().isAir() ? null : hand.getType().name();
    }

    public static DeathCause toDeathCause(EntityDamageEvent.DamageCause cause, boolean byPlayer) {
        return switch (cause) {
            case VOID -> DeathCause.VOID;
            case FALL -> DeathCause.FALL;
            case FIRE, FIRE_TICK -> DeathCause.FIRE;
            case LAVA -> DeathCause.LAVA;
            case BLOCK_EXPLOSION, ENTITY_EXPLOSION -> DeathCause.EXPLOSION;
            case PROJECTILE -> DeathCause.PROJECTILE;
            case SUFFOCATION -> DeathCause.SUFFOCATION;
            case ENTITY_ATTACK, ENTITY_SWEEP_ATTACK -> byPlayer ? DeathCause.PLAYER_KILL : DeathCause.ENVIRONMENT;
            default -> DeathCause.ENVIRONMENT;
        };
    }
}
