package br.com.laboon.battleroyale.game;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Borda redonda da partida (a do Minecraft é sempre quadrada).
 * <p>
 * O círculo tem centro, raio e pode encolher até outro raio num tempo dado. Quem fica fora (além da folga) leva dano
 * a cada segundo, proporcional à distância, como na borda do jogo. A parede é desenhada com painéis 3D
 * ({@code item_display} com o modelo {@code battleroyale:border}: faixas diagonais animadas, vermelhas quando a borda
 * fecha e ciano quando está parada), só para cada jogador perto dela e só no trecho em volta dele.
 * <p>
 * A borda do Minecraft continua existindo, bem mais larga e sem dano, só como limite do mundo gerado.
 */
public final class CircleBorder {

    /** Largura e altura de cada painel (blocos) e quantos aparecem em volta do jogador. */
    static final double PANEL_WIDTH = 4, PANEL_HEIGHT = 16;
    static final int COLUMNS = 21, ROWS = 3;
    /** A parede aparece a até esta distância da borda (dentro ou fora). */
    static final double VIEW = 40;
    /** Folga entre o círculo e a borda quadrada do Minecraft (longe o bastante para não aparecer). */
    static final double VANILLA_MARGIN = 192;
    static final int SHRINKING = 0xFF3F4A, STATIC = 0x3FD8E8;
    private static final int STEP_TICKS = 2;
    /** A parede é redesenhada a cada meio segundo, com movimento suave entre as posições. */
    private static final int DRAW_TICKS = 10;

    private final Plugin plugin;
    private final Supplier<World> world;
    private final Supplier<Collection<Player>> viewers;
    private final Supplier<Collection<Player>> victims;
    private final NamespacedKey model;

    private double cx, cz;
    private double from, to;
    private long startTick, durationTicks;
    private long tick;
    private double damage = 1, buffer = 1;
    private boolean active;
    private boolean visuals = true;
    private final Map<UUID, Map<Long, ItemDisplay>> panels = new HashMap<>();
    private BukkitTask task;

    public CircleBorder(Plugin plugin, NamespacedKey model, Supplier<World> world, Supplier<Collection<Player>> viewers,
                        Supplier<Collection<Player>> victims) {
        this.plugin = plugin;
        this.model = model;
        this.world = world;
        this.viewers = viewers;
        this.victims = victims;
    }

    // ------------------------------------------------------------------ estado

    /** Liga a borda parada em (x, z) com o raio dado. */
    public void set(double x, double z, double radius, double damage, double buffer) {
        cx = x;
        cz = z;
        from = to = Math.max(1, radius);
        durationTicks = 0;
        this.damage = Math.max(0, damage);
        this.buffer = Math.max(0, buffer);
        active = true;
        vanilla(radius);
        if (task == null) task = Bukkit.getScheduler().runTaskTimer(plugin, this::step, STEP_TICKS, STEP_TICKS);
    }

    /** Começa a fechar do raio atual até {@code radius} em {@code seconds}. */
    public void shrink(double radius, int seconds) {
        from = radius();
        to = Math.max(1, radius);
        startTick = tick;
        durationTicks = Math.max(1, seconds) * 20L;
    }

    /** Para onde está (fim da partida). */
    public void freeze() {
        from = to = radius();
        durationTicks = 0;
    }

    /** Raio para onde a borda está fechando (igual ao atual quando parada). */
    public double targetRadius() {
        return to;
    }

    public double radius() {
        if (durationTicks <= 0) return to;
        double t = Math.min(1, Math.max(0, (tick - startTick) / (double) durationTicks));
        return from + (to - from) * t;
    }

    public boolean shrinking() {
        return durationTicks > 0 && tick - startTick < durationTicks && Math.abs(to - from) > 1e-6;
    }

    public boolean active() {
        return active;
    }

    public double centerX() { return cx; }
    public double centerZ() { return cz; }

    /** Distância (em blocos) além da borda; negativa = dentro. */
    public double outside(Location at) {
        return Math.hypot(at.getX() - cx, at.getZ() - cz) - radius();
    }

    public boolean inside(double x, double z) {
        return Math.hypot(x - cx, z - cz) <= radius();
    }

    // ------------------------------------------------------------------ relógio

    private void step() {
        tick += STEP_TICKS;
        if (!active) return;
        try {
            if (tick % 20 == 0) hurt();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Borda redonda: dano", e);
        }
        if (tick % DRAW_TICKS == 0 && visuals) {
            try {
                draw();
            } catch (RuntimeException e) {
                // a borda continua valendo (dano e raio), só sem a parede
                plugin.getLogger().log(Level.WARNING, "Borda redonda: parede desligada", e);
                visuals = false;
                clearPanels();
            }
        }
    }

    /** Dano de quem está fora, como na borda do Minecraft: {@code dano × blocos além da folga}, no mínimo 1. */
    void hurt() {
        World w = world.get();
        if (w == null || damage <= 0) return;
        for (Player p : victims.get()) {
            if (!p.getWorld().equals(w)) continue;
            double beyond = outside(p.getLocation()) - buffer;
            if (beyond <= 0) continue;
            double amount = Math.max(1, Math.floor(beyond * damage));
            try {
                // mesmo tipo de dano da borda do Minecraft (o elmo do Battle Royale corta pela metade)
                p.damage(amount, DamageSource.builder(DamageType.OUTSIDE_BORDER).build());
            } catch (RuntimeException e) {
                p.damage(amount); // servidor de teste (MockBukkit) sem fontes de dano
            }
        }
    }

    // ------------------------------------------------------------------ parede

    private void draw() {
        World w = world.get();
        if (w == null) return;
        double r = radius();
        Color color = Color.fromRGB(shrinking() ? SHRINKING : STATIC);
        java.util.Set<UUID> seen = new java.util.HashSet<>();
        purgeCache();
        for (Player p : viewers.get()) {
            if (!p.getWorld().equals(w)) continue;
            Location at = p.getLocation();
            if (Math.abs(outside(at)) > VIEW) continue;
            seen.add(p.getUniqueId());
            place(p, w, r, at, color);
        }
        for (UUID id : List.copyOf(panels.keySet())) {
            if (!seen.contains(id)) remove(id);
        }
    }

    private void place(Player p, World w, double r, Location at, Color color) {
        // em volta do círculo inteiro cabem n painéis; com raio pequeno, mostra o anel todo
        int around = Math.max(6, (int) Math.ceil(2 * Math.PI * r / PANEL_WIDTH));
        int columns = Math.min(COLUMNS, around);
        double step = 2 * Math.PI / around;
        double width = 2 * r * Math.sin(step / 2) + 0.02;
        double angle = Math.atan2(at.getZ() - cz, at.getX() - cx);
        long base = Math.round(angle / step);
        long row0 = (long) Math.floor(at.getY() / PANEL_HEIGHT) - ROWS / 2;
        // cada painel tem um lugar fixo na parede (coluna, linha): andando ao lado dela, só os das pontas mudam
        Map<Long, ItemDisplay> pool = panels.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>());
        java.util.Set<Long> keep = new java.util.HashSet<>();
        for (int c = 0; c < columns; c++) {
            long k = Math.floorMod(columns == around ? c : base + c - columns / 2, (long) around);
            double theta = k * step;
            double x = cx + Math.cos(theta) * r, z = cz + Math.sin(theta) * r;
            // o painel fica no plano tangente: o eixo z do modelo aponta para fora do círculo
            float yaw = (float) Math.atan2(Math.cos(theta), Math.sin(theta));
            Transformation tf = new Transformation(new Vector3f(), new Quaternionf().rotateY(yaw),
                    new Vector3f((float) width, (float) PANEL_HEIGHT, 1f), new Quaternionf());
            for (int row = 0; row < ROWS; row++) {
                long rowIndex = row0 + row;
                // embaixo da terra (ou acima do céu do mundo) só aparece onde há algo para ver
                if (!visible(w, k, rowIndex, theta, step / 2, r)) continue;
                long key = k * 4096 + (rowIndex + 2048);
                keep.add(key);
                Location spot = new Location(w, x, rowIndex * PANEL_HEIGHT + PANEL_HEIGHT / 2, z);
                ItemDisplay d = pool.get(key);
                if (d == null || !d.isValid()) {
                    d = spawn(p, spot);
                    pool.put(key, d);
                    d.setTransformation(tf);
                } else {
                    if (d.getLocation().distanceSquared(spot) > 0.0004) d.teleport(spot);
                    if (!tf.equals(d.getTransformation())) d.setTransformation(tf);
                }
                tint(d, color);
            }
        }
        pool.entrySet().removeIf(e -> {
            if (keep.contains(e.getKey())) return false;
            if (e.getValue().isValid()) e.getValue().remove();
            return true;
        });
    }

    // ------------------------------------------------------------------ painéis enterrados

    /** Por quanto tempo vale a conta de "este painel tem ar" (blocos quebrados/colocados aparecem depois disso). */
    static final int VISIBILITY_TTL = 100;
    public static final int VISIBILITY_TTL_FOR_TESTS = VISIBILITY_TTL;
    /** Pontos amostrados ao longo de cada painel (as duas pontas e o meio). */
    private static final double[] SAMPLES = {-0.9, 0, 0.9};
    /** Cache compartilhado entre os jogadores: (coluna, linha, raio em quartos de bloco) → visível, quando foi calculado. */
    private final Map<Long, long[]> visibility = new HashMap<>();
    private long blockReads;

    /**
     * O painel tem pelo menos um bloco que não tapa a visão (ar, água, vidro, folhas...) em cima do círculo? Um painel
     * todo dentro de pedra nunca seria visto: não é criado. Só lê chunks já carregados (nunca carrega chunk).
     */
    boolean visible(World w, long column, long row, double theta, double halfStep, double r) {
        int y0 = (int) (row * PANEL_HEIGHT), y1 = (int) (y0 + PANEL_HEIGHT - 1);
        int min = w.getMinHeight(), max = w.getMaxHeight() - 1;
        if (y1 < min || y0 > max) return false;
        long key = ((column & 0xFFFFFL) << 40) | (((row + 2048) & 0xFFFL) << 28) | (Math.round(r * 4) & 0xFFFFFFFL);
        long[] cached = visibility.get(key);
        if (cached != null && tick - cached[1] < VISIBILITY_TTL) return cached[0] != 0;
        boolean open = false;
        int lastX = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE;
        for (double f : SAMPLES) {
            double a = theta + f * halfStep;
            int x = (int) Math.floor(cx + Math.cos(a) * r), z = (int) Math.floor(cz + Math.sin(a) * r);
            if (x == lastX && z == lastZ) continue;
            lastX = x;
            lastZ = z;
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            for (int y = Math.max(min, y0); y <= Math.min(max, y1) && !open; y++) {
                blockReads++;
                if (!w.getType(x, y, z).isOccluding()) open = true;
            }
            if (open) break;
        }
        visibility.put(key, new long[]{open ? 1 : 0, tick});
        return open;
    }

    private void purgeCache() {
        visibility.values().removeIf(v -> tick - v[1] >= VISIBILITY_TTL);
    }

    /** Para os testes: tamanho do cache e blocos lidos até agora. */
    public int cacheSize() { return visibility.size(); }
    public long blockReads() { return blockReads; }

    private ItemDisplay spawn(Player owner, Location at) {
        ItemDisplay d = at.getWorld().spawn(at, ItemDisplay.class, e -> {
            e.setPersistent(false);
            try {
                e.setVisibleByDefault(false); // cada jogador vê só a parte dele
            } catch (RuntimeException ignored) {
                // servidor de teste: o painel fica visível para todos
            }
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setViewRange(2f);
            e.setTeleportDuration(DRAW_TICKS);
            e.setInterpolationDuration(DRAW_TICKS);
        });
        try {
            owner.showEntity(plugin, d);
        } catch (RuntimeException ignored) {
            // servidor de teste
        }
        return d;
    }

    private void tint(ItemDisplay d, Color color) {
        ItemStack current = d.getItemStack();
        DyedItemColor dyed = current.getData(DataComponentTypes.DYED_COLOR);
        if (current.getType() == Material.PAPER && dyed != null && color.equals(dyed.color())) return;
        ItemStack item = new ItemStack(Material.PAPER);
        item.editMeta(meta -> meta.setItemModel(model));
        item.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(color));
        d.setItemStack(item);
    }

    private void remove(UUID id) {
        Map<Long, ItemDisplay> pool = panels.remove(id);
        if (pool != null) pool.values().forEach(e -> { if (e.isValid()) e.remove(); });
    }

    private void clearPanels() {
        for (UUID id : List.copyOf(panels.keySet())) remove(id);
    }

    /** A borda quadrada do Minecraft fica longe do círculo, sem dano: só limita o mundo. */
    private void vanilla(double radius) {
        World w = world.get();
        if (w == null) return;
        var b = w.getWorldBorder();
        b.setCenter(cx, cz);
        b.setSize((radius + VANILLA_MARGIN) * 2);
        b.setDamageAmount(0);
        b.setWarningDistance(0);
    }

    /** Desliga tudo (fim da sala). */
    public void stop() {
        active = false;
        if (task != null) task.cancel();
        task = null;
        clearPanels();
        visibility.clear();
    }

    /** Para os testes: quantos painéis cada jogador vê. */
    public int panelsOf(UUID id) {
        Map<Long, ItemDisplay> pool = panels.get(id);
        return pool == null ? 0 : pool.size();
    }
}
