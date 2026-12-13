package br.com.laboon.battleroyale.special;

import org.bukkit.Location;
import org.bukkit.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.world.WorldMock;

import static org.junit.jupiter.api.Assertions.*;

/** Um tick de voo do glider: avança, desce devagar, para na parede e pousa em cima do chão ou na água. */
class GliderStepTest {

    private WorldMock world;

    @BeforeEach
    void mock() {
        MockBukkit.mock();
        world = new WorldMock(Material.AIR, -64, 320, 0);
        for (int x = -2; x <= 20; x++) for (int z = -2; z <= 2; z++) world.getBlockAt(x, 60, z).setType(Material.STONE);
        for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) world.loadChunk(cx, cz);
    }

    @AfterEach
    void unmock() {
        MockBukkit.unmock();
    }

    @Test
    void glidesForwardAndSinksSlowly() {
        Location feet = new Location(world, 0.5, 90, 0.5);
        double sink = 0;
        for (int i = 0; i < 20; i++) {
            Gliders.Step s = Gliders.step(feet, -90, sink); // leste
            assertFalse(s.landed());
            feet = s.feet();
            sink = s.sink();
        }
        assertEquals(0.5 + 20 * Gliders.GLIDE_SPEED, feet.getX(), 1e-6);
        assertEquals(0.5, feet.getZ(), 1e-6);
        assertTrue(sink <= Gliders.MAX_SINK + 1e-9);
        assertTrue(90 - feet.getY() < 20 * Gliders.MAX_SINK + 1e-6);
    }

    @Test
    void landsOnTopOfTheGround() {
        Location feet = new Location(world, 5.5, 61.1, 0.5);
        Gliders.Step s = Gliders.step(feet, 0, Gliders.MAX_SINK);
        assertTrue(s.landed());
        assertEquals(61.0, s.feet().getY(), 1e-6, "pés em cima da pedra");
    }

    @Test
    void landsInWater() {
        world.getBlockAt(5, 70, 2).setType(Material.WATER);
        Gliders.Step s = Gliders.step(new Location(world, 5.5, 70.5, 2.5), 180, Gliders.MAX_SINK);
        assertTrue(s.landed());
    }

    @Test
    void doesNotFlyIntoUnloadedChunks() {
        world.unloadChunk(2, 0);
        Gliders.Step s = Gliders.step(new Location(world, 31.9, 90, 0.5), -90, 0.1);
        assertEquals(31.9, s.feet().getX(), 1e-6, "não entra no chunk que não carregou");
    }

    @Test
    void stopsAtAWall() {
        for (int y = 61; y <= 80; y++) world.getBlockAt(3, y, 0).setType(Material.STONE);
        Location feet = new Location(world, 2.9, 70, 0.5);
        Gliders.Step s = Gliders.step(feet, -90, 0.1);
        assertFalse(s.landed());
        assertEquals(2.9, s.feet().getX(), 1e-6, "não atravessa a parede");
        assertTrue(s.feet().getY() < 70, "continua descendo");
    }
}
