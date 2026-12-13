package br.com.laboon.battleroyale.special;

import org.bukkit.Location;
import org.bukkit.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.world.WorldMock;

import static org.junit.jupiter.api.Assertions.*;

/** Pérola de superfície: só funciona a 10+ blocos abaixo do chão e leva para cima dele, na mesma coluna. */
class SurfacePearlTest {

    private WorldMock world;

    @BeforeEach
    void mock() {
        MockBukkit.mock();
        world = new WorldMock(Material.AIR, -64, 320, 0);
        // coluna de pedra até y=70 em (0,0), com uma caverna em y=40..41
        for (int y = -10; y <= 70; y++) world.getBlockAt(0, y, 0).setType(Material.STONE);
        world.getBlockAt(0, 40, 0).setType(Material.AIR);
        world.getBlockAt(0, 41, 0).setType(Material.AIR);
        for (int y = -10; y <= 64; y++) world.getBlockAt(5, y, 5).setType(Material.STONE);
        world.getBlockAt(5, 65, 5).setType(Material.LAVA);
    }

    @AfterEach
    void unmock() {
        MockBukkit.unmock();
    }

    @Test
    void deepInACaveGoesToTheTop() {
        Location from = new Location(world, 0.5, 40, 0.5, 33, 12);
        SurfacePearl.Target t = SurfacePearl.target(from);
        assertEquals(SurfacePearl.Result.OK, t.result());
        assertEquals(71, t.to().getY(), 1e-6, "em cima do último bloco");
        assertEquals(0.5, t.to().getX(), 1e-6);
        assertEquals(0.5, t.to().getZ(), 1e-6);
        assertEquals(33, t.to().getYaw(), 1e-6, "olhando para o mesmo lado");
        assertEquals(12, t.to().getPitch(), 1e-6);
    }

    @Test
    void lessThanTenBlocksDownDoesNothing() {
        assertEquals(SurfacePearl.Result.NOT_DEEP, SurfacePearl.target(new Location(world, 0.5, 61, 0.5)).result());
        assertEquals(SurfacePearl.Result.OK, SurfacePearl.target(new Location(world, 0.5, 60, 0.5)).result(), "exatamente 10");
    }

    @Test
    void lavaOnTopIsRefused() {
        assertEquals(SurfacePearl.Result.UNSAFE, SurfacePearl.target(new Location(world, 5.5, 30, 5.5)).result());
    }
}
