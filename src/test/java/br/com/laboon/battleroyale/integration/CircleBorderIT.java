package br.com.laboon.battleroyale.integration;

import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrPhase;
import br.com.laboon.battleroyale.game.CircleBorder;
import br.com.laboon.game.geometry.Coordinate;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.TextDisplay;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.*;

/** Borda redonda: dano fora do círculo, encolhimento e a parede de faixas perto de quem chega nela. */
class CircleBorderIT extends BattleRoyaleTestBase {

    private static World w0(BrGame g) {
        return g.world();
    }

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
        var walls = g.world().getEntitiesByClass(TextDisplay.class).stream().filter(TextDisplay::isValid).toList();
        // até 21 colunas × 3 linhas; a linha abaixo do chão (toda enterrada) não é criada
        assertTrue(walls.size() >= 21 && walls.size() < 21 * 3, "painéis perto do jogador: " + walls.size());
        assertTrue(walls.stream().allMatch(d -> d.getLocation().getY() + 16 > w0(g).getMinHeight()));
        for (TextDisplay d : walls) {
            double dist = Math.hypot(d.getLocation().getX() - b.centerX(), d.getLocation().getZ() - b.centerZ());
            assertEquals(60, dist, 0.05, "cada painel fica em cima do círculo");
            assertEquals(0, Math.abs(d.getLocation().getY()) % 16, 1e-6, "linhas alinhadas de 16 em 16 blocos (pé do painel)");
            // a caixa de visibilidade cobre o painel inteiro: o jogo não o esconde quando o pé sai da tela
            assertEquals(16, d.getDisplayHeight(), 1e-6);
            assertTrue(d.getDisplayWidth() >= 4, "largura da caixa: " + d.getDisplayWidth());
            assertEquals(0, d.getTransformation().getTranslation().y(), 1e-6, "o glifo sobe a partir do pé");
            assertEquals(16, d.getTransformation().getScale().y() * CircleBorder.GLYPH_HEIGHT_FOR_TESTS, 1e-4, "16 blocos de altura");
            assertEquals(0, d.getBackgroundColor().getAlpha(), "sem o fundo cinza do texto");
            assertEquals(net.kyori.adventure.key.Key.key("battleroyale", "border"), d.text().font(), "fonte da parede");
            assertEquals("\ue000", ((net.kyori.adventure.text.TextComponent) d.text()).content(), "glifo da parede");
        }
        double nearest = walls.stream().mapToDouble(d -> d.getLocation().distance(p[0].getLocation())).min().orElseThrow();
        assertTrue(nearest < 20, "a parede aparece no trecho em frente ao jogador: " + nearest);
        // quem está longe da borda (p[1], no centro) não ganha painéis próprios; ao voltar para dentro, os do p[0] somem
        p[0].teleport(at(g, 0, 0));
        server.getScheduler().performTicks(21);
        assertEquals(0, g.world().getEntitiesByClass(TextDisplay.class).stream().filter(TextDisplay::isValid).count(),
                "longe da borda, sem parede");

        untilElapsed(g, BORDER);
        assertEquals(BrPhase.BORDER, g.phase());
        seconds(2);
        assertTrue(b.shrinking(), "fechando");
        assertTrue(b.radius() < 60 && b.radius() > 25, "raio diminuindo: " + b.radius());
    }

    /** Embaixo da terra só aparece o pedaço da parede que encosta num túnel; nada fica enterrado na pedra. */
    @Test
    void undergroundOnlyWhereThereIsAir() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 2, "Tunel");
        startAndOpen(g);
        CircleBorder b = g.border();
        World w = g.world();
        double cx = b.centerX(), cz = b.centerZ(), r = b.radius();
        // pedra em volta da parede (de y -16 a 47), no trecho na frente do jogador
        for (int dz = -45; dz <= 45; dz++) {
            for (int dx = 30; dx <= 64; dx++) {
                double d = Math.hypot(dx + 0.5, dz + 0.5);
                if (Math.abs(d - r) > 2) continue;
                for (int y = Math.max(w.getMinHeight(), -16); y < 48; y++) {
                    w.getBlockAt((int) Math.floor(cx) + dx, y, (int) Math.floor(cz) + dz).setType(org.bukkit.Material.STONE);
                }
            }
        }
        // um túnel de 3×3 que chega na parede em y 10..12, bem na direção do jogador
        for (int dx = 50; dx <= 63; dx++) for (int dz = -1; dz <= 1; dz++) for (int y = 10; y <= 12; y++) {
            w.getBlockAt((int) Math.floor(cx) + dx, y, (int) Math.floor(cz) + dz).setType(org.bukkit.Material.AIR);
        }
        p[0].teleport(new Location(w, Math.floor(cx) + 55.5, 10, Math.floor(cz) + 0.5));
        p[1].teleport(at(g, -5, 0));
        server.getScheduler().performTicks(21);
        var walls = w.getEntitiesByClass(TextDisplay.class).stream().filter(TextDisplay::isValid).toList();
        assertEquals(1, walls.size(), "só o painel na boca do túnel");
        TextDisplay d = walls.getFirst();
        assertEquals(0, d.getLocation().getY(), 1e-6, "linha de 0 a 15, a do túnel");
        assertTrue(Math.abs(d.getLocation().getZ() - cz) < 2.5, "coluna em frente ao túnel");

        // o túnel é tapado: depois que o cache vence, o painel some
        for (int dz = -1; dz <= 1; dz++) for (int y = 10; y <= 12; y++) for (int dx = 57; dx <= 63; dx++) {
            w.getBlockAt((int) Math.floor(cx) + dx, y, (int) Math.floor(cz) + dz).setType(org.bukkit.Material.STONE);
        }
        server.getScheduler().performTicks(CircleBorder.VISIBILITY_TTL_FOR_TESTS + 21);
        assertEquals(0, w.getEntitiesByClass(TextDisplay.class).stream().filter(TextDisplay::isValid).count(),
                "tudo pedra: nenhum painel");

        // cavar um túnel de 1 bloco até a parede: o painel aparece no próximo desenho (sem esperar o cache)
        int tx = (int) Math.floor(cx + Math.cos(0.08) * r), tz = (int) Math.floor(cz + Math.sin(0.08) * r);
        for (int x = tx - 4; x <= tx + 1; x++) w.getBlockAt(x, 20, tz).setType(org.bukkit.Material.AIR);
        b.blockChanged(w, tx, tz);
        server.getScheduler().performTicks(11);
        assertEquals(1, w.getEntitiesByClass(TextDisplay.class).stream().filter(TextDisplay::isValid).count(),
                "túnel de 1 bloco: painel da linha 16..31");
    }

    /** O texto só aparece de frente: a frente do painel aponta para o lado em que o jogador está, em todo o círculo. */
    @Test
    void panelsFaceThePlayerSide() {
        for (int i = 0; i < 64; i++) {
            double theta = i * Math.PI / 32;
            double ox = Math.cos(theta), oz = Math.sin(theta); // para fora do círculo
            for (boolean inside : new boolean[]{false, true}) {
                org.joml.Vector3f front = new org.joml.Quaternionf().rotateY(CircleBorder.facingForTests(theta, inside))
                        .transform(new org.joml.Vector3f(0, 0, 1));
                double dot = front.x() * ox + front.z() * oz;
                assertEquals(inside ? -1 : 1, dot, 1e-4, "ângulo " + theta + (inside ? " (dentro)" : " (fora)"));
            }
        }
    }

    /** Muitos jogadores na borda: número de painéis e leituras de blocos limitados (sem crescer com o tempo). */
    @Test
    void manyPlayersAtTheBorderStayCheap() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 20, "Carga");
        startAndOpen(g);
        CircleBorder b = g.border();
        for (int i = 0; i < p.length; i++) {
            double a = 2 * Math.PI * i / p.length;
            p[i].teleport(at(g, Math.cos(a) * 55, Math.sin(a) * 55));
        }
        server.getScheduler().performTicks(21);
        long panels = g.world().getEntitiesByClass(TextDisplay.class).stream().filter(TextDisplay::isValid).count();
        assertTrue(panels > 0 && panels <= 20L * 63, "painéis: " + panels);
        int cache = b.cacheSize();
        assertTrue(cache <= 20 * 63, "cache: " + cache);

        // borda parada: até o cache vencer, redesenhar não lê nenhum bloco
        long reads = b.blockReads();
        long t0 = System.nanoTime();
        server.getScheduler().performTicks(CircleBorder.VISIBILITY_TTL_FOR_TESTS - 20);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertEquals(reads, b.blockReads(), "cache evita reler os blocos");
        assertTrue(ms < 2000, "1 s de jogo com 20 jogadores na borda levou " + ms + " ms");

        // muito tempo depois: o cache não cresce sem parar e os painéis continuam os mesmos
        server.getScheduler().performTicks(CircleBorder.VISIBILITY_TTL_FOR_TESTS + 4); // o cache vence e é refeito
        assertTrue(b.cacheSize() <= 20 * 63, "cache estável: " + b.cacheSize());
        assertEquals(panels, g.world().getEntitiesByClass(TextDisplay.class).stream().filter(TextDisplay::isValid).count());
        System.out.println("[borda] 20 jogadores: " + panels + " painéis, cache " + b.cacheSize() + ", 20 ticks em " + ms + " ms");
    }
}
