package br.com.laboon.battleroyale.game;

import br.com.laboon.battleroyale.game.VictoryResolver.Contender;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VictoryResolverTest {

    @Test
    void moreSurvivorsWins() {
        assertEquals("a", VictoryResolver.resolve(List.of(new Contender("a", 2, 0, 10), new Contender("b", 1, 9, 20))).orElseThrow().id());
    }

    @Test
    void thenKills() {
        assertEquals("b", VictoryResolver.resolve(List.of(new Contender("a", 1, 1, 20), new Contender("b", 1, 2, 1))).orElseThrow().id());
    }

    @Test
    void thenHealth() {
        assertEquals("a", VictoryResolver.resolve(List.of(new Contender("a", 1, 1, 19.5), new Contender("b", 1, 1, 7))).orElseThrow().id());
    }

    @Test
    void perfectTieIsADraw() {
        assertTrue(VictoryResolver.resolve(List.of(new Contender("a", 1, 1, 10), new Contender("b", 1, 1, 10), new Contender("c", 0, 5, 0))).isEmpty());
    }

    @Test
    void nobodyAliveIsADraw() {
        assertTrue(VictoryResolver.resolve(List.of(new Contender("a", 0, 3, 0), new Contender("b", 0, 1, 0))).isEmpty());
    }

    @Test
    void lastAliveWinsRegardlessOfKills() {
        assertEquals("b", VictoryResolver.resolve(List.of(new Contender("a", 0, 5, 0), new Contender("b", 1, 0, 2))).orElseThrow().id());
    }
}
