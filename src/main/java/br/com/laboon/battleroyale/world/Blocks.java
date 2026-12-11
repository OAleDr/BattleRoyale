package br.com.laboon.battleroyale.world;

import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;

/**
 * Acesso mínimo aos blocos do mundo que o {@link MapBuilder} usa. No servidor é o próprio mundo da sala; nos testes,
 * um mundo em memória — assim a construção da Cornucópia, das ruínas e da arena é testada sem servidor.
 */
public interface Blocks {

    Material get(int x, int y, int z);

    void set(int x, int y, int z, Material type);

    int minY();

    int maxY();

    /** Bloco mais alto que segura um jogador (ignora folhas; água conta). */
    int surface(int x, int z);

    /** Chão natural da coluna: desce da superfície pulando água, troncos, plantas e neve fina. */
    default int ground(int x, int z) {
        int y = surface(x, z);
        for (int i = 0; i < 48 && y > minY(); i++, y--) {
            Material m = get(x, y, z);
            if (m.isSolid() && !Tag.LOGS.isTagged(m) && !Tag.LEAVES.isTagged(m) && m != Material.ICE
                    && m != Material.PACKED_ICE && m != Material.CACTUS && m != Material.BAMBOO
                    && !m.name().endsWith("_MUSHROOM_BLOCK") && m != Material.MUSHROOM_STEM) {
                return y;
            }
        }
        return y;
    }

    static Blocks of(World world) {
        return new Blocks() {
            @Override public Material get(int x, int y, int z) { return world.getBlockAt(x, y, z).getType(); }
            @Override public void set(int x, int y, int z, Material type) { world.getBlockAt(x, y, z).setType(type, false); }
            @Override public int minY() { return world.getMinHeight(); }
            @Override public int maxY() { return world.getMaxHeight() - 1; }
            @Override public int surface(int x, int z) { return world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES); }
        };
    }
}
