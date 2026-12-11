package br.com.laboon.battleroyale.world;

import org.bukkit.Material;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.generator.WorldInfo;

import java.util.Map;
import java.util.Random;

/**
 * Veios de minério a mais em cada chunk (só troca pedra e ardósia, então aparece nas paredes das cavernas e nunca
 * no ar ou na água). A quantidade de cada minério vem do config ({@code world.extra-ores}).
 */
public final class OrePopulator extends BlockPopulator {

    /** Um minério: veios por chunk, tamanho do veio, faixa de altura e chance de o chunk ter o minério. */
    public record Vein(Material stone, Material deepslate, int perChunk, int size, int minY, int maxY, double chance) {}

    public record Settings(boolean enabled, java.util.List<Vein> veins) {
        public static Settings defaults() {
            return new Settings(true, java.util.List.of(
                    new Vein(Material.COAL_ORE, Material.DEEPSLATE_COAL_ORE, 6, 8, 0, 110, 1.0),
                    new Vein(Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE, 6, 6, -40, 72, 1.0),
                    new Vein(Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE, 2, 5, -55, 32, 0.8),
                    new Vein(Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE, 1, 5, -50, 30, 0.5),
                    new Vein(Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE, 1, 3, -60, 12, 0.25)));
        }
    }

    private static final Map<Material, Boolean> STONE = Map.of(
            Material.STONE, false, Material.ANDESITE, false, Material.DIORITE, false, Material.GRANITE, false,
            Material.DEEPSLATE, true, Material.TUFF, true);

    private final Settings settings;

    public OrePopulator(Settings settings) {
        this.settings = settings;
    }

    @Override
    public void populate(WorldInfo info, Random random, int chunkX, int chunkZ, LimitedRegion region) {
        int baseX = chunkX << 4, baseZ = chunkZ << 4;
        int minY = info.getMinHeight() + 2, maxY = info.getMaxHeight() - 2;
        for (Vein vein : settings.veins()) {
            if (vein.chance() < 1 && random.nextDouble() >= vein.chance()) continue;
            int lo = Math.max(minY, vein.minY()), hi = Math.min(maxY, vein.maxY());
            if (hi <= lo) continue;
            for (int n = 0; n < vein.perChunk(); n++) {
                int x = baseX + 1 + random.nextInt(14), z = baseZ + 1 + random.nextInt(14);
                int y = lo + random.nextInt(hi - lo + 1);
                for (int b = 0; b < vein.size(); b++) {
                    place(region, x, y, z, vein, baseX, baseZ, lo, hi);
                    switch (random.nextInt(6)) {
                        case 0 -> x++;
                        case 1 -> x--;
                        case 2 -> y++;
                        case 3 -> y--;
                        case 4 -> z++;
                        default -> z--;
                    }
                }
            }
        }
    }

    private static void place(LimitedRegion region, int x, int y, int z, Vein vein, int baseX, int baseZ, int lo, int hi) {
        // só dentro do próprio chunk: nunca escreve fora da área que o Paper liberou para este populador
        if (x < baseX || x > baseX + 15 || z < baseZ || z > baseZ + 15 || y < lo || y > hi) return;
        if (!region.isInRegion(x, y, z)) return;
        Boolean deep = STONE.get(region.getType(x, y, z));
        if (deep == null) return;
        region.setType(x, y, z, deep ? vein.deepslate() : vein.stone());
    }
}
