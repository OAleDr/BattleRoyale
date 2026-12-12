package br.com.laboon.battleroyale.world;

import br.com.laboon.battleroyale.loot.ChestType;
import br.com.laboon.battleroyale.map.BrMap;
import br.com.laboon.battleroyale.map.ChestPoint;
import br.com.laboon.battleroyale.map.Island;
import br.com.laboon.game.geometry.Coordinate;
import org.bukkit.Material;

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
 *     <li>(as <b>ruínas</b> e os <b>acampamentos</b> com baús surgem conforme o mapa é gerado: {@link RuinPopulator});</li>
 *     <li>constrói a <b>arena do deathmatch</b> flutuando longe da área de jogo.</li>
 * </ul>
 * Tudo é determinístico pela semente: a mesma semente gera o mesmo mapa (é o que os testes conferem).
 */
public final class MapBuilder {

    private static final Set<Material> SURFACE = Set.of(Material.GRASS_BLOCK, Material.SAND, Material.RED_SAND,
            Material.SNOW_BLOCK, Material.PODZOL, Material.MYCELIUM, Material.COARSE_DIRT, Material.MUD,
            Material.TERRACOTTA, Material.DIRT, Material.GRAVEL, Material.MOSS_BLOCK, Material.ROOTED_DIRT);

    private final Blocks w;
    private final WorldSettings s;
    private final Random rnd;
    private final List<ChestPoint> field = new ArrayList<>(); // baús das ruínas: gerados com o terreno (RuinPopulator)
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

    /** Quantos chunks em volta do centro precisam existir antes de {@link #build} (Cornucópia, jaulas e rampa). */
    public static int centerChunkRadius(WorldSettings s) {
        return Math.max(s.flatRadius() + 8, s.pregenRadius()) / 16 + 1;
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
