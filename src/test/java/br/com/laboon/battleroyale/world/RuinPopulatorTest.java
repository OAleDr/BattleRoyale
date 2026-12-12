package br.com.laboon.battleroyale.world;

import org.bukkit.Material;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ruínas espalhadas chunk a chunk (como na geração do mundo) sobre o terreno em memória do {@link MapBuilderTest}:
 * baús dentro da borda redonda, longe da Cornucópia, fora do lago, com acampamentos nas cavernas e sempre iguais para a
 * mesma semente.
 */
class RuinPopulatorTest {

    static final int BORDER = 320;
    static final int KEEP_OUT = 62;

    @BeforeAll
    static void server() {
        MockBukkit.mock();
    }

    @AfterAll
    static void stop() {
        MockBukkit.unmock();
    }

    /** Roda o populador em todos os chunks da área e devolve os baús colocados. */
    static List<int[]> populate(MapBuilderTest.Terrain t, long seed, double surface, double cave, int[] built) {
        RuinPopulator pop = new RuinPopulator(BORDER, KEEP_OUT, surface, cave, new LazyChests());
        List<int[]> chests = new ArrayList<>();
        int r = BORDER / 16 + 1;
        for (int cx = -r; cx <= r; cx++) {
            for (int cz = -r; cz <= r; cz++) {
                int kind = pop.decorate(t, seed, cx, cz, (x, y, z) -> chests.add(new int[]{x, y, z}));
                if (built != null) built[kind]++;
            }
        }
        return chests;
    }

    @Test
    void ruinChestsStayInsideTheBorderAwayFromTheCenterAndTheLake() {
        MapBuilderTest.Terrain t = new MapBuilderTest.Terrain();
        int[] built = new int[3];
        List<int[]> chests = populate(t, 11, 12, 8, built);
        assertTrue(built[1] >= 10, "ruínas na superfície: " + built[1]);
        assertTrue(built[2] >= 3, "acampamentos nas cavernas: " + built[2]);
        int underground = 0;
        for (int[] c : chests) {
            assertEquals(Material.CHEST, t.get(c[0], c[1], c[2]), "baú no lugar");
            double d = Math.hypot(c[0], c[2]);
            assertTrue(d < BORDER, "baú fora da borda: " + d);
            assertTrue(d > KEEP_OUT - 16, "ruína em cima da Cornucópia: " + d);
            assertFalse(t.lake(c[0], c[2]) && c[1] <= 67, "ruína dentro do lago");
            if (c[1] < t.height(c[0], c[2]) - 6) underground++;
        }
        assertTrue(underground >= 1, "baús nas cavernas");
    }

    @Test
    void ruinsFitInsideTheirChunk() {
        MapBuilderTest.Terrain t = new MapBuilderTest.Terrain();
        RuinPopulator pop = new RuinPopulator(BORDER, KEEP_OUT, 100, 0, new LazyChests());
        for (int cx = 5; cx <= 12; cx++) {
            MapBuilderTest.Terrain probe = new MapBuilderTest.Terrain();
            pop.decorate(probe, 3, cx, 2, (x, y, z) -> {});
            for (long key : probe.changed.keySet()) {
                int x = (int) (key >> 38), z = (int) ((key >> 12) & 0x3FFFFFF);
                if (x >= 1 << 25) x -= 1 << 26;
                if (z >= 1 << 25) z -= 1 << 26;
                assertEquals(cx, x >> 4, "bloco da ruína fora do chunk (x " + x + ")");
                assertEquals(2, z >> 4, "bloco da ruína fora do chunk (z " + z + ")");
            }
        }
        assertTrue(t.changed.isEmpty());
    }

    @Test
    void sameSeedSameRuins() {
        List<int[]> a = populate(new MapBuilderTest.Terrain(), 99, 6, 4, null);
        List<int[]> b = populate(new MapBuilderTest.Terrain(), 99, 6, 4, null);
        assertEquals(a.stream().map(c -> c[0] + "," + c[1] + "," + c[2]).toList(),
                b.stream().map(c -> c[0] + "," + c[1] + "," + c[2]).toList());
        assertFalse(a.isEmpty());
    }

    @Test
    void lazyChestsAreTakenOnce() {
        LazyChests chests = new LazyChests();
        chests.add("w", 10, 64, -20);
        assertTrue(chests.contains("w", 10, 64, -20));
        assertTrue(chests.take("w", 10, 64, -20), "primeira abertura recebe o loot");
        assertFalse(chests.take("w", 10, 64, -20), "a segunda não");
        assertTrue(chests.contains("w", 10, 64, -20), "continua sendo baú do mapa");
        chests.forget("w");
        assertFalse(chests.contains("w", 10, 64, -20));
    }
}
