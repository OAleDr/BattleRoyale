package br.com.laboon.battleroyale.special;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.kyori.adventure.key.Key;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Glider 3D: um {@link ItemDisplay} com o modelo escolhido nos cosméticos ({@link GearCosmetics}) montado no jogador
 * (segue sem atraso). O glider vira para onde o jogador olha e plana para a frente, descendo devagar até tocar o chão
 * ou a água; balança de leve e não há dano de queda no pouso.
 */
public final class Gliders implements Listener {

    /** Escala do modelo (8 unidades do modelo por bloco). */
    private static final float SCALE = 2f;
    /** Velocidade para a frente (blocos por tick) e descida máxima enquanto plana. */
    static final double GLIDE_SPEED = 0.3, MAX_SINK = 0.3;
    /** O cliente desenha todo ItemDisplay virado 180°: girando de volta, o +Z do modelo aponta para a frente. */
    private static final Quaternionf MODEL_FLIP = new Quaternionf().rotateY((float) Math.PI);
    /** Segurança: o glider some depois disso mesmo sem pousar. */
    private static final int MAX_TICKS = 20 * 90;
    /** Depois do pouso, mais um pouco sem dano de queda. */
    private static final long LANDING_GRACE_MS = 2500;

    private static Gliders instance;

    private final Plugin plugin;
    private final Map<UUID, Chute> active = new ConcurrentHashMap<>();
    private final Map<UUID, Long> landed = new ConcurrentHashMap<>();

    private record Chute(ItemDisplay display, BukkitTask task) {}

    private Gliders(Plugin plugin) {
        this.plugin = plugin;
    }

    public static void install(Plugin plugin) {
        instance = new Gliders(plugin);
        Bukkit.getPluginManager().registerEvents(instance, plugin);
    }

    public static Optional<Gliders> get() {
        return Optional.ofNullable(instance);
    }

    public boolean active(UUID player) {
        return active.containsKey(player);
    }

    /**
     * Abre o glider no jogador (que já deve estar no ar).
     *
     * @param model modelo do item (o glider escolhido; {@code laboon:cosmetic3d/glider_classic} por padrão)
     * @param color cor dos detalhes ({@code null} = a padrão do modelo)
     */
    public void deploy(Player player, Key model, Color color) {
        remove(player.getUniqueId(), false);
        player.setFallDistance(0);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, PotionEffect.INFINITE_DURATION, 0,
                false, false, true));
        ItemDisplay display = null;
        try {
            ItemStack item = new ItemStack(Material.PAPER);
            item.editMeta(meta -> meta.setItemModel(new NamespacedKey(model.namespace(), model.value())));
            if (color != null) item.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(color));
            Location at = player.getLocation();
            float yaw = at.getYaw();
            at.setYaw(0); // a direção vai na transformação (interpolada), não no corpo da entidade
            at.setPitch(0);
            display = at.getWorld().spawn(at, ItemDisplay.class, d -> {
                d.setItemStack(item);
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setTransformation(pose(0, yaw));
                d.setViewRange(4f);
                d.setPersistent(false);
            });
            player.addPassenger(display);
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().log(Level.FINE, "Modelo do glider não criado (o voo vale igual)", e);
        }
        player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_ELYTRA, 1f, 0.8f);
        UUID id = player.getUniqueId();
        ItemDisplay shown = display;
        int[] ticks = {0};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            ticks[0] += 2;
            Player p = Bukkit.getPlayer(id);
            if (p == null || !p.isOnline() || p.isDead()) {
                remove(id, false);
                return;
            }
            if (ticks[0] > 4 && (p.isOnGround() || p.isInWater() || p.isInLava() || ticks[0] > MAX_TICKS)) {
                land(p);
                return;
            }
            if (shown != null && shown.isValid()) {
                if (!p.getPassengers().contains(shown)) p.addPassenger(shown);
                sway(shown, ticks[0], p.getLocation().getYaw());
            }
            glide(p);
            if (ticks[0] % 10 == 0) {
                p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 3.2, 0), 2, 0.8, 0.1, 0.8, 0.0);
            }
        }, 2L, 2L);
        active.put(id, new Chute(display, task));
    }

    /** Pouso: tira o glider e a queda lenta. */
    public void land(Player p) {
        if (!active.containsKey(p.getUniqueId())) return;
        remove(p.getUniqueId(), true);
        p.playSound(p.getLocation(), Sound.BLOCK_WOOL_PLACE, 1f, 0.7f);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.2, 0), 12, 0.6, 0.1, 0.6, 0.02);
    }

    /** Tira o glider sem efeitos (morte, saída, fim da sala). */
    public void remove(UUID id, boolean landedNow) {
        Chute c = active.remove(id);
        if (c == null) return;
        c.task().cancel();
        if (c.display() != null) {
            Entity vehicle = c.display().getVehicle();
            if (vehicle != null) vehicle.removePassenger(c.display());
            c.display().remove();
        }
        Player p = Bukkit.getPlayer(id);
        if (p != null) {
            p.removePotionEffect(PotionEffectType.SLOW_FALLING);
            p.setFallDistance(0);
        }
        if (landedNow) landed.put(id, System.currentTimeMillis());
    }

    public void removeAll() {
        for (UUID id : java.util.List.copyOf(active.keySet())) remove(id, false);
        landed.clear();
    }

    /** Plana para onde o jogador olha, sem cair mais rápido que {@link #MAX_SINK}. */
    static void glide(Player p) {
        Vector look = p.getLocation().getDirection().setY(0);
        if (look.lengthSquared() < 1e-4) return;
        look.normalize().multiply(GLIDE_SPEED);
        p.setVelocity(new Vector(look.getX(), Math.max(p.getVelocity().getY(), -MAX_SINK), look.getZ()));
    }

    /** Vira o glider para onde o jogador olha, com um balanço leve (interpolado pelo cliente). */
    private static void sway(ItemDisplay d, int tick, float yaw) {
        try {
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(3);
            d.setTransformation(pose(tick, yaw));
        } catch (RuntimeException ignored) {
            // ambiente sem interpolação
        }
    }

    /**
     * Pose do glider: o +Z do modelo aponta para o yaw do jogador (o display fica com yaw 0, então o giro vai aqui),
     * nariz um pouco para baixo e balanço lateral.
     */
    static Transformation pose(int tick, float yawDegrees) {
        float ax = (float) Math.toRadians(6 + 3 * Math.sin(tick * 0.09));
        float az = (float) Math.toRadians(5 * Math.cos(tick * 0.07));
        Quaternionf turn = new Quaternionf().rotateY((float) Math.toRadians(-yawDegrees)).rotateX(ax).rotateZ(az);
        return new Transformation(new Vector3f(), turn, new Vector3f(SCALE, SCALE, SCALE), new Quaternionf(MODEL_FLIP));
    }

    /** Para onde o +Z do modelo aponta com esta pose (já com a virada do cliente). */
    static Vector3f noseOf(Transformation t) {
        Vector3f nose = new Quaternionf(t.getRightRotation()).transform(new Vector3f(0, 0, 1));
        new Quaternionf(MODEL_FLIP).transform(nose); // a virada que o cliente aplica
        return new Quaternionf(t.getLeftRotation()).transform(nose);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
        Long at = landed.get(p.getUniqueId());
        if (active.containsKey(p.getUniqueId()) || (at != null && System.currentTimeMillis() - at < LANDING_GRACE_MS)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        remove(event.getPlayer().getUniqueId(), false);
        landed.remove(event.getPlayer().getUniqueId());
    }
}
