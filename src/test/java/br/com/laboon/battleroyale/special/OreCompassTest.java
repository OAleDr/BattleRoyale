package br.com.laboon.battleroyale.special;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class OreCompassTest {

    private static OreCompass.Blocks world(Map<String, Material> blocks) {
        return (x, y, z) -> blocks.getOrDefault(x + "," + y + "," + z, Material.STONE);
    }

    @Test
    void diamondFurtherAwayBeatsCloseIron() {
        Map<String, Material> b = new HashMap<>();
        b.put("3,60,0", Material.IRON_ORE);
        b.put("7,58,0", Material.DEEPSLATE_DIAMOND_ORE);
        var f = OreCompass.nearest(world(b), 0, 60, 0, 10, 10, 5, -64, 320).orElseThrow();
        assertEquals(OreCompass.Ore.DIAMOND, f.ore());
        assertEquals(7, f.x());
        assertEquals(58, f.y());
    }

    @Test
    void closeIronWinsOverFarDiamond() {
        Map<String, Material> b = new HashMap<>();
        b.put("1,60,0", Material.IRON_ORE);
        b.put("9,60,0", Material.DIAMOND_ORE);
        assertEquals(OreCompass.Ore.IRON, OreCompass.nearest(world(b), 0, 60, 0, 10, 10, 5, -64, 320).orElseThrow().ore());
    }

    @Test
    void nothingFound() {
        assertTrue(OreCompass.nearest(world(Map.of()), 0, 60, 0, 6, 6, 6, -64, 320).isEmpty());
    }

    @Test
    void recipesAreConsistent() {
        for (Legendary l : Legendary.values()) {
            String[] shape = l.shape();
            for (String row : shape) {
                for (char c : row.toCharArray()) {
                    if (c != ' ') assertTrue(l.ingredients().containsKey(c), l.id() + " sem ingrediente '" + c + "'");
                }
            }
            assertFalse(l.cost().isEmpty(), l.id());
        }
    }
}
