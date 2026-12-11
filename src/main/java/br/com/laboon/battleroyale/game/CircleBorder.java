package br.com.laboon.battleroyale.game;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Player;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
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

    /**
     * Largura e altura de cada painel (blocos) e quantos aparecem em volta do jogador. A textura de cada quadro tem a
     * mesma proporção do painel (1:4), então as faixas saem em 45° sem esticar.
     */
    static final double PANEL_WIDTH = 4, PANEL_HEIGHT = 16;
    static final int COLUMNS = 21, ROWS = 3;
    /** A parede aparece a até esta distância da borda (dentro ou fora). */
    static final double VIEW = 40;
    /** Folga entre o círculo e a borda quadrada do Minecraft (longe o bastante para não aparecer). */
    static final double VANILLA_MARGIN = 192;
    static final int SHRINKING = 0xFF2B2B, STATIC = 0x45EAFF;
    private static final int STEP_TICKS = 2;
    /** A parede é redesenhada a cada meio segundo, com movimento suave entre as posições. */
    private static final int DRAW_TICKS = 10;

    private final Plugin plugin;
    private final Supplier<World> world;
    private final Supplier<Collection<Player>> viewers;
    private final Supplier<Collection<Player>> victims;
    private final NamespacedKey model;

    private double cx, cz;
    /** Raio quando não há plano de fechamento (parada). */
    private double resting = 1;
    /**
     * Plano de fechamento: pontos (tick, raio) ligados por retas. Entre dois pontos de raios diferentes a borda anda;
     * entre dois de raio igual, fica parada (pausa entre etapas). Fora do plano vale o último raio.
     */
    private long[] planTicks = new long[0];
    private double[] planRadii = new double[0];
    private int stages;
    private long tick;
    private double damage = 1, buffer = 1;
    private boolean active;
    private boolean visuals = true;
    private final Map<UUID, Map<Long, TextDisplay>> panels = new HashMap<>();
    /** De que lado da parede cada jogador estava no último desenho (o painel de texto só aparece de frente). */
    private final Map<UUID, Boolean> insideOf = new HashMap<>();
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
        resting = Math.max(1, radius);
        clearPlan();
        this.damage = Math.max(0, damage);
        this.buffer = Math.max(0, buffer);
        active = true;
        vanilla(radius);
        if (task == null) task = Bukkit.getScheduler().runTaskTimer(plugin, this::step, STEP_TICKS, STEP_TICKS);
    }

    /** Começa a fechar do raio atual até {@code radius} em {@code seconds}, sem parar (deathmatch). */
    public void shrink(double radius, int seconds) {
        shrinkStaged(radius, seconds, 1, 0);
    }

    /**
     * Fecha do raio atual até {@code radius} em {@code stages} etapas iguais, parando {@code pauseSeconds} entre uma e
     * outra; o tempo total (pausas incluídas) é {@code seconds}. Se as pausas não couberem, encurta as pausas (cada
     * etapa anda pelo menos 10 s).
     */
    public void shrinkStaged(double radius, int seconds, int stages, int pauseSeconds) {
        double start = radius(), end = Math.max(1, radius);
        int n = Math.max(1, stages);
        long total = Math.max(1, seconds) * 20L;
        long pause = n > 1 ? Math.max(0, pauseSeconds) * 20L : 0;
        long minMove = Math.min(200, total / (2L * n));
        if (total - pause * (n - 1) < minMove * n) pause = n > 1 ? Math.max(0, (total - minMove * n) / (n - 1)) : 0;
        long move = Math.max(1, (total - pause * (n - 1)) / n);
        long[] ticks = new long[1 + n + (pause > 0 ? n - 1 : 0)];
        double[] radii = new double[ticks.length];
        int i = 0;
        long t = tick;
        ticks[i] = t;
        radii[i++] = start;
        for (int stage = 1; stage <= n; stage++) {
            double r = start + (end - start) * stage / n;
            t += move;
            ticks[i] = t;
            radii[i++] = r;
            if (stage < n && pause > 0) {
                t += pause;
                ticks[i] = t;
                radii[i++] = r;
            }
        }
        planTicks = ticks;
        planRadii = radii;
        this.stages = n;
        resting = end;
    }

    /** Para onde está (fim da partida). */
    public void freeze() {
        resting = radius();
        clearPlan();
    }

    private void clearPlan() {
        planTicks = new long[0];
        planRadii = new double[0];
        stages = 0;
    }

    /** Trecho do plano em que o relógio está (-1 antes do plano ou depois dele). */
    private int segment() {
        for (int i = 0; i + 1 < planTicks.length; i++) {
            if (tick >= planTicks[i] && tick < planTicks[i + 1]) return i;
        }
        return -1;
    }

    private boolean moving(int segment) {
        return Math.abs(planRadii[segment + 1] - planRadii[segment]) > 1e-6;
    }

    /**
     * Raio para onde a borda está indo: o fim da etapa atual enquanto anda; durante a pausa, o fim da próxima etapa
     * (o círculo que o minimapa mostra); parada e sem plano, o raio atual.
     */
    public double targetRadius() {
        int seg = segment();
        if (seg < 0) return planTicks.length > 0 && tick < planTicks[0] ? planRadii[1] : radius();
        for (int i = seg; i + 1 < planTicks.length; i++) {
            if (moving(i)) return planRadii[i + 1];
        }
        return radius();
    }

    public double radius() {
        if (planTicks.length == 0) return resting;
        if (tick <= planTicks[0]) return planRadii[0];
        int seg = segment();
        if (seg < 0) return planRadii[planRadii.length - 1];
        double t = (tick - planTicks[seg]) / (double) Math.max(1, planTicks[seg + 1] - planTicks[seg]);
        return planRadii[seg] + (planRadii[seg + 1] - planRadii[seg]) * t;
    }

    public boolean shrinking() {
        int seg = segment();
        return seg >= 0 && moving(seg);
    }

    /** Parada entre duas etapas (ainda vai fechar de novo). */
    public boolean paused() {
        int seg = segment();
        return seg >= 0 && !moving(seg);
    }

    /** Em quantas etapas a borda fecha agora (0 sem plano). */
    public int stages() {
        return stages;
    }

    /** Etapa atual (1..stages) enquanto anda; na pausa, a próxima; 0 sem plano ou depois do fim. */
    public int stage() {
        int seg = segment();
        if (seg < 0) return 0;
        int stage = 0;
        for (int i = 0; i <= seg; i++) if (moving(i)) stage++;
        return moving(seg) ? stage : stage + 1;
    }

    /** Segundos até a borda mudar (parar ou voltar a andar); 0 sem plano. */
    public int secondsToChange() {
        int seg = segment();
        return seg < 0 ? 0 : (int) Math.ceil((planTicks[seg + 1] - tick) / 20.0);
    }

    /** Quanto falta do trecho atual (1 = começando, 0 = acabando), para a barra. */
    public float segmentLeft() {
        int seg = segment();
        if (seg < 0) return 0f;
        return (float) ((planTicks[seg + 1] - tick) / (double) Math.max(1, planTicks[seg + 1] - planTicks[seg]));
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
                // mesmo tipo de dano da borda do Minecraft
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
            if (!seen.contains(id)) {
                remove(id);
                insideOf.remove(id);
            }
        }
    }

    private void place(Player p, World w, double r, Location at, Color color) {
        // o painel é texto (cor exata, sem a sombra que o jogo põe nos modelos de item) e só aparece de frente:
        // vira para o lado em que o jogador está; trocou de lado, os painéis dele são refeitos virados
        boolean inside = outside(at) <= 0;
        Boolean before = insideOf.put(p.getUniqueId(), inside);
        if (before != null && before != inside) remove(p.getUniqueId());
        // em volta do círculo inteiro cabem n painéis; com raio pequeno, mostra o anel todo
        int around = Math.max(6, (int) Math.ceil(2 * Math.PI * r / PANEL_WIDTH));
        int columns = Math.min(COLUMNS, around);
        double step = 2 * Math.PI / around;
        double width = 2 * r * Math.sin(step / 2) + 0.02;
        double angle = Math.atan2(at.getZ() - cz, at.getX() - cx);
        long base = Math.round(angle / step);
        long row0 = (long) Math.floor(at.getY() / PANEL_HEIGHT) - ROWS / 2;
        // cada painel tem um lugar fixo na parede (coluna, linha): andando ao lado dela, só os das pontas mudam
        Map<Long, TextDisplay> pool = panels.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>());
        java.util.Set<Long> keep = new java.util.HashSet<>();
        for (int c = 0; c < columns; c++) {
            long k = Math.floorMod(columns == around ? c : base + c - columns / 2, (long) around);
            double theta = k * step;
            double x = cx + Math.cos(theta) * r, z = cz + Math.sin(theta) * r;
            // o painel fica no plano tangente; a frente do texto (eixo z) aponta para fora do círculo ou, para quem
            // está dentro, para o centro
            float yaw = facing(theta, inside);
            // a entidade fica no pé do painel e o glifo sobe dali: a caixa de visibilidade do jogo (largura × altura a
            // partir do pé) cobre o painel inteiro e ele não some de perto, nem embaixo da terra
            Transformation tf = new Transformation(new Vector3f(), new Quaternionf().rotateY(yaw),
                    new Vector3f((float) (width / GLYPH_WIDTH), (float) (PANEL_HEIGHT / GLYPH_HEIGHT), 1f), new Quaternionf());
            for (int row = 0; row < ROWS; row++) {
                long rowIndex = row0 + row;
                // embaixo da terra (ou acima do céu do mundo) só aparece onde há algo para ver
                if (!visible(w, k, rowIndex, theta, step / 2, r)) continue;
                long key = k * 4096 + (rowIndex + 2048);
                keep.add(key);
                Location spot = new Location(w, x, rowIndex * PANEL_HEIGHT, z);
                TextDisplay d = pool.get(key);
                if (d == null || !d.isValid()) {
                    d = spawn(p, spot);
                    pool.put(key, d);
                    d.setTransformation(tf);
                    d.setDisplayWidth((float) width + 1f);
                    d.setDisplayHeight((float) PANEL_HEIGHT);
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
    static final int VISIBILITY_TTL = 40;
    public static final int VISIBILITY_TTL_FOR_TESTS = VISIBILITY_TTL;
    /** Pontos amostrados ao longo de cada painel: um a cada meio bloco (um túnel de 1 bloco não escapa). */
    private static final double SAMPLE_SPACING = 0.5;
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
        int samples = Math.max(3, (int) Math.ceil(2 * halfStep * r / SAMPLE_SPACING) + 1);
        for (int i = 0; i < samples; i++) {
            double a = theta + (-1 + 2.0 * i / (samples - 1)) * halfStep;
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

    /** Um bloco mudou em (x, z): se for perto da parede, esquece o que se sabia dali (aparece no próximo desenho). */
    public void blockChanged(World w, int x, int z) {
        if (!active || visibility.isEmpty() || !w.equals(world.get())) return;
        double off = Math.abs(Math.hypot(x + 0.5 - cx, z + 0.5 - cz) - radius());
        if (off <= 3) visibility.clear();
    }

    private void purgeCache() {
        visibility.values().removeIf(v -> tick - v[1] >= VISIBILITY_TTL);
    }

    /** Para os testes: tamanho do cache e blocos lidos até agora. */
    public int cacheSize() { return visibility.size(); }
    public long blockReads() { return blockReads; }

    /**
     * Giro (em y) do painel no ângulo {@code theta} do círculo: o texto só aparece de frente, e a frente (eixo z depois
     * do giro) aponta para fora do círculo ou, para quem está dentro, para o centro.
     */
    static float facing(double theta, boolean inside) {
        return (float) Math.atan2(Math.cos(theta), Math.sin(theta)) + (inside ? (float) Math.PI : 0f);
    }

    public static float facingForTests(double theta, boolean inside) { return facing(theta, inside); }

    /** O glifo da parede (fonte battleroyale:border) tem 64 × 256 px; no texto de uma entidade, 1 px = 1/40 de bloco. */
    static final double GLYPH_WIDTH = 64 / 40.0, GLYPH_HEIGHT = 256 / 40.0;
    private static final String GLYPH = "\ue000";
    public static final double GLYPH_HEIGHT_FOR_TESTS = GLYPH_HEIGHT;

    private TextDisplay spawn(Player owner, Location at) {
        TextDisplay d = at.getWorld().spawn(at, TextDisplay.class, e -> {
            e.setPersistent(false);
            try {
                e.setVisibleByDefault(false); // cada jogador vê só a parte dele
            } catch (RuntimeException ignored) {
                // servidor de teste: o painel fica visível para todos
            }
            e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            e.setDefaultBackground(false);
            e.setShadowed(false);
            e.setSeeThrough(false);
            e.setLineWidth(1000);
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

    private void tint(TextDisplay d, Color color) {
        Component text = Component.text(GLYPH).font(model).color(TextColor.color(color.asRGB()));
        if (!text.equals(d.text())) d.text(text);
    }

    private void remove(UUID id) {
        Map<Long, TextDisplay> pool = panels.remove(id);
        if (pool != null) pool.values().forEach(e -> { if (e.isValid()) e.remove(); });
    }

    private void clearPanels() {
        for (UUID id : List.copyOf(panels.keySet())) remove(id);
        insideOf.clear();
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
        Map<Long, TextDisplay> pool = panels.get(id);
        return pool == null ? 0 : pool.size();
    }
}
