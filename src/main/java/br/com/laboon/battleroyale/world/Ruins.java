package br.com.laboon.battleroyale.world;

import org.bukkit.Material;
import org.bukkit.Tag;

import java.util.Random;

/**
 * Ruínas com baús do mapa do Battle Royale: casas, torres e altares na superfície e acampamentos de mineiro dentro das
 * cavernas. Constrói sobre qualquer {@link Blocks} (o pedaço do mundo que está sendo gerado, ou um terreno de teste) e
 * avisa cada baú colocado ao {@link ChestSink}.
 */
final class Ruins {

    /** Recebe a posição de cada baú construído. */
    @FunctionalInterface
    interface ChestSink {
        void chest(int x, int y, int z);
    }

    private static final Material[] WALL = {Material.STONE_BRICKS, Material.STONE_BRICKS, Material.MOSSY_STONE_BRICKS,
            Material.CRACKED_STONE_BRICKS, Material.COBBLESTONE, Material.MOSSY_COBBLESTONE};

    private final Blocks w;
    private final Random rnd;
    private final ChestSink sink;

    Ruins(Blocks blocks, Random random, ChestSink sink) {
        this.w = blocks;
        this.rnd = random;
        this.sink = sink;
    }

    /**
     * Ruína na superfície em (x, z): casa, torre ou altar. Não constrói (e devolve false) em cima de água, lava, gelo
     * ou num terreno inclinado demais.
     */
    boolean surface(int x, int z) {
        int top = w.surface(x, z);
        Material at = w.get(x, top, z);
        if (at == Material.WATER || at == Material.LAVA || Tag.ICE.isTagged(at)) return false;
        int g = w.ground(x, z);
        if (g <= w.minY() + 8) return false;
        if (Math.abs(w.ground(x + 4, z + 4) - g) > 4 || Math.abs(w.ground(x - 4, z - 4) - g) > 4
                || Math.abs(w.ground(x + 4, z - 4) - g) > 4 || Math.abs(w.ground(x - 4, z + 4) - g) > 4) return false;
        switch (rnd.nextInt(3)) {
            case 0 -> house(x, g, z);
            case 1 -> tower(x, g, z);
            default -> altar(x, g, z);
        }
        return true;
    }

    /** Casa em ruínas: piso de pedregulho, paredes quebradas com cantos de tronco e restos de telhado. */
    private void house(int x, int g, int z) {
        foundation(x, g, z, 3, Material.COBBLESTONE);
        int door = rnd.nextInt(4);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean edge = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                w.set(x + dx, g, z + dz, rnd.nextInt(3) == 0 ? Material.MOSSY_COBBLESTONE : Material.COBBLESTONE);
                if (!edge) {
                    if (rnd.nextInt(9) == 0) w.set(x + dx, g + 4, z + dz, Material.OAK_SLAB);
                    continue;
                }
                boolean doorway = switch (door) {
                    case 0 -> dz == -3 && dx == 0;
                    case 1 -> dz == 3 && dx == 0;
                    case 2 -> dx == -3 && dz == 0;
                    default -> dx == 3 && dz == 0;
                };
                int h = corner ? 4 + rnd.nextInt(2) : doorway ? 0 : rnd.nextInt(5);
                for (int y = 1; y <= h; y++) {
                    w.set(x + dx, g + y, z + dz, corner ? Material.OAK_LOG : WALL[rnd.nextInt(WALL.length)]);
                }
                if (!corner && h >= 2 && rnd.nextInt(4) == 0) w.set(x + dx, g + 2, z + dz, Material.AIR); // janela
            }
        }
        if (rnd.nextBoolean()) w.set(x + 2, g + 1, z + 2, Material.COBWEB);
        w.set(x - 2, g + 1, z - 2, Material.CRAFTING_TABLE);
        chest(x + (rnd.nextBoolean() ? 1 : -1), g + 1, z + (rnd.nextBoolean() ? 1 : -1));
    }

    /** Torre caída: anel de pedra com alturas irregulares, entulho em volta e baú no térreo. */
    private void tower(int x, int g, int z) {
        foundation(x, g, z, 3, Material.STONE_BRICKS);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > 3.4) continue;
                if (d <= 2.4) {
                    w.set(x + dx, g, z + dz, rnd.nextInt(4) == 0 ? Material.MOSSY_STONE_BRICKS : Material.STONE_BRICKS);
                    continue;
                }
                double angle = Math.atan2(dz, dx);
                int h = (int) Math.max(1, 3 + 6 * Math.sin(angle * 1.3 + 1) + rnd.nextInt(3));
                for (int y = 0; y <= h; y++) w.set(x + dx, g + y, z + dz, WALL[rnd.nextInt(WALL.length)]);
            }
        }
        w.set(x + 3, g + 1, z, Material.AIR);
        w.set(x + 3, g + 2, z, Material.AIR);
        for (int i = 0; i < 6; i++) {
            int ex = x + rnd.nextInt(11) - 5, ez = z + rnd.nextInt(11) - 5;
            if (Math.abs(ex - x) <= 3 && Math.abs(ez - z) <= 3) continue;
            int ey = w.ground(ex, ez);
            if (Math.abs(ey - g) <= 3) w.set(ex, ey + 1, ez, rnd.nextBoolean() ? Material.MOSSY_COBBLESTONE : Material.COBBLESTONE_SLAB);
        }
        w.set(x - 1, g + 1, z + 1, Material.COBWEB);
        chest(x, g + 1, z);
    }

    /** Altar: plataforma elevada com quatro pilares, lanternas e um ou dois baús. */
    private void altar(int x, int g, int z) {
        foundation(x, g, z, 3, Material.STONE_BRICKS);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean rim = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                w.set(x + dx, g, z + dz, rim ? Material.STONE_BRICKS : Material.POLISHED_ANDESITE);
                if (rim) w.set(x + dx, g + 1, z + dz, Material.STONE_BRICK_SLAB);
            }
        }
        for (int[] c : new int[][]{{2, 2}, {-2, 2}, {2, -2}, {-2, -2}}) {
            int h = 2 + rnd.nextInt(3);
            for (int y = 1; y <= h; y++) w.set(x + c[0], g + y, z + c[1], y == h ? Material.CHISELED_STONE_BRICKS : Material.STONE_BRICKS);
            if (rnd.nextInt(3) > 0) w.set(x + c[0], g + h + 1, z + c[1], Material.LANTERN);
        }
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) w.set(x + dx, g + 1, z + dz, Material.AIR);
        chest(x, g + 1, z);
        if (rnd.nextInt(3) == 0) chest(x + 1, g + 1, z);
    }

    /** Piso nivelado: limpa o que estiver em cima e preenche o vão até o chão (nada flutuando). */
    private void foundation(int x, int g, int z, int half, Material fill) {
        for (int dx = -half - 1; dx <= half + 1; dx++) {
            for (int dz = -half - 1; dz <= half + 1; dz++) {
                for (int y = g + 1; y <= g + 12 && y <= w.maxY(); y++) {
                    Material m = w.get(x + dx, y, z + dz);
                    if (m != Material.AIR) w.set(x + dx, y, z + dz, Material.AIR);
                }
                if (Math.abs(dx) > half || Math.abs(dz) > half) continue;
                for (int y = g - 1; y > g - 10 && y > w.minY(); y--) {
                    Material m = w.get(x + dx, y, z + dz);
                    if (m.isSolid() && !Tag.LEAVES.isTagged(m)) break;
                    w.set(x + dx, y, z + dz, fill);
                }
            }
        }
    }

    /** Acampamento de mineiro na primeira caverna (de cima para baixo) da coluna (x, z); false se não houver. */
    boolean cave(int x, int z) {
        int top = Math.min(w.ground(x, z) - 8, 50);
        for (int y = top; y > w.minY() + 6; y--) {
            if (!cave(x, y, z)) continue;
            camp(x, y, z);
            return true;
        }
        return false;
    }

    private boolean cave(int x, int y, int z) {
        Material floor = w.get(x, y - 1, z);
        if (!floor.isSolid() || floor == Material.BEDROCK) return false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy <= 2; dy++) {
                    Material m = w.get(x + dx, y + dy, z + dz);
                    if (m != Material.CAVE_AIR && m != Material.AIR) return false;
                }
                Material f = w.get(x + dx, y - 1, z + dz);
                if (f == Material.WATER || f == Material.LAVA || f.isAir()) return false;
            }
        }
        return true;
    }

    private void camp(int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) w.set(x + dx, y - 1, z + dz, Material.OAK_PLANKS);
        for (int dx : new int[]{-1, 1}) {
            w.set(x + dx, y, z - 1, Material.OAK_FENCE);
            w.set(x + dx, y + 1, z - 1, Material.OAK_FENCE);
        }
        w.set(x - 1, y + 2, z - 1, Material.OAK_PLANKS);
        w.set(x, y + 2, z - 1, Material.OAK_PLANKS);
        w.set(x + 1, y + 2, z - 1, Material.OAK_PLANKS);
        w.set(x + 1, y, z + 1, Material.LANTERN);
        w.set(x - 1, y, z + 1, rnd.nextBoolean() ? Material.RAIL : Material.COBWEB);
        chest(x, y, z);
    }

    private void chest(int x, int y, int z) {
        w.set(x, y, z, Material.CHEST);
        sink.chest(x, y, z);
    }
}
