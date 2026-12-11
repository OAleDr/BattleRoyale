package br.com.laboon.battleroyale.integration;

import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrPhase;
import br.com.laboon.battleroyale.game.CircleBorder;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Borda em etapas: fecha um trecho, para, volta a fechar... até o raio final, no tempo total configurado. */
class StagedBorderIT extends BattleRoyaleTestBase {

    @Override
    void customize(YamlConfiguration config) {
        config.set("border.shrink-seconds", 6);
        config.set("border.stages", 3);
        config.set("border.pause-seconds", 1);
        config.set("border.final-radius", 15);
    }

    @Test
    void closesInStagesWithPauses() {
        BrGame g = openRoom("solo");
        join(g, 3, "Etapa");
        startAndOpen(g);
        CircleBorder b = g.border();
        assertEquals(60, b.radius(), 1e-6);
        assertEquals(0, b.stages());

        untilElapsed(g, BORDER);
        assertEquals(BrPhase.BORDER, g.phase());
        assertEquals(3, b.stages());
        assertEquals(1, b.stage());
        assertTrue(b.shrinking(), "a primeira etapa já anda");
        assertEquals(45, b.targetRadius(), 1e-6, "etapa 1: 60 → 45");

        // anda até parar: para em 45 e já mostra a próxima (30)
        int guard = 0;
        while (!b.paused() && guard++ < 200) server.getScheduler().performTicks(2);
        assertTrue(b.paused(), "parou entre as etapas");
        assertEquals(45, b.radius(), 0.01);
        assertEquals(2, b.stage(), "na pausa, a etapa mostrada é a próxima");
        assertEquals(30, b.targetRadius(), 1e-6);
        double r = b.radius();
        server.getScheduler().performTicks(10);
        assertEquals(r, b.radius(), 1e-9, "parada não fecha");

        // volta a andar
        guard = 0;
        while (!b.shrinking() && guard++ < 200) server.getScheduler().performTicks(2);
        assertTrue(b.shrinking());
        assertEquals(2, b.stage());
        server.getScheduler().performTicks(4);
        assertTrue(b.radius() < 45, "fechando de novo: " + b.radius());

        // termina no raio final e fica parada
        guard = 0;
        while ((b.shrinking() || b.paused()) && guard++ < 400) server.getScheduler().performTicks(2);
        assertEquals(15, b.radius(), 0.01);
        assertFalse(b.shrinking());
        assertFalse(b.paused());
    }
}
