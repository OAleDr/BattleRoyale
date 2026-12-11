package br.com.laboon.battleroyale.integration;

import br.com.laboon.battleroyale.game.JoinOutcome;
import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrPhase;
import br.com.laboon.battleroyale.map.ChestPoint;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.*;

/** Salas: partidas simultâneas isoladas, mínimo de jogadores, saída e mundo apagado no fim. */
class RoomsIT extends BattleRoyaleTestBase {

    @Test
    void twoSimultaneousMatchesAreIsolated() {
        BrGame a = openRoom("solo");
        BrGame b = openRoom("solo");
        assertNotEquals(a.world(), b.world(), "cada sala no seu mundo gerado");
        assertNotEquals(a.laboon().getArena().getId(), b.laboon().getArena().getId(), "arenas reservadas por sala");
        PlayerMock[] pa = join(a, 2, "A"), pb = join(b, 2, "B");
        startAndOpen(a);
        assertEquals(BrPhase.BLOODBATH, b.phase());
        // inventários de baú independentes
        ChestPoint chest = a.map().middleChests().getFirst();
        a.chests().orElseThrow().inventory(chest).clear();
        a.chests().orElseThrow().inventory(chest).setItem(0, new ItemStack(Material.BEDROCK));
        assertFalse(b.chests().orElseThrow().inventory(chest).contains(Material.BEDROCK));
        // dano entre salas não existe
        double hp = pb[0].getHealth();
        pb[0].simulateDamage(3, pa[0]);
        assertEquals(hp, pb[0].getHealth());
        // chat/visibilidade: só a própria sala
        assertFalse(pa[0].canSee(pb[0]));
        assertTrue(pa[0].canSee(pa[1]));
        // terminar uma sala não afeta a outra
        pa[1].setHealth(1);
        pa[1].simulateDamage(5, pa[0]);
        assertEquals(BrPhase.ENDING, a.phase());
        assertEquals(BrPhase.BLOODBATH, b.phase());
        seconds(ENDING + 2);
        assertTrue(plugin.games().byRoom(a.roomId()).isEmpty());
        assertTrue(plugin.games().byRoom(b.roomId()).isPresent());
        assertNull(server.getWorld(a.laboon().getArena().getWorldName()), "mundo da sala A descarregado");
        assertNotNull(b.world(), "mundo da sala B continua");
        // uma sala nova gera outro mundo
        BrGame c = openRoom("solo");
        assertNotEquals(b.world().getName(), c.world().getName());
    }

    @Test
    void notEnoughPlayersCancelsTheCountdown() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 1, "Alone");
        seconds(COUNTDOWN + 2);
        assertEquals(BrPhase.WAITING, g.phase(), "um jogador não inicia");
        PlayerMock second = server.addPlayer("Second");
        assertEquals(JoinOutcome.JOINED, g.join(second));
        assertEquals(BrPhase.STARTING, g.phase());
        g.leave(second.getUniqueId(), true);
        assertEquals(BrPhase.WAITING, g.phase(), "abaixo do mínimo a contagem volta");
        assertEquals(1, g.participants().size());
        assertTrue(p[0].isOnline());
    }

    @Test
    void leavingDuringTheMatchEliminatesAndRestores() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 3, "Leave");
        startAndOpen(g);
        p[1].getInventory().addItem(new ItemStack(Material.DIAMOND, 3));
        g.leave(p[1].getUniqueId(), true);
        assertFalse(plugin.services().index().inGame(p[1].getUniqueId()));
        assertFalse(p[1].getInventory().contains(Material.DIAMOND), "inventário da partida não sai com o jogador");
        assertNotEquals(g.world(), p[1].getWorld());
        assertEquals(BrPhase.BLOODBATH, g.phase());
        assertEquals(1, plugin.services().stats().get(p[1].getUniqueId(), "solo").get("losses"));
        assertEquals(JoinOutcome.NOT_JOINABLE, g.join(p[1]), "não volta para uma partida em andamento");
    }

    @Test
    void fullRoomUsesShortCountdown() {
        BrGame g = openRoom("solo");
        join(g, 24, "Full");
        seconds(2);
        assertEquals(BrPhase.CAGES, g.phase(), "sala cheia: contagem reduzida");
        PlayerMock late = server.addPlayer("Late");
        assertEquals(JoinOutcome.NOT_JOINABLE, g.join(late));
    }
}
