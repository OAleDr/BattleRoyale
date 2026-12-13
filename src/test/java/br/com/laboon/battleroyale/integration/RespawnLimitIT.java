package br.com.laboon.battleroyale.integration;

import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrParticipant;
import br.com.laboon.game.player.PlayerState;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.*;

/** Com {@code respawn.max: 1}, a segunda morte no banho de sangue elimina (e esse abate vale). */
class RespawnLimitIT extends BattleRoyaleTestBase {

    @Override
    void customize(YamlConfiguration config) {
        config.set("respawn.enabled", true);
        config.set("respawn.max", 1);
    }

    @Test
    void theSecondDeathEliminates() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 3, "Limite");
        startAndOpen(g);

        p[2].simulateDamage(100, p[0]);
        BrParticipant victim = g.participant(p[2].getUniqueId()).orElseThrow();
        assertEquals(PlayerState.PLAYING, victim.laboon().getState(), "a primeira volta de glider");
        assertEquals(1, g.participant(p[0].getUniqueId()).orElseThrow().kills(), "o abate conta mesmo voltando de glider");

        p[2].simulateDamage(100, p[0]);
        assertEquals(PlayerState.SPECTATING, victim.laboon().getState(), "a segunda elimina");
        assertTrue(victim.died());
        assertEquals(2, g.participant(p[0].getUniqueId()).orElseThrow().kills(), "os dois abates valem");
    }
}
