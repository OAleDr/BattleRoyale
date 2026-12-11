package br.com.laboon.battleroyale.integration;

import br.com.laboon.game.player.PlayerState;
import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrParticipant;
import br.com.laboon.battleroyale.game.BrPhase;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.*;

/** Duplas: formadas na entrada, mesmo ponto do círculo de jaulas, sem fogo amigo, eliminação da dupla e vitória em equipe. */
class DoublesIT extends BattleRoyaleTestBase {

    /** Sem janela de reconexão: quem desconecta está eliminado na hora. */
    @Override
    void customize(YamlConfiguration config) {
        config.set("combat.rejoin-seconds", 0);
    }

    @Test
    void teamsShareTheIslandAndWinTogether() {
        BrGame g = openRoom("duplas");
        assertEquals(24, g.match().getSettings().maxPlayers(), "12 duplas");
        PlayerMock[] p = join(g, 4, "Duo");
        startAndOpen(g);
        BrParticipant a0 = g.participant(p[0].getUniqueId()).orElseThrow(), a1 = g.participant(p[1].getUniqueId()).orElseThrow();
        BrParticipant b0 = g.participant(p[2].getUniqueId()).orElseThrow(), b1 = g.participant(p[3].getUniqueId()).orElseThrow();
        assertEquals(a0.team(), a1.team(), "os dois primeiros formam uma dupla");
        assertEquals(b0.team(), b1.team());
        assertNotEquals(a0.team(), b0.team());
        assertEquals(a0.island(), a1.island(), "a dupla sai do mesmo ponto do círculo");
        assertNotEquals(a0.island(), b0.island());
        assertNotEquals(p[0].getLocation().getBlock(), p[1].getLocation().getBlock(), "cada um no seu spawn");
        assertEquals(2, g.match().getTeams().size());
        // identificação visual: nome com a cor da dupla no placar
        assertNotNull(p[0].getScoreboard().getEntryTeam(p[1].getName()), "companheiro identificado no placar");

        // a bússola rastreadora nunca aponta para a própria dupla, mesmo com ela colada
        p[1].teleport(p[0].getLocation().clone().add(1, 0, 0));
        p[2].teleport(p[0].getLocation().clone().add(40, 0, 0));
        p[3].teleport(p[0].getLocation().clone().add(0, 0, 60));
        assertEquals(p[2], br.com.laboon.battleroyale.special.PlayerTracker.nearestEnemy(g, p[0]).orElseThrow());

        // sem fogo amigo
        double hp = p[1].getHealth();
        p[1].simulateDamage(4, p[0]);
        assertEquals(hp, p[1].getHealth());

        // um integrante eliminado: a dupla continua viva
        p[2].setHealth(1);
        p[2].simulateDamage(5, p[0]);
        assertEquals(PlayerState.SPECTATING, b0.laboon().getState());
        assertEquals(BrPhase.BLOODBATH, g.phase(), "a dupla só cai quando os dois forem eliminados");

        // desconexão do outro integrante (com o crédito ao último atacante)
        p[3].simulateDamage(1, p[1]);
        p[3].disconnect();
        assertEquals(BrPhase.ENDING, g.phase());
        assertEquals(1, a1.kills(), "quem bateu por último leva a eliminação de quem desconectou");
        var result = g.match().getResult().orElseThrow();
        assertTrue(result.isWinner(p[0].getUniqueId()) && result.isWinner(p[1].getUniqueId()), "vitória da dupla");
        assertFalse(result.isWinner(p[2].getUniqueId()));
        assertEquals(1, plugin.services().stats().get(p[1].getUniqueId(), "duplas").get("wins"));
        assertEquals(1, plugin.services().stats().get(p[3].getUniqueId(), "duplas").get("losses"), "quem saiu conta a derrota");
        assertFalse(plugin.services().index().inGame(p[3].getUniqueId()));
    }
}
