package br.com.laboon.battleroyale.special;

import br.com.laboon.battleroyale.config.Messages;
import org.bukkit.Bukkit;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bússola de minérios: procura o minério valioso mais "vantajoso" por perto (diamante vale mais que ferro, então um
 * diamante um pouco mais longe ganha de um ferro colado) e faz a agulha apontar para ele. A leitura do mundo é feita
 * em cópias dos chunks fora da thread principal.
 */
public final class OreCompass {

    /** Minérios procurados e o peso de cada um (maior = vale mais andar até ele). */
    public enum Ore {
        DIAMOND("diamond", 3.0, Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE),
        EMERALD("emerald", 2.5, Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE),
        GOLD("gold", 1.7, Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE),
        LAPIS("lapis", 1.35, Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE),
        REDSTONE("redstone", 1.25, Material.REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE),
        IRON("iron", 1.0, Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE);

        private final String key;
        private final double weight;
        private final Set<Material> blocks;

        Ore(String key, double weight, Material... blocks) {
            this.key = key;
            this.weight = weight;
            this.blocks = Set.of(blocks);
        }

        public String key() { return key; }
        public double weight() { return weight; }

        private static final Map<Material, Ore> BY_BLOCK = new HashMap<>();

        static {
            for (Ore o : values()) for (Material m : o.blocks) BY_BLOCK.put(m, o);
        }

        public static Optional<Ore> of(Material m) {
            return Optional.ofNullable(BY_BLOCK.get(m));
        }
    }

    public record Found(Ore ore, int x, int y, int z, double distance) {}

    /** Leitura de blocos (cópias de chunks no jogo; um mapa nos testes). */
    @FunctionalInterface
    public interface Blocks {
        Material type(int x, int y, int z);
    }

    public static final int RADIUS = 24;
    public static final int BELOW = 40;
    public static final int ABOVE = 12;
    private static final long COOLDOWN_MS = 3000;

    private final Plugin plugin;
    private final Map<UUID, Long> lastUse = new ConcurrentHashMap<>();

    public OreCompass(Plugin plugin) {
        this.plugin = plugin;
    }

    /** Melhor minério na caixa em volta de (px, py, pz): menor distância dividida pelo peso. */
    public static Optional<Found> nearest(Blocks blocks, int px, int py, int pz, int radius, int below, int above,
                                          int minY, int maxY) {
        Found best = null;
        double bestScore = Double.MAX_VALUE;
        int y0 = Math.max(minY, py - below), y1 = Math.min(maxY - 1, py + above);
        for (int x = px - radius; x <= px + radius; x++) {
            for (int z = pz - radius; z <= pz + radius; z++) {
                for (int y = y0; y <= y1; y++) {
                    Material m = blocks.type(x, y, z);
                    if (m == null) continue;
                    Optional<Ore> ore = Ore.of(m);
                    if (ore.isEmpty()) continue;
                    double d = Math.sqrt((double) (x - px) * (x - px) + (double) (y - py) * (y - py) + (double) (z - pz) * (z - pz));
                    double score = d / ore.get().weight();
                    if (score < bestScore) {
                        bestScore = score;
                        best = new Found(ore.get(), x, y, z, d);
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** Clique com a bússola: procura e aponta (resposta na barra de ação). */
    public void use(Player p, Messages messages) {
        long now = System.currentTimeMillis();
        Long last = lastUse.get(p.getUniqueId());
        if (last != null && now - last < COOLDOWN_MS) {
            messages.actionBar(p, "compass.wait");
            return;
        }
        lastUse.put(p.getUniqueId(), now);
        World world = p.getWorld();
        Location at = p.getLocation();
        int px = at.getBlockX(), py = at.getBlockY(), pz = at.getBlockZ();
        Map<Long, ChunkSnapshot> chunks = new HashMap<>();
        try {
            for (int cx = (px - RADIUS) >> 4; cx <= (px + RADIUS) >> 4; cx++) {
                for (int cz = (pz - RADIUS) >> 4; cz <= (pz + RADIUS) >> 4; cz++) {
                    if (!world.isChunkLoaded(cx, cz)) continue;
                    chunks.put(key(cx, cz), world.getChunkAt(cx, cz).getChunkSnapshot(false, false, false));
                }
            }
        } catch (RuntimeException e) {
            messages.actionBar(p, "compass.none");
            return;
        }
        int minY = world.getMinHeight(), maxY = world.getMaxHeight();
        UUID id = p.getUniqueId();
        p.playSound(at, Sound.ITEM_LODESTONE_COMPASS_LOCK, 0.7f, 1.4f);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Optional<Found> found = nearest((x, y, z) -> {
                ChunkSnapshot c = chunks.get(key(x >> 4, z >> 4));
                return c == null ? null : c.getBlockType(x & 15, y, z & 15);
            }, px, py, pz, RADIUS, BELOW, ABOVE, minY, maxY);
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player online = Bukkit.getPlayer(id);
                if (online == null || !online.isOnline() || !online.getWorld().equals(world)) return;
                show(online, found, messages);
            });
        });
    }

    private static void show(Player p, Optional<Found> found, Messages messages) {
        if (found.isEmpty()) {
            messages.actionBar(p, "compass.none");
            return;
        }
        Found f = found.get();
        Location target = new Location(p.getWorld(), f.x() + 0.5, f.y(), f.z() + 0.5);
        for (ItemStack item : p.getInventory().getContents()) {
            if (!SpecialItems.is(item, SpecialItems.ORE_COMPASS)) continue;
            item.editMeta(CompassMeta.class, meta -> {
                meta.setLodestone(target);
                meta.setLodestoneTracked(false);
            });
        }
        int dy = f.y() - p.getLocation().getBlockY();
        String height = dy > 1 ? messages.raw("compass.above").replace("<n>", String.valueOf(dy))
                : dy < -1 ? messages.raw("compass.below").replace("<n>", String.valueOf(-dy)) : messages.raw("compass.level");
        String line = messages.raw("compass.found").replace("<height>", height)
                .replace("<ore>", messages.raw("compass.ores." + f.ore().key()));
        p.sendActionBar(br.com.laboon.battleroyale.util.Text.parse(line,
                "distance", String.valueOf((int) Math.round(f.distance()))));
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xffffffffL);
    }

    public void forget(UUID id) {
        lastUse.remove(id);
    }
}
