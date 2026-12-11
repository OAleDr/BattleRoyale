package br.com.laboon.battleroyale.special;

import br.com.laboon.battleroyale.config.Messages;
import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrServices;
import br.com.laboon.battleroyale.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bússola rastreadora: aponta para o inimigo vivo mais próximo da mesma sala (nunca para a própria dupla). Com a
 * bússola na mão, a agulha e a barra de ação (nome e distância) se atualizam sozinhas a cada meio segundo; o clique
 * direito força a busca com som.
 * <p>
 * A agulha usa o alvo de bússola do próprio jogador ({@link Player#setCompassTarget}), que é só dele e não mexe no
 * item, então não há a animação de "trocar de item" a cada atualização.
 */
public final class PlayerTracker {

    private static final long CLICK_COOLDOWN_MS = 1000;
    private static final long REFRESH_TICKS = 10;

    private final BrServices services;
    private final Map<UUID, Long> lastClick = new ConcurrentHashMap<>();
    private BukkitTask task;

    public PlayerTracker(BrServices services) {
        this.services = services;
    }

    public void start(Plugin plugin) {
        stop();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::refreshHolders, REFRESH_TICKS, REFRESH_TICKS);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
    }

    /** Inimigo vivo mais próximo no mesmo mundo, fora da própria dupla. */
    public static Optional<Player> nearestEnemy(BrGame game, Player self) {
        return nearest(self, game.alivePlayers(), other -> game.sameTeam(self.getUniqueId(), other.getUniqueId()));
    }

    static Optional<Player> nearest(Player self, Collection<Player> candidates, java.util.function.Predicate<Player> ally) {
        Location at = self.getLocation();
        Player best = null;
        double bestD = Double.MAX_VALUE;
        for (Player o : candidates) {
            if (o.equals(self) || !o.getWorld().equals(at.getWorld()) || ally.test(o)) continue;
            double d = o.getLocation().distanceSquared(at);
            if (d < bestD) {
                bestD = d;
                best = o;
            }
        }
        return Optional.ofNullable(best);
    }

    /** Clique direito com a bússola. */
    public void use(Player p) {
        long now = System.currentTimeMillis();
        Long last = lastClick.get(p.getUniqueId());
        if (last != null && now - last < CLICK_COOLDOWN_MS) return;
        lastClick.put(p.getUniqueId(), now);
        boolean found = update(p);
        p.playSound(p.getLocation(), found ? Sound.ITEM_LODESTONE_COMPASS_LOCK : Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, found ? 1.4f : 0.6f);
    }

    /** Atualiza a agulha e a barra de ação; {@code false} = ninguém para rastrear. */
    public boolean update(Player p) {
        Messages m = services.messages().get();
        Optional<BrGame> game = services.index().gameOf(p.getUniqueId());
        if (game.isEmpty() || !game.get().phase().playing()) return false;
        Optional<Player> target = nearestEnemy(game.get(), p);
        if (target.isEmpty()) {
            m.actionBar(p, "compass.none");
            return false;
        }
        Player t = target.get();
        p.setCompassTarget(t.getLocation());
        int distance = (int) Math.round(t.getLocation().distance(p.getLocation()));
        int dy = t.getLocation().getBlockY() - p.getLocation().getBlockY();
        String height = dy > 2 ? m.raw("compass.above").replace("<n>", String.valueOf(dy))
                : dy < -2 ? m.raw("compass.below").replace("<n>", String.valueOf(-dy)) : m.raw("compass.level");
        p.sendActionBar(Text.parse(m.raw("compass.found").replace("<height>", height),
                "player", t.getName(), "distance", String.valueOf(distance)));
        return true;
    }

    private void refreshHolders() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!SpecialItems.is(p.getInventory().getItemInMainHand(), SpecialItems.PLAYER_COMPASS)
                    && !SpecialItems.is(p.getInventory().getItemInOffHand(), SpecialItems.PLAYER_COMPASS)) continue;
            try {
                update(p);
            } catch (RuntimeException e) {
                services.plugin().getLogger().warning("Bússola de " + p.getName() + ": " + e.getMessage());
            }
        }
    }

    public void forget(UUID id) {
        lastClick.remove(id);
    }
}
