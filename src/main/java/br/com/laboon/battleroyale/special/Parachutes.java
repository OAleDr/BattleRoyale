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

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Paraquedas 3D: um {@link ItemDisplay} com o modelo do resource pack montado no jogador (segue o jogador sem atraso),
 * queda lenta até tocar o chão ou a água, balanço suave e sem dano de queda no pouso.
 */
public final class Parachutes implements Listener {

    /** Escala do modelo (8 unidades do modelo por bloco). */
    private static final float SCALE = 2f;
    /** Segurança: o paraquedas some depois disso mesmo sem pousar. */
    private static final int MAX_TICKS = 20 * 90;
    /** Depois do pouso, mais um pouco sem dano de queda. */
    private static final long LANDING_GRACE_MS = 2500;

    private static Parachutes instance;

    private final Plugin plugin;
    private final Map<UUID, Chute> active = new ConcurrentHashMap<>();
    private final Map<UUID, Long> landed = new ConcurrentHashMap<>();

    private record Chute(ItemDisplay display, BukkitTask task) {}

    private Parachutes(Plugin plugin) {
        this.plugin = plugin;
    }

    public static void install(Plugin plugin) {
        instance = new Parachutes(plugin);
        Bukkit.getPluginManager().registerEvents(instance, plugin);
    }

    public static Optional<Parachutes> get() {
        return Optional.ofNullable(instance);
    }

    public boolean active(UUID player) {
        return active.containsKey(player);
    }

    /**
     * Abre o paraquedas no jogador (que já deve estar no ar).
     *
     * @param model modelo do item ({@code battleroyale:parachute})
     * @param color cor dos gomos ({@code null} = a padrão do modelo)
     */
    public void deploy(Player player, String model, Color color) {
        remove(player.getUniqueId(), false);
        player.setFallDistance(0);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, PotionEffect.INFINITE_DURATION, 0,
                false, false, true));
        ItemDisplay display = null;
        try {
            ItemStack item = new ItemStack(Material.PAPER);
            String[] key = model.split(":", 2);
            item.editMeta(meta -> meta.setItemModel(new NamespacedKey(key[0], key[1])));
            if (color != null) item.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(color));
            Location at = player.getLocation();
            display = at.getWorld().spawn(at, ItemDisplay.class, d -> {
                d.setItemStack(item);
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setTransformation(pose(0));
                d.setViewRange(4f);
                d.setPersistent(false);
            });
            player.addPassenger(display);
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().log(Level.FINE, "Modelo do paraquedas não criado (a queda lenta vale igual)", e);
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
                sway(shown, ticks[0]);
            }
            if (ticks[0] % 10 == 0) {
                p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 3.2, 0), 2, 0.8, 0.1, 0.8, 0.0);
            }
        }, 2L, 2L);
        active.put(id, new Chute(display, task));
    }

    /** Pouso: tira o paraquedas e a queda lenta. */
    public void land(Player p) {
        if (!active.containsKey(p.getUniqueId())) return;
        remove(p.getUniqueId(), true);
        p.playSound(p.getLocation(), Sound.BLOCK_WOOL_PLACE, 1f, 0.7f);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.2, 0), 12, 0.6, 0.1, 0.6, 0.02);
    }

    /** Tira o paraquedas sem efeitos (morte, saída, fim da sala). */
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

    /** Balanço leve do velame (interpolado pelo cliente). */
    private static void sway(ItemDisplay d, int tick) {
        try {
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(3);
            d.setTransformation(pose(tick));
        } catch (RuntimeException ignored) {
            // ambiente sem interpolação
        }
    }

    static Transformation pose(int tick) {
        float ax = (float) Math.toRadians(5 * Math.sin(tick * 0.09));
        float az = (float) Math.toRadians(4 * Math.cos(tick * 0.07));
        Quaternionf tilt = new Quaternionf().rotateX(ax).rotateZ(az);
        return new Transformation(new Vector3f(), tilt, new Vector3f(SCALE, SCALE, SCALE), new Quaternionf());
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
