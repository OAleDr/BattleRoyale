package br.com.laboon.battleroyale.special;

import br.com.laboon.battleroyale.config.BrConfig;
import br.com.laboon.battleroyale.config.Messages;
import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.listener.Guard;
import br.com.laboon.battleroyale.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Itens especiais em jogo: fabricar os lendários (uma vez por jogador, sem shift-click), as habilidades com o clique
 * direito, o arco da fênix, a bússola rastreadora e o livro de receitas.
 * <p>
 * Todo dano das habilidades é feito em nome de quem usou ({@code alvo.damage(x, jogador)}), então passa pelas mesmas
 * regras do combate normal: sem PvP fora das fases de PvP, sem fogo amigo e com crédito do abate.
 */
public final class LegendaryListener implements Listener {

    private final Guard guard;
    private final RecipeBookMenu menu;
    private final PlayerTracker compass;
    private final NamespacedKey phoenixArrow;
    private final Map<UUID, Map<Legendary, Long>> cooldowns = new ConcurrentHashMap<>();

    public LegendaryListener(Guard guard, RecipeBookMenu menu, PlayerTracker compass) {
        this.guard = guard;
        this.menu = menu;
        this.compass = compass;
        this.phoenixArrow = new NamespacedKey(guard.services().plugin(), "phoenix_arrow");
    }

    private Messages messages() {
        return guard.services().messages().get();
    }

    private BrConfig.Legendary settings() {
        return guard.services().config().get().legendary();
    }

    // ------------------------------------------------------------------ fabricar

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepare(PrepareItemCraftEvent event) {
        if (event.getRecipe() == null) return;
        Optional<Legendary> l = SpecialItems.legendaryOf(event.getRecipe());
        if (l.isEmpty() || !(event.getView().getPlayer() instanceof Player p)) return;
        if (blocked(p, l.get()) != null) event.getInventory().setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        Optional<Legendary> l = SpecialItems.legendaryOf(event.getRecipe());
        if (l.isEmpty() || !(event.getWhoClicked() instanceof Player p)) return;
        String reason = blocked(p, l.get());
        if (reason != null) {
            event.setCancelled(true);
            messages().send(p, reason);
            return;
        }
        ClickType click = event.getClick();
        if (click.isShiftClick() || click == ClickType.NUMBER_KEY || click == ClickType.DROP
                || click == ClickType.CONTROL_DROP || click == ClickType.SWAP_OFFHAND) {
            // um de cada vez: o shift-click fabricaria vários de uma vez
            event.setCancelled(true);
            messages().send(p, "legendary.shift");
            return;
        }
        Optional<BrGame> game = guard.game(p);
        game.flatMap(g -> g.participant(p.getUniqueId())).ifPresent(sp -> sp.craft(l.get().id()));
        String name = l.get().displayName();
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 40, 0.4, 0.6, 0.4, 0.3);
        if (settings().announce() && game.isPresent()) {
            String line = messages().raw("legendary.crafted").replace("<item>", name);
            for (Player o : game.get().online()) o.sendMessage(Text.parse(line, "player", p.getName()));
        } else {
            p.sendMessage(Text.parse(messages().raw("legendary.crafted").replace("<item>", name), "player", p.getName()));
        }
    }

    /** Chave da mensagem que explica por que não pode fabricar agora; {@code null} = pode. */
    private String blocked(Player p, Legendary l) {
        BrConfig.Legendary s = settings();
        if (s == null || !s.enabled()) return "legendary.disabled";
        Optional<BrGame> game = guard.game(p);
        if (game.isEmpty() || !guard.playing(game.get(), p)) return "legendary.not-playing";
        if (s.oncePerPlayer() && game.get().participant(p.getUniqueId()).map(sp -> sp.crafted(l.id())).orElse(false)) {
            return "legendary.already";
        }
        return null;
    }

    /** Para o livro de receitas marcar o que o jogador já fabricou. */
    public static boolean craftedBy(Guard guard, Player p, Legendary l) {
        return guard.game(p).flatMap(g -> g.participant(p.getUniqueId())).map(sp -> sp.crafted(l.id())).orElse(false);
    }

    // ------------------------------------------------------------------ clique direito

    /** Pérola de superfície: nunca é arremessada; o clique leva o jogador para cima se ele estiver fundo o bastante. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onSurfacePearl(PlayerInteractEvent event) {
        Action a = event.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = event.getItem();
        if (!SpecialItems.is(item, SpecialItems.SURFACE_PEARL)) return;
        event.setCancelled(true);
        Player p = event.getPlayer();
        Optional<BrGame> game = guard.game(p);
        if (game.isEmpty() || !guard.playing(game.get(), p)) return;
        Optional<String> blocked = SurfacePearl.blockedPhase(game.get().phase());
        if (blocked.isPresent()) {
            messages().actionBar(p, blocked.get());
            return;
        }
        switch (SurfacePearl.use(p)) {
            case OK -> {
                item.subtract();
                p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
                p.getWorld().spawnParticle(Particle.PORTAL, p.getLocation().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.1);
                messages().send(p, "surface-pearl.used");
            }
            case NOT_DEEP -> messages().actionBar(p, "surface-pearl.not-deep", "depth", String.valueOf(SurfacePearl.MIN_DEPTH));
            case UNSAFE -> messages().actionBar(p, "surface-pearl.unsafe");
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action a = event.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;
        Player p = event.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        Optional<String> kind = SpecialItems.kindOf(hand);
        if (kind.isEmpty()) return;
        if (kind.get().equals(SpecialItems.RECIPE_BOOK)) {
            event.setCancelled(true);
            menu.open(p);
            return;
        }
        if (kind.get().equals(SpecialItems.PLAYER_COMPASS)) {
            event.setCancelled(true);
            compass.use(p);
            return;
        }
        Optional<Legendary> l = SpecialItems.legendaryOf(hand);
        if (l.isEmpty() || l.get() == Legendary.PHOENIX_BOW) return;
        Optional<BrGame> game = guard.game(p);
        if (game.isEmpty() || !guard.playing(game.get(), p)) return;
        // não deixa abrir baús/mesas com o clique da habilidade: só quando agachado
        if (a == Action.RIGHT_CLICK_BLOCK && !p.isSneaking() && event.getClickedBlock() != null
                && event.getClickedBlock().getType().isInteractable()) {
            return;
        }
        event.setCancelled(true);
        long left = remaining(p, l.get());
        if (left > 0) {
            messages().actionBar(p, "legendary.cooldown", "seconds", String.valueOf((left + 999) / 1000));
            return;
        }
        boolean used = switch (l.get()) {
            case DRAGON_KATANA -> dragonDash(p, game.get());
            case STORMBREAKER -> storm(p, game.get());
            case VOID_DAGGER -> voidStep(p, game.get());
            case FROSTBLADE -> freeze(p, game.get());
            default -> false;
        };
        if (used) startCooldown(p, l.get());
    }

    /** Avanço curto; quem estiver no caminho pega fogo e leva dano. */
    private boolean dragonDash(Player p, BrGame g) {
        Vector dir = p.getLocation().getDirection().setY(0).normalize().multiply(1.5).setY(0.3);
        p.setVelocity(dir);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1f, 0.8f);
        UUID id = p.getUniqueId();
        for (int i = 1; i <= 8; i++) {
            int tick = i;
            Bukkit.getScheduler().runTaskLater(guard.services().plugin(), () -> {
                Player pl = Bukkit.getPlayer(id);
                if (pl == null || !pl.isOnline()) return;
                pl.getWorld().spawnParticle(Particle.FLAME, pl.getLocation().add(0, 1, 0), 8, 0.3, 0.4, 0.3, 0.02);
                if (tick % 2 != 0) return;
                for (Player t : enemiesNear(pl, g, pl.getLocation(), 2.2)) {
                    if (t.getFireTicks() > 40) continue;
                    t.setFireTicks(80);
                    t.damage(3.0, pl);
                }
            }, i);
        }
        return true;
    }

    /** Raio onde o jogador mira (até 28 blocos): dano em área e um empurrão. */
    private boolean storm(Player p, BrGame g) {
        RayTraceResult hit = p.getWorld().rayTraceBlocks(p.getEyeLocation(), p.getEyeLocation().getDirection(), 28);
        Location at = hit != null && hit.getHitBlock() != null
                ? hit.getHitPosition().toLocation(p.getWorld())
                : p.getEyeLocation().add(p.getEyeLocation().getDirection().multiply(28));
        Player direct = target(p, g, 28);
        if (direct != null && direct.getLocation().distanceSquared(p.getLocation()) <= at.distanceSquared(p.getLocation())) {
            at = direct.getLocation();
        }
        World w = p.getWorld();
        w.strikeLightningEffect(at);
        w.spawnParticle(Particle.ELECTRIC_SPARK, at.clone().add(0, 1, 0), 60, 1.2, 1, 1.2, 0.2);
        for (Player t : enemiesNear(p, g, at, 3.5)) {
            t.damage(6.0, p);
            Vector push = t.getLocation().toVector().subtract(at.toVector()).setY(0);
            if (push.lengthSquared() > 1e-4) t.setVelocity(push.normalize().multiply(0.7).setY(0.45));
        }
        return true;
    }

    /** Aparece atrás do inimigo na mira (até 10 blocos). */
    private boolean voidStep(Player p, BrGame g) {
        Player t = target(p, g, 10);
        if (t == null) {
            messages().actionBar(p, "legendary.no-target");
            return false;
        }
        Vector back = t.getLocation().getDirection().setY(0);
        if (back.lengthSquared() < 1e-4) back = new Vector(0, 0, 1);
        Location dest = t.getLocation().subtract(back.normalize().multiply(1.3));
        dest.setY(t.getLocation().getY());
        if (!dest.getBlock().isPassable() || !dest.clone().add(0, 1, 0).getBlock().isPassable()) dest = t.getLocation();
        dest.setYaw(t.getLocation().getYaw());
        dest.setPitch(10);
        p.getWorld().spawnParticle(Particle.PORTAL, p.getLocation().add(0, 1, 0), 50, 0.3, 0.6, 0.3, 0.6);
        p.teleport(dest);
        p.getWorld().spawnParticle(Particle.REVERSE_PORTAL, dest.clone().add(0, 1, 0), 50, 0.3, 0.6, 0.3, 0.05);
        p.getWorld().playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.7f);
        return true;
    }

    /** Congela o inimigo na mira (até 12 blocos) por 1,5 s. */
    private boolean freeze(Player p, BrGame g) {
        Player t = target(p, g, 12);
        if (t == null) {
            messages().actionBar(p, "legendary.no-target");
            return false;
        }
        t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 30, 6, false, false, true));
        t.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 30, 2, false, false, true));
        t.setFreezeTicks(Math.max(t.getFreezeTicks(), 160));
        t.damage(2.0, p);
        t.getWorld().spawnParticle(Particle.SNOWFLAKE, t.getLocation().add(0, 1, 0), 60, 0.4, 0.8, 0.4, 0.02);
        t.getWorld().playSound(t.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 1.6f);
        return true;
    }

    // ------------------------------------------------------------------ golpes e arco

    /** A Frostblade deixa lento a cada golpe. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p) || !(event.getEntity() instanceof Player t)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (SpecialItems.legendaryOf(p.getInventory().getItemInMainHand()).orElse(null) != Legendary.FROSTBLADE) return;
        t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0, false, false, true));
        t.getWorld().spawnParticle(Particle.SNOWFLAKE, t.getLocation().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.01);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player p) || !(event.getProjectile() instanceof AbstractArrow arrow)) return;
        if (SpecialItems.legendaryOf(event.getBow()).orElse(null) != Legendary.PHOENIX_BOW) return;
        if (event.getForce() < 0.95f || remaining(p, Legendary.PHOENIX_BOW) > 0) return;
        arrow.getPersistentDataContainer().set(phoenixArrow, PersistentDataType.BYTE, (byte) 1);
        arrow.setVisualFire(true);
        startCooldown(p, Legendary.PHOENIX_BOW);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 0.8f, 1.3f);
    }

    /** Flecha da fênix carregada: pequena explosão que não quebra blocos nem põe fogo. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onArrowHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)) return;
        if (!arrow.getPersistentDataContainer().has(phoenixArrow, PersistentDataType.BYTE)) return;
        arrow.getPersistentDataContainer().remove(phoenixArrow);
        if (!(arrow.getShooter() instanceof Player shooter)) return;
        Optional<BrGame> game = guard.game(shooter);
        if (game.isEmpty() || !guard.playing(game.get(), shooter)) return;
        Location at = arrow.getLocation();
        at.getWorld().spawnParticle(Particle.FLAME, at, 50, 0.6, 0.6, 0.6, 0.08);
        at.getWorld().spawnParticle(Particle.EXPLOSION, at, 1);
        at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.9f, 1.2f);
        for (Player t : enemiesNear(shooter, game.get(), at, 3.0)) {
            double d = t.getLocation().distance(at);
            t.damage(Math.max(1.5, 5.0 - d), shooter);
            Vector push = t.getLocation().toVector().subtract(at.toVector());
            if (push.lengthSquared() > 1e-4) t.setVelocity(push.normalize().multiply(0.6).setY(0.35));
        }
        arrow.remove();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cooldowns.remove(event.getPlayer().getUniqueId());
        compass.forget(event.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ apoio

    private long remaining(Player p, Legendary l) {
        Long until = cooldowns.getOrDefault(p.getUniqueId(), Map.of()).get(l);
        return until == null ? 0 : Math.max(0, until - System.currentTimeMillis());
    }

    private void startCooldown(Player p, Legendary l) {
        if (l.cooldown() <= 0) return;
        cooldowns.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(Legendary.class))
                .put(l, System.currentTimeMillis() + l.cooldown() * 1000L);
        try {
            // mostra a recarga no próprio item (grupo de recarga do componente use_cooldown)
            p.setCooldown(SpecialItems.cooldownGroup(l), l.cooldown() * 20);
        } catch (RuntimeException | LinkageError ignored) {
            // servidor ou teste sem a API: a recarga continua valendo
        }
    }

    /** Inimigos válidos (mesma sala, jogando, de outro time) a até {@code radius} do ponto. */
    private java.util.List<Player> enemiesNear(Player self, BrGame g, Location at, double radius) {
        java.util.List<Player> out = new java.util.ArrayList<>();
        if (!g.phase().pvp()) return out;
        double r2 = radius * radius;
        for (Player t : g.alivePlayers()) {
            if (t.equals(self) || !t.getWorld().equals(at.getWorld()) || g.sameTeam(self.getUniqueId(), t.getUniqueId())) continue;
            if (t.getLocation().add(0, 1, 0).distanceSquared(at) <= r2 || t.getLocation().distanceSquared(at) <= r2) out.add(t);
        }
        return out;
    }

    /** Inimigo na mira (linha de visão) até {@code range} blocos. */
    private Player target(Player p, BrGame g, double range) {
        if (!g.phase().pvp()) return null;
        RayTraceResult r = p.getWorld().rayTrace(p.getEyeLocation(), p.getEyeLocation().getDirection(), range,
                org.bukkit.FluidCollisionMode.NEVER, true, 0.6,
                e -> e instanceof Player t && !t.equals(p) && g.alivePlayers().contains(t)
                        && !g.sameTeam(p.getUniqueId(), t.getUniqueId()));
        Entity hit = r == null ? null : r.getHitEntity();
        return hit instanceof Player t ? t : null;
    }
}
