package br.com.laboon.battleroyale.world;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.generator.WorldInfo;

import java.util.Random;

/**
 * Espalha as ruínas pelo mapa enquanto cada chunk é gerado: em uma parte dos chunks dentro da borda, uma casa, torre ou
 * altar na superfície, ou um acampamento de mineiro numa caverna. A escolha depende só da semente e da posição do
 * chunk (o mesmo mundo sempre tem as mesmas ruínas). Nada é construído perto da Cornucópia.
 */
public final class RuinPopulator extends BlockPopulator {

    private final int borderRadius;
    private final int keepOut;
    private final double surfaceChance;
    private final double caveChance;
    private final LazyChests chests;

    /**
     * @param borderRadius raio da borda: ruínas só dentro dela (com folga)
     * @param keepOut      raio em volta do centro (0,0) sem ruínas (Cornucópia e jaulas)
     * @param surfacePer100 ruínas na superfície a cada 100 chunks
     * @param cavePer100    acampamentos nas cavernas a cada 100 chunks
     */
    public RuinPopulator(int borderRadius, int keepOut, double surfacePer100, double cavePer100, LazyChests chests) {
        this.borderRadius = borderRadius;
        this.keepOut = keepOut;
        this.surfaceChance = Math.max(0, Math.min(1, surfacePer100 / 100));
        this.caveChance = Math.max(0, Math.min(1, cavePer100 / 100));
        this.chests = chests;
    }

    @Override
    public void populate(WorldInfo info, Random random, int chunkX, int chunkZ, LimitedRegion region) {
        String world = info.getName();
        decorate(new RegionBlocks(region, info.getMinHeight(), info.getMaxHeight() - 1), info.getSeed(), chunkX, chunkZ,
                (x, y, z) -> chests.add(world, x, y, z));
    }

    /**
     * Decide e constrói a ruína do chunk (se houver). Separado do {@link #populate} para os testes rodarem sobre um
     * terreno em memória.
     *
     * @return o que foi construído: 0 nada, 1 ruína na superfície, 2 acampamento na caverna
     */
    int decorate(Blocks blocks, long seed, int chunkX, int chunkZ, Ruins.ChestSink sink) {
        int bx = (chunkX << 4) + 8, bz = (chunkZ << 4) + 8;
        long limit = borderRadius - 16L;
        if ((long) bx * bx + (long) bz * bz > limit * limit) return 0;
        if ((long) bx * bx + (long) bz * bz < (long) keepOut * keepOut) return 0;
        Random r = new Random(seed ^ (chunkX * 341873128712L) ^ (chunkZ * 132897987541L) ^ 0x5E3D_9A1BL);
        double roll = r.nextDouble();
        Ruins ruins = new Ruins(blocks, r, sink);
        if (roll < surfaceChance) {
            // até 3 lugares dentro do chunk (o meio do chunk deixa a ruína inteira dentro dele)
            for (int attempt = 0; attempt < 3; attempt++) {
                if (ruins.surface(bx + r.nextInt(5) - 2, bz + r.nextInt(5) - 2)) return 1;
            }
            return 0;
        }
        if (roll < surfaceChance + caveChance) {
            for (int attempt = 0; attempt < 6; attempt++) {
                if (ruins.cave(bx + r.nextInt(9) - 4, bz + r.nextInt(9) - 4)) return 2;
            }
        }
        return 0;
    }

    /** O pedaço do mundo em geração visto como {@link Blocks}; fora da região, lê ar e não escreve nada. */
    private record RegionBlocks(LimitedRegion region, int minY, int maxY) implements Blocks {

        @Override
        public Material get(int x, int y, int z) {
            return region.isInRegion(x, y, z) ? region.getType(x, y, z) : Material.AIR;
        }

        @Override
        public void set(int x, int y, int z, Material type) {
            if (region.isInRegion(x, y, z)) region.setType(x, y, z, type);
        }

        /** Como o heightmap MOTION_BLOCKING_NO_LEAVES (os heightmaps ainda não estão prontos durante a geração). */
        @Override
        public int surface(int x, int z) {
            for (int y = maxY; y > minY; y--) {
                Material m = get(x, y, z);
                if (m == Material.WATER || m == Material.LAVA || m.isSolid() && !Tag.LEAVES.isTagged(m)) return y;
            }
            return minY;
        }
    }
}
