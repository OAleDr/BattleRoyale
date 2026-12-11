package br.com.laboon.battleroyale.listener;

import br.com.laboon.game.player.PlayerState;
import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrServices;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;

import java.util.Optional;

/** Consultas comuns dos listeners (sala do jogador, estado, atacante real). */
public final class Guard {

    private final BrServices services;

    public Guard(BrServices services) {
        this.services = services;
    }

    public BrServices services() {
        return services;
    }

    public Optional<BrGame> game(Player p) {
        return services.index().gameOf(p.getUniqueId());
    }

    /** Participante vivo e jogando (não espectador, não em espera). */
    public boolean playing(BrGame game, Player p) {
        return game.phase().playing() && game.participant(p.getUniqueId())
                .map(sp -> sp.laboon().getState() == PlayerState.PLAYING).orElse(false);
    }

    /** Jogador por trás do dano: o próprio, o atirador do projétil ou quem acendeu o TNT. */
    public static Player attacker(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        if (damager instanceof TNTPrimed tnt) {
            Entity source = tnt.getSource();
            if (source instanceof Player p) return p;
        }
        return null;
    }
}
