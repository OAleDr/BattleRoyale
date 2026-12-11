package br.com.laboon.battleroyale.world;

import br.com.laboon.battleroyale.map.BrMap;
import br.com.laboon.battleroyale.map.ChestPoint;
import br.com.laboon.battleroyale.map.Island;
import br.com.laboon.game.geometry.Coordinate;
import org.bukkit.Material;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Construção do mapa sobre um terreno em memória com morros, um lago e cavernas: Cornucópia, jaulas, ruínas,
 * acampamentos nas cavernas e arena do deathmatch.
 */
class MapBuilderTest {

    /** As tags de blocos (Tag.LEAVES etc.) precisam de um servidor. */
    @BeforeAll
    static void server() {
        MockBukkit.mock();
    }

    @AfterAll
    static void stop() {
        MockBukkit.unmock();
    }


    /** Terreno sintético: morros suaves, um lago a leste do centro, árvores e cavernas. */
    static final class Terrain implements Blocks {
        final Map<Long, Material> changed = new HashMap<>();

        static long key(int x, int y, int z) {
            return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
        }

        int height(int x, int z) {
            return 70 + (int) Math.round(6 * Math.sin(x / 23.0) + 5 * Math.cos(z / 31.0) + 3 * Math.sin((x + z) / 11.0));
        }

        boolean lake(int x, int z) {
            int dx = x - 70, dz = z - 10;
            return dx * dx + dz * dz < 18 * 18;
        }

        boolean cave(int x, int y, int z) {
            // túneis horizontais em y 30-34 a cada 40 blocos
            return y >= 30 && y <= 34 && (Math.floorMod(x, 40) < 5 || Math.floorMod(z, 40) < 5);
        }

        Material natural(int x, int y, int z) {
            if (y <= minY()) return Material.BEDROCK;
            int h = height(x, z);
            if (lake(x, z)) {
                if (y <= 60) return y >= 58 ? Material.SAND : Material.STONE;
                return y <= 66 ? Material.WATER : Material.AIR;
            }
            if (y > h) {
                boolean tree = Math.floorMod(x * 7 + z * 13, 97) == 0;
                if (tree && y <= h + 4) return Material.OAK_LOG;
                if (tree && y <= h + 6) return Material.OAK_LEAVES;
                return Material.AIR;
            }
            if (cave(x, y, z)) return Material.AIR;
            if (y == h) return Material.GRASS_BLOCK;
            if (y > h - 4) return Material.DIRT;
            return y < 0 ? Material.DEEPSLATE : Material.STONE;
        }

        @Override public Material get(int x, int y, int z) {
            Material m = changed.get(key(x, y, z));
            return m != null ? m : natural(x, y, z);
        }

        @Override public void set(int x, int y, int z, Material type) {
            changed.put(key(x, y, z), type);
        }

        @Override public int minY() { return -64; }

        @Override public int maxY() { return 319; }

        @Override public int surface(int x, int z) {
            for (int y = maxY(); y > minY(); y--) {
                Material m = get(x, y, z);
                if (m != Material.AIR && m != Material.OAK_LEAVES) return y;
            }
            return minY();
        }
    }

    static WorldSettings settings() {
        return WorldSettings.DEFAULT;
    }

    static BrMap build(Terrain t, long seed, int players, int teamSize) {
        return new MapBuilder(t, settings(), seed).build("br_test", seed, 0, 0, players, teamSize);
    }

    @Test
    void cornucopiaHasItsChestsAndCagesSurroundIt() {
        Terrain t = new Terrain();
        BrMap map = build(t, 7, 24, 1);
        assertEquals(settings().cornucopiaChests(), map.middleChests().size());
        for (ChestPoint c : map.middleChests()) {
            assertEquals(Material.CHEST, t.get(c.x(), c.y(), c.z()), "baú da Cornucópia: " + c.id());
        }
        assertEquals(24, map.islands().size(), "uma jaula por jogador");
        Coordinate center = map.center();
        Set<String> spots = new HashSet<>();
        for (Island island : map.islands()) {
            for (Coordinate s : island.spawns()) {
                double d = Math.hypot(s.x() - center.x(), s.z() - center.z());
                assertTrue(d >= settings().cageRadius() - 0.5 && d <= settings().flatRadius(), "jaula fora do anel: " + d);
                int bx = (int) Math.floor(s.x()), by = (int) Math.floor(s.y()), bz = (int) Math.floor(s.z());
                assertTrue(t.get(bx, by - 1, bz).isSolid(), "chão sob a jaula");
                assertEquals(Material.AIR, t.get(bx, by, bz), "espaço livre na jaula");
                assertEquals(Material.AIR, t.get(bx, by + 1, bz));
                assertTrue(spots.add(bx + "," + bz), "duas jaulas no mesmo lugar");
                // olhando para a Cornucópia
                double yaw = Math.toRadians(s.yaw());
                double lookX = -Math.sin(yaw), lookZ = Math.cos(yaw);
                double toX = center.x() - s.x(), toZ = center.z() - s.z();
                assertTrue(lookX * toX + lookZ * toZ > 0, "jaula de costas para a Cornucópia");
            }
        }
    }

    @Test
    void ruinsAndCaveCampsHaveChestsInsideTheBorder() {
        Terrain t = new Terrain();
        BrMap map = build(t, 11, 12, 1);
        assertTrue(map.fieldChests().size() >= settings().surfaceRuins() / 2, "ruínas com baús: " + map.fieldChests().size());
        int underground = 0;
        for (ChestPoint c : map.fieldChests()) {
            assertEquals(Material.CHEST, t.get(c.x(), c.y(), c.z()), "baú: " + c.id());
            assertTrue(Math.abs(c.x()) < settings().borderRadius() && Math.abs(c.z()) < settings().borderRadius(),
                    "baú fora da borda: " + c.id());
            assertFalse(t.lake(c.x(), c.z()) && c.y() <= 67, "ruína dentro do lago: " + c.id());
            if (c.y() < t.height(c.x(), c.z()) - 6) underground++;
        }
        assertTrue(underground >= 1, "acampamentos nas cavernas");
        Set<String> ids = new HashSet<>();
        for (ChestPoint c : map.chests()) assertTrue(ids.add(c.id()), "id repetido: " + c.id());
    }

    @Test
    void deathmatchArenaIsEnclosedWithSolidFloor() {
        Terrain t = new Terrain();
        BrMap map = build(t, 3, 24, 1);
        Coordinate dm = map.deathmatchCenter();
        assertTrue(dm.x() > settings().borderRadius() + 100, "arena longe do mapa jogável");
        assertTrue(map.deathmatchSpawns().size() >= 24, "uma jaula do deathmatch para cada jogador possível");
        for (Coordinate s : map.deathmatchSpawns()) {
            int bx = (int) Math.floor(s.x()), by = (int) Math.floor(s.y()), bz = (int) Math.floor(s.z());
            assertTrue(t.get(bx, by - 1, bz).isSolid(), "chão sob o spawn do deathmatch");
            assertEquals(Material.AIR, t.get(bx, by, bz));
            assertTrue(map.inDeathmatchArena(bx, by, bz), "spawn dentro da arena");
        }
        // parede de barreira em volta (ninguém sai da arena)
        int y = (int) Math.floor(dm.y()) + 3;
        int edge = (int) Math.floor(dm.x()) + map.deathmatchRadius() + 1;
        boolean wall = false;
        for (int dx = -2; dx <= 2; dx++) {
            Material m = t.get(edge + dx, y, (int) Math.floor(dm.z()));
            if (m.isSolid() || m == Material.BARRIER) wall = true;
        }
        assertTrue(wall, "a arena tem parede");
    }

    @Test
    void sameSeedSameMap() {
        BrMap a = build(new Terrain(), 99, 12, 1), b = build(new Terrain(), 99, 12, 1);
        assertEquals(a.chests().stream().map(ChestPoint::id).toList(), b.chests().stream().map(ChestPoint::id).toList());
        assertEquals(a.fieldChests().stream().map(c -> c.x() + "," + c.y() + "," + c.z()).toList(),
                b.fieldChests().stream().map(c -> c.x() + "," + c.y() + "," + c.z()).toList());
    }

    @Test
    void duosShareACageSpot() {
        BrMap map = build(new Terrain(), 5, 24, 2);
        assertEquals(12, map.islands().size(), "12 duplas");
        for (Island island : map.islands()) {
            assertEquals(2, island.spawns().size(), "dois lugares por dupla");
            Coordinate a = island.spawns().get(0), b = island.spawns().get(1);
            assertTrue(Math.hypot(a.x() - b.x(), a.z() - b.z()) <= 5, "a dupla começa lado a lado");
        }
        List<Coordinate> all = map.islands().stream().flatMap(i -> i.spawns().stream()).toList();
        assertEquals(24, all.size());
    }
}
