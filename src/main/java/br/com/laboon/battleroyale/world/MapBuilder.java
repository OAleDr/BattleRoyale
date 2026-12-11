package br.com.laboon.battleroyale.world;

import br.com.laboon.battleroyale.loot.ChestType;
import br.com.laboon.battleroyale.map.BrMap;
import br.com.laboon.battleroyale.map.ChestPoint;
import br.com.laboon.battleroyale.map.Island;
import br.com.laboon.game.geometry.Coordinate;
import org.bukkit.Material;
import org.bukkit.Tag;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Monta o mapa de uma partida em cima do terreno vanilla já gerado:
 * <ul>
 *     <li>aplaina o centro e constrói a <b>Cornucópia</b> (chifre dourado com os baús na frente);</li>
 *     <li>marca as <b>jaulas</b> num círculo em volta dela, viradas para o centro;</li>
 *     <li>espalha <b>ruínas</b> pela superfície (casa, torre e altar, com baús) e <b>acampamentos de mineiro</b>
 *     dentro das cavernas;</li>
 *     <li>constrói a <b>arena do deathmatch</b> flutuando longe da área de jogo.</li>
 * </ul>
 * Tudo é determinístico pela semente: a mesma semente gera o mesmo mapa (é o que os testes conferem).
 */
public final class MapBuilder {

    private static final Set<Material> SURFACE = Set.of(Material.GRASS_BLOCK, Material.SAND, Material.RED_SAND,
            Material.SNOW_BLOCK, Material.PODZOL, Material.MYCELIUM, Material.COARSE_DIRT, Material.MUD,
            Material.TERRACOTTA, Material.DIRT, Material.GRAVEL, Material.MOSS_BLOCK, Material.ROOTED_DIRT);
    private static final Material[] WALL = {Material.STONE_BRICKS, Material.STONE_BRICKS, Material.MOSSY_STONE_BRICKS,
            Material.CRACKED_STONE_BRICKS, Material.COBBLESTONE, Material.MOSSY_COBBLESTONE};

    private final Blocks w;
    private final WorldSettings s;
    private final Random rnd;
    private final List<int[]> taken = new ArrayList<>();
    private final List<ChestPoint> field = new ArrayList<>();
    private int cx;
    private int cz;

    public MapBuilder(Blocks blocks, WorldSettings settings, long seed) {
        this.w = blocks;
        this.s = settings;
        this.rnd = new Random(seed ^ 0x6A09E667F3BCC909L);
    }

    /**
     * Constrói tudo e devolve o mapa da sala.
     *
     * @param players  jogadores da sala (uma jaula para cada)
     * @param teamSize 1 no solo, 2 nas duplas (jaulas da dupla lado a lado)
     */
    public BrMap build(String worldName, long seed, int centerX, int centerZ, int players, int teamSize) {
        this.cx = centerX;
        this.cz = centerZ;
        int y0 = centerHeight();
        flatten(y0);
        List<ChestPoint> middle = cornucopia(y0);
        List<Island> islands = cages(y0, Math.max(teamSize, players - players % teamSize), teamSize);
        taken.add(new int[]{cx, cz, s.flatRadius() + 14});
        for (int i = 0; i < s.surfaceRuins(); i++) surfaceRuin();
        for (int i = 0; i < s.caveRuins(); i++) caveRuin();
        int dmX = cx + s.borderRadius() + s.deathmatchDistance();
        int dmY = Math.min(w.maxY() - 25, Math.max(140, y0 + 100)); // teto da arena (y+22) dentro do mundo
        List<Coordinate> dmSpawns = deathmatch(dmX, dmY, cz, Math.max(2, players));
        UUID id = UUID.nameUUIDFromBytes(("br-map:" + worldName).getBytes(StandardCharsets.UTF_8));
        return new BrMap(id, "aleatorio", "Aleatório", worldName, seed,
                new Coordinate(cx + 0.5, y0 + 42, cz + 0.5, 0, 0),
                new Coordinate(cx + 0.5, y0 + 20, cz + 0.5, 0, 50),
                new Coordinate(cx + 0.5, y0 + 1, cz + 0.5),
                s.borderRadius(), islands, middle, field,
                new Coordinate(dmX + 0.5, dmY + 1, cz + 0.5), s.deathmatchRadius(), dmSpawns);
    }

    /** Quantos chunks em volta do centro precisam existir antes de {@link #build} (área jogável + margem). */
    public static int playChunkRadius(WorldSettings s) {
        return (s.borderRadius() + s.pregenMargin()) / 16 + 1;
    }

    // ------------------------------------------------------------------ centro

    private int centerHeight() {
        int sum = 0, n = 0;
        for (int dx = -6; dx <= 6; dx += 3) {
            for (int dz = -6; dz <= 6; dz += 3) {
                sum += w.ground(cx + dx, cz + dz);
                n++;
            }
        }
        return Math.max(64, Math.min(w.maxY() - 80, Math.round(sum / (float) n)));
    }

    /** Disco plano no centro e uma rampa até o terreno natural (sem árvores nem água no meio). */
    private void flatten(int y0) {
        int flat = s.flatRadius(), ramp = 8, outer = flat + ramp;
        for (int x = -outer; x <= outer; x++) {
            for (int z = -outer; z <= outer; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > outer) continue;
                int wx = cx + x, wz = cz + z;
                int ground = w.ground(wx, wz);
                int target = d <= flat ? y0 : (int) Math.round(y0 + (ground - y0) * ((d - flat) / ramp));
                Material top = w.get(wx, ground, wz);
                if (!SURFACE.contains(top) || top == Material.DIRT) top = Material.GRASS_BLOCK;
                Material under = top == Material.SAND || top == Material.RED_SAND ? Material.SANDSTONE : Material.DIRT;
                for (int y = Math.min(ground, target) - 1; y < target; y++) {
                    if (y <= w.minY()) continue;
                    w.set(wx, y, wz, target - y <= 3 ? under : Material.STONE);
                }
                w.set(wx, target, wz, top);
                for (int y = target + 1; y <= target + 32 && y <= w.maxY(); y++) {
                    if (w.get(wx, y, wz) != Material.AIR) w.set(wx, y, wz, Material.AIR);
                }
            }
        }
    }

    // ------------------------------------------------------------------ Cornucópia

    private List<ChestPoint> cornucopia(int y0) {
        for (int x = -10; x <= 10; x++) {
            for (int z = -10; z <= 10; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > 9.5) continue;
                Material m;
                if (d <= 2.2) m = Material.CHISELED_QUARTZ_BLOCK;
                else if (d <= 3.2) m = Material.QUARTZ_BRICKS;
                else if (d > 5.5 && d <= 6.5) m = Material.YELLOW_TERRACOTTA;
                else if (d > 8.5) m = Material.POLISHED_DEEPSLATE;
                else m = rnd.nextInt(10) == 0 ? Material.CRACKED_STONE_BRICKS : Material.SMOOTH_STONE;
                w.set(cx + x, y0, cz + z, m);
            }
        }
        horn(y0);
        // lanternas nos quatro cantos da plataforma
        for (int[] c : new int[][]{{6, 6}, {-6, 6}, {6, -6}, {-6, -6}}) {
            w.set(cx + c[0], y0 + 1, cz + c[1], Material.POLISHED_DEEPSLATE_WALL);
            w.set(cx + c[0], y0 + 2, cz + c[1], Material.LANTERN);
        }
        List<ChestPoint> chests = new ArrayList<>();
        int total = s.cornucopiaChests();
        int inHorn = Math.min(3, total);
        for (int i = 0; i < inHorn; i++) chests.add(chest(cx - 1 + i, y0 + 1, cz - 3, ChestType.MIDDLE, chests.size() + 1));
        int ring = total - inHorn;
        for (int i = 0; i < ring; i++) {
            double a = ring == 1 ? Math.PI / 2 : Math.PI * i / (ring - 1); // meia-lua na frente da boca do chifre
            int x = cx + (int) Math.round(4.5 * Math.cos(a)), z = cz + (int) Math.round(4.5 * Math.sin(a)) + 1;
            if (w.get(x, y0 + 1, z) == Material.CHEST) z++;
            chests.add(chest(x, y0 + 1, z, ChestType.MIDDLE, chests.size() + 1));
        }
        return chests;
    }

    /** Chifre dourado deitado: boca virada para o centro (+Z), ponta subindo para trás (−Z). */
    private void horn(int y0) {
        int steps = 90;
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            double py = y0 + 3.6 + 7 * t * t, pz = cz - 1 - 11 * t;
            double r = 3.6 * (1 - t) + 0.7;
            double ty = 14 * t, tz = -11; // derivada do caminho
            double len = Math.sqrt(ty * ty + tz * tz);
            ty /= len;
            tz /= len;
            // vetor perpendicular ao caminho no plano YZ
            double uy = -tz, uz = ty;
            boolean band = (i / 9) % 2 == 1;
            Material shell = i < 3 ? Material.YELLOW_GLAZED_TERRACOTTA : band ? Material.ORANGE_TERRACOTTA : Material.YELLOW_CONCRETE;
            for (int k = 0; k < 64; k++) {
                double a = 2 * Math.PI * k / 64;
                for (double rr = Math.max(0, r - 0.6); rr <= r; rr += 0.3) {
                    double x = cx + 0.5 + rr * Math.cos(a);
                    double y = py + rr * Math.sin(a) * uy;
                    double z = pz + rr * Math.sin(a) * uz;
                    int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
                    if (by <= y0) continue;
                    w.set(bx, by, bz, shell);
                }
            }
        }
    }

    // ------------------------------------------------------------------ jaulas

    private List<Island> cages(int y0, int players, int teamSize) {
        double radius = Math.max(s.cageRadius(), players * 3.2 / (2 * Math.PI));
        radius = Math.min(radius, s.flatRadius() - 2);
        List<Island> islands = new ArrayList<>();
        for (int slot = 0; slot < players / teamSize; slot++) {
            List<Coordinate> spawns = new ArrayList<>();
            for (int k = 0; k < teamSize; k++) {
                int j = slot * teamSize + k;
                double a = 2 * Math.PI * j / players;
                int x = cx + (int) Math.round(radius * Math.cos(a)), z = cz + (int) Math.round(radius * Math.sin(a));
                float yaw = (float) Math.toDegrees(Math.atan2(-(cx - x), cz - z));
                spawns.add(new Coordinate(x + 0.5, y0 + 1, z + 0.5, yaw, 0));
                for (int y = y0 + 1; y <= y0 + 4; y++) w.set(x, y, z, Material.AIR);
            }
            islands.add(new Island(slot, spawns, List.of(), List.of()));
        }
        return islands;
    }

    // ------------------------------------------------------------------ ruínas da superfície

    private void surfaceRuin() {
        for (int attempt = 0; attempt < 40; attempt++) {
            int limit = s.borderRadius() - 12;
            int x = cx + rnd.nextInt(2 * limit + 1) - limit, z = cz + rnd.nextInt(2 * limit + 1) - limit;
            if (!free(x, z, 22)) continue;
            int top = w.surface(x, z);
            Material at = w.get(x, top, z);
            if (at == Material.WATER || at == Material.LAVA || Tag.ICE.isTagged(at)) continue;
            int g = w.ground(x, z);
            if (Math.abs(w.ground(x + 4, z + 4) - g) > 4 || Math.abs(w.ground(x - 4, z - 4) - g) > 4
                    || Math.abs(w.ground(x + 4, z - 4) - g) > 4 || Math.abs(w.ground(x - 4, z + 4) - g) > 4) continue;
            taken.add(new int[]{x, z, 22});
            switch (rnd.nextInt(3)) {
                case 0 -> house(x, g, z);
                case 1 -> tower(x, g, z);
                default -> altar(x, g, z);
            }
            return;
        }
    }

    private boolean free(int x, int z, int radius) {
        for (int[] t : taken) {
            long dx = t[0] - x, dz = t[1] - z, r = t[2] + radius;
            if (dx * dx + dz * dz < r * r) return false;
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
        field.add(chest(x + (rnd.nextBoolean() ? 1 : -1), g + 1, z + (rnd.nextBoolean() ? 1 : -1), ChestType.FIELD, field.size() + 1));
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
        field.add(chest(x, g + 1, z, ChestType.FIELD, field.size() + 1));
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
        field.add(chest(x, g + 1, z, ChestType.FIELD, field.size() + 1));
        if (rnd.nextInt(3) == 0) field.add(chest(x + 1, g + 1, z, ChestType.FIELD, field.size() + 1));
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

    // ------------------------------------------------------------------ cavernas

    /** Acampamento de mineiro numa caverna: piso de tábuas, escoras, trilho, teia e um baú. */
    private void caveRuin() {
        for (int attempt = 0; attempt < 60; attempt++) {
            int limit = s.borderRadius() - 10;
            int x = cx + rnd.nextInt(2 * limit + 1) - limit, z = cz + rnd.nextInt(2 * limit + 1) - limit;
            if (!free(x, z, 12)) continue;
            int top = Math.min(w.ground(x, z) - 8, 50);
            for (int y = top; y > w.minY() + 6; y--) {
                if (!cave(x, y, z)) continue;
                taken.add(new int[]{x, z, 12});
                camp(x, y, z);
                return;
            }
        }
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
        field.add(chest(x, y, z, ChestType.FIELD, field.size() + 1));
    }

    // ------------------------------------------------------------------ deathmatch

    /** Arena redonda flutuante, com parede, pilares de cobertura, teto e paredes invisíveis (barreira). */
    private List<Coordinate> deathmatch(int ax, int ay, int az, int players) {
        int r = s.deathmatchRadius();
        for (int x = -r - 3; x <= r + 3; x++) {
            for (int z = -r - 3; z <= r + 3; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > r + 2.5) continue;
                for (int y = ay + 1; y <= ay + 22; y++) w.set(ax + x, y, az + z, Material.AIR);
                if (d <= r) {
                    Material floor;
                    if (d <= 2.5) floor = Material.CHISELED_STONE_BRICKS;
                    else if (d > 9.5 && d <= 10.5) floor = Material.POLISHED_BLACKSTONE_BRICKS;
                    else floor = rnd.nextInt(6) == 0 ? Material.MOSSY_STONE_BRICKS
                            : rnd.nextInt(8) == 0 ? Material.CRACKED_STONE_BRICKS : Material.STONE_BRICKS;
                    w.set(ax + x, ay, az + z, floor);
                    int depth = (int) ((r - d) / 2) + 1;
                    for (int y = 1; y <= depth; y++) {
                        w.set(ax + x, ay - y, az + z, y == depth ? Material.COBBLESTONE : Material.STONE);
                    }
                } else {
                    // parede de 4 blocos e barreira até o teto
                    w.set(ax + x, ay, az + z, Material.STONE_BRICKS);
                    for (int y = 1; y <= 4; y++) w.set(ax + x, ay + y, az + z, Material.STONE_BRICKS);
                    for (int y = 5; y <= 21; y++) w.set(ax + x, ay + y, az + z, Material.BARRIER);
                }
                w.set(ax + x, ay + 22, az + z, Material.BARRIER);
            }
        }
        // pilares de cobertura
        for (int k = 0; k < 4; k++) {
            double a = Math.PI / 4 + k * Math.PI / 2;
            int px = ax + (int) Math.round(9 * Math.cos(a)), pz = az + (int) Math.round(9 * Math.sin(a));
            for (int dx = 0; dx <= 1; dx++) {
                for (int dz = 0; dz <= 1; dz++) {
                    for (int y = 1; y <= 3; y++) w.set(px + dx, ay + y, pz + dz, Material.MOSSY_STONE_BRICKS);
                }
            }
            w.set(px, ay + 4, pz, Material.LANTERN);
        }
        List<Coordinate> spawns = new ArrayList<>();
        double sr = r - 3;
        for (int i = 0; i < players; i++) {
            double a = 2 * Math.PI * i / players;
            int x = ax + (int) Math.round(sr * Math.cos(a)), z = az + (int) Math.round(sr * Math.sin(a));
            float yaw = (float) Math.toDegrees(Math.atan2(-(ax - x), az - z));
            spawns.add(new Coordinate(x + 0.5, ay + 1, z + 0.5, yaw, 0));
        }
        return spawns;
    }

    // ------------------------------------------------------------------ util

    private ChestPoint chest(int x, int y, int z, ChestType type, int n) {
        w.set(x, y, z, Material.CHEST);
        String id = (type == ChestType.MIDDLE ? "middle_chest_" : "field_chest_") + String.format("%02d", n);
        return new ChestPoint(id, x, y, z, type, -1);
    }
}
