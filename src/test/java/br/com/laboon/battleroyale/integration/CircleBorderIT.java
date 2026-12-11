package br.com.laboon.battleroyale.integration;

import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrPhase;
import br.com.laboon.battleroyale.game.CircleBorder;
import br.com.laboon.game.geometry.Coordinate;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.*;

/** Borda redonda: dano fora do círculo, encolhimento e a parede de faixas perto de quem chega nela. */
class CircleBorderIT extends BattleRoyaleTestBase {

    private Location at(BrGame g, double dx, double dz) {
        Coordinate c = g.map().center();
        World w = g.world();
        int x = (int) Math.floor(c.x() + dx), z = (int) Math.floor(c.z() + dz);
        return new Location(w, x + 0.5, w.getHighestBlockYAt(x, z) + 1, z + 0.5);
    }

    @Test
    void roundBorderHurtsOutsideAndShrinks() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 3, "Borda");
        startAndOpen(g);
        CircleBorder b = g.border();
        assertTrue(b.active(), "borda ligada quando as jaulas abrem");
        assertEquals(60, b.radius(), 1e-6);
        assertFalse(b.shrinking());
        // a borda do Minecraft fica longe e sem dano (só limita o mundo)
        assertEquals(0, g.world().getWorldBorder().getDamageAmount(), 1e-9);
        assertTrue(g.world().getWorldBorder().getSize() / 2 > 60 + 100);

        // canto do quadrado de 60: dentro da borda quadrada antiga, mas fora do círculo
        p[0].teleport(at(g, 50, 50));
        assertTrue(b.outside(p[0].getLocation()) > 5, "o canto fica fora do círculo");
        p[1].teleport(at(g, 0, 10));
        p[1].setHealth(20);
        p[0].setHealth(20);
        server.getScheduler().performTicks(41);
        assertTrue(p[0].getHealth() < 20, "dano fora da borda redonda");
        assertEquals(20, p[1].getHealth(), 1e-6, "sem dano dentro");

        // parede: quem está perto dela recebe os painéis de faixas
        var walls = g.world().getEntitiesByClass(ItemDisplay.class).stream().filter(ItemDisplay::isValid).toList();
        assertEquals(21 * 3, walls.size(), "21 colunas × 3 linhas de painéis perto do jogador");
        for (ItemDisplay d : walls) {
            double dist = Math.hypot(d.getLocation().getX() - b.centerX(), d.getLocation().getZ() - b.centerZ());
            assertEquals(60, dist, 0.05, "cada painel fica em cima do círculo");
            assertEquals(Math.abs(d.getLocation().getY() - 8) % 16, 0, 1e-6, "linhas alinhadas de 16 em 16 blocos");
        }
        double nearest = walls.stream().mapToDouble(d -> d.getLocation().distance(p[0].getLocation())).min().orElseThrow();
        assertTrue(nearest < 20, "a parede aparece no trecho em frente ao jogador: " + nearest);
        // quem está longe da borda (p[1], no centro) não ganha painéis próprios; ao voltar para dentro, os do p[0] somem
        p[0].teleport(at(g, 0, 0));
        server.getScheduler().performTicks(21);
        assertEquals(0, g.world().getEntitiesByClass(ItemDisplay.class).stream().filter(ItemDisplay::isValid).count(),
                "longe da borda, sem parede");

        untilElapsed(g, BORDER);
        assertEquals(BrPhase.BORDER, g.phase());
        seconds(2);
        assertTrue(b.shrinking(), "fechando");
        assertTrue(b.radius() < 60 && b.radius() > 25, "raio diminuindo: " + b.radius());
    }
}
