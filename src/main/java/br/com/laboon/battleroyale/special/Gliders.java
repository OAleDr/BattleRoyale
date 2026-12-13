package br.com.laboon.battleroyale.special;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import io.papermc.paper.entity.TeleportFlag;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import net.kyori.adventure.key.Key;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Glider 3D. O jogador vai sentado num assento invisível ({@link ItemDisplay} vazio) que o plugin move a cada tick:
 * montado, o cliente não anima as pernas como se andasse no ar (o que acontecia quando o glider só empurrava o
 * jogador). O modelo escolhido nos cosméticos ({@link GearCosmetics}) vai montado no jogador, acima da cabeça.
 * <p>
 * O glider plana para onde o jogador olha, descendo devagar, até tocar o chão ou a água; para na frente de paredes e
 * não entra em chunk não carregado. Shift não solta o glider. Não há dano de queda no pouso.
 */
public final class Gliders implements Listener {

    /** Escala do modelo (8 unidades do modelo por bloco). */
    private static final float SCALE = 2f;
    /** Velocidade para a frente (blocos por tick) e descida máxima enquanto plana. */
    static final double GLIDE_SPEED = 0.3, MAX_SINK = 0.3;
    /** Quanto a descida aumenta por tick até {@link #MAX_SINK} (começa parado no ar). */
    static final double SINK_ACCEL = 0.02;
    /**
     * Altura do assento acima dos pés: o jogador montado fica 0,6 bloco abaixo do ponto de montaria
     * ({@code Avatar.DEFAULT_VEHICLE_ATTACHMENT}), e o ponto de montaria de um display (tamanho 0) é a própria posição.
     */
    static final double SEAT_HEIGHT = 0.6;
    /** O cliente desenha todo ItemDisplay virado 180°: girando de volta, o +Z do modelo aponta para a frente. */
    private static final Quaternionf MODEL_FLIP = new Quaternionf().rotateY((float) Math.PI);
    /** Segurança: o glider some depois disso mesmo sem pousar. */
    private static final int MAX_TICKS = 20 * 90;
    /** Depois do pouso, mais um pouco sem dano de queda. */
    private static final long LANDING_GRACE_MS = 2500;
    /** Longe assim do assento, o jogador foi teleportado: o glider acaba. */
    private static final double LOST_DISTANCE = 4;

    private static Gliders instance;

    private final Plugin plugin;
    private final Map<UUID, Chute> active = new ConcurrentHashMap<>();
    private final Map<UUID, Long> landed = new ConcurrentHashMap<>();

    /** Um glider em voo: assento, modelo, posição dos pés e descida atual. */
    private static final class Chute {
        final ItemDisplay seat;
        final ItemDisplay model;
        BukkitTask task;
        Location feet;
        double sink;
        int ticks;

        Chute(ItemDisplay seat, ItemDisplay model, Location feet) {
            this.seat = seat;
            this.model = model;
            this.feet = feet;
        }
    }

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

    /** Onde estão os pés de quem plana (para testes e efeitos). */
    public Optional<Location> position(UUID player) {
        Chute c = active.get(player);
        return c == null ? Optional.empty() : Optional.of(c.feet.clone());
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
        Location feet = player.getLocation();
        World world = feet.getWorld();
        ItemDisplay seat = world.spawn(seatAt(feet), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setViewRange(4f);
            try {
                d.setTeleportDuration(2); // o cliente desliza entre um tick e outro
            } catch (RuntimeException ignored) {
                // ambiente sem interpolação
            }
        });
        if (!seat.addPassenger(player)) {
            plugin.getLogger().fine("O jogador não montou no assento do glider; plana mesmo assim");
        }
        ItemDisplay display = null;
        try {
            ItemStack item = new ItemStack(Material.PAPER);
            item.editMeta(meta -> meta.setItemModel(new NamespacedKey(model.namespace(), model.value())));
            if (color != null) item.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(color));
            Location at = feet.clone();
            float yaw = at.getYaw();
            at.setYaw(0); // a direção vai na transformação (interpolada), não no corpo da entidade
            at.setPitch(0);
            display = world.spawn(at, ItemDisplay.class, d -> {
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
        player.playSound(feet, Sound.ITEM_ARMOR_EQUIP_ELYTRA, 1f, 0.8f);
        UUID id = player.getUniqueId();
        Chute chute = new Chute(seat, display, feet.clone());
        active.put(id, chute);
        chute.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(id, chute), 1L, 1L);
    }

    private void tick(UUID id, Chute c) {
        if (active.get(id) != c) return;
        c.ticks++;
        Player p = Bukkit.getPlayer(id);
        if (p == null || !p.isOnline() || p.isDead() || !c.seat.isValid()) {
            remove(id, false);
            return;
        }
        if (!c.seat.getPassengers().contains(p)) {
            // saiu do assento: teleporte de outro sistema (o glider acaba) ou algo que o derrubou (volta a sentar)
            if (!p.getWorld().equals(c.feet.getWorld()) || p.getLocation().distanceSquared(c.feet) > LOST_DISTANCE * LOST_DISTANCE) {
                remove(id, false);
                return;
            }
            c.seat.addPassenger(p);
        }
        if (c.ticks > MAX_TICKS) {
            land(p);
            return;
        }
        Step step = step(c.feet, p.getLocation().getYaw(), c.sink);
        c.sink = step.sink();
        c.feet = step.feet();
        if (step.landed()) {
            land(p);
            return;
        }
        Location seatAt = seatAt(c.feet);
        try {
            moveSeat(c.seat, seatAt);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.FINE, "Assento do glider não moveu", e);
        }
        if (c.model != null && c.model.isValid()) {
            if (!p.getPassengers().contains(c.model)) p.addPassenger(c.model);
            if (c.ticks % 2 == 0) sway(c.model, c.ticks, p.getLocation().getYaw());
        }
        try {
            afterMove.accept(p);
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().log(Level.FINE, "afterMove do glider falhou", e);
        }
        if (c.ticks % 10 == 0) {
            p.getWorld().spawnParticle(Particle.CLOUD, c.feet.clone().add(0, 3.2, 0), 2, 0.8, 0.1, 0.8, 0.0);
        }
    }

    /**
     * Chamado depois de mover o assento com o jogador montado. O servidor reenvia os passageiros do jogador e
     * apagaria o que só existe no cliente dele (as molduras do minimapa): quem tem algo assim remonta aqui.
     */
    private static volatile java.util.function.Consumer<Player> afterMove = p -> {};

    public static void afterMove(java.util.function.Consumer<Player> hook) {
        afterMove = hook == null ? p -> {} : hook;
    }

    @SuppressWarnings("removal") // sem a flag, versões do Paper anteriores à 1.21.11 recusam teleportar com passageiro
    private static void moveSeat(ItemDisplay seat, Location to) {
        seat.teleport(to, TeleportFlag.EntityState.RETAIN_PASSENGERS);
    }

    private static Location seatAt(Location feet) {
        return new Location(feet.getWorld(), feet.getX(), feet.getY() + SEAT_HEIGHT, feet.getZ(), 0, 0);
    }

    /** Resultado de um tick de voo: onde ficam os pés, a descida e se tocou o chão ou a água. */
    record Step(Location feet, double sink, boolean landed) {}

    /**
     * Um tick de voo a partir dos pés em {@code feet}: avança {@link #GLIDE_SPEED} para o yaw (sem atravessar
     * paredes nem entrar em chunk não carregado) e desce até {@link #MAX_SINK}. Tocar bloco sólido ou líquido pousa,
     * com os pés em cima dele.
     */
    static Step step(Location feet, float yaw, double sink) {
        World w = feet.getWorld();
        double s = Math.min(MAX_SINK, sink + SINK_ACCEL);
        double rad = Math.toRadians(yaw);
        double dx = -Math.sin(rad) * GLIDE_SPEED, dz = Math.cos(rad) * GLIDE_SPEED;
        double nx = feet.getX() + dx, nz = feet.getZ() + dz;
        if (blocked(w, nx, feet.getY(), nz)) {
            nx = feet.getX();
            nz = feet.getZ();
        }
        double ny = feet.getY() - s;
        if (ny <= w.getMinHeight()) {
            return new Step(new Location(w, nx, w.getMinHeight(), nz, feet.getYaw(), feet.getPitch()), s, true);
        }
        Block b = w.getBlockAt(floor(nx), floor(ny), floor(nz));
        if (b.isLiquid()) return new Step(new Location(w, nx, ny, nz), s, true);
        double top = top(b);
        if (!Double.isNaN(top) && ny <= top) return new Step(new Location(w, nx, top, nz), s, true);
        return new Step(new Location(w, nx, ny, nz), s, false);
    }

    /** O corpo (pés e cabeça) bateria num bloco sólido, ou o chunk à frente não está carregado. */
    private static boolean blocked(World w, double x, double y, double z) {
        int bx = floor(x), bz = floor(z);
        if (!w.isChunkLoaded(bx >> 4, bz >> 4)) return true;
        for (int dy = 0; dy <= 1; dy++) {
            Block b = w.getBlockAt(bx, floor(y) + dy, bz);
            double top = top(b);
            if (!Double.isNaN(top) && top > y + 0.05) return true;
        }
        return false;
    }

    /** Altura do topo da colisão do bloco ({@code NaN} se dá para passar por ele). */
    private static double top(Block b) {
        boolean passable;
        try {
            passable = b.isPassable();
        } catch (RuntimeException e) { // ambiente sem colisão (ex.: testes)
            passable = !b.getType().isSolid();
        }
        if (passable) return Double.NaN;
        BoundingBox box;
        try {
            box = b.getBoundingBox();
        } catch (RuntimeException e) {
            return b.getY() + 1.0;
        }
        return box.getVolume() <= 0 ? b.getY() + 1.0 : box.getMaxY();
    }

    private static int floor(double v) {
        return (int) Math.floor(v);
    }

    /** Pouso: tira o glider e põe os pés no chão. */
    public void land(Player p) {
        Chute c = active.get(p.getUniqueId());
        if (c == null) return;
        Location feet = c.feet.clone();
        remove(p.getUniqueId(), true);
        Location at = p.getLocation();
        feet.setYaw(at.getYaw());
        feet.setPitch(at.getPitch());
        p.teleport(feet);
        p.setFallDistance(0);
        p.playSound(feet, Sound.BLOCK_WOOL_PLACE, 1f, 0.7f);
        p.getWorld().spawnParticle(Particle.CLOUD, feet.clone().add(0, 0.2, 0), 12, 0.6, 0.1, 0.6, 0.02);
    }

    /** Tira o glider sem efeitos (morte, saída, fim da sala). */
    public void remove(UUID id, boolean landedNow) {
        Chute c = active.remove(id);
        if (c == null) return;
        if (c.task != null) c.task.cancel();
        if (c.model != null) {
            Entity vehicle = c.model.getVehicle();
            if (vehicle != null) vehicle.removePassenger(c.model);
            c.model.remove();
        }
        Player p = Bukkit.getPlayer(id);
        if (p != null) c.seat.removePassenger(p);
        c.seat.remove();
        if (p != null) p.setFallDistance(0);
        if (landedNow) landed.put(id, System.currentTimeMillis());
    }

    public void removeAll() {
        for (UUID id : java.util.List.copyOf(active.keySet())) remove(id, false);
        landed.clear();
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

    /** Shift não solta o glider (teleporte e morte soltam: esses não podem ser cancelados). */
    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player p) || !event.isCancellable()) return;
        Chute c = active.get(p.getUniqueId());
        if (c != null && event.getDismounted().equals(c.seat)) event.setCancelled(true);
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
