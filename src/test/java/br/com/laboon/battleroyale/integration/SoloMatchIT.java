package br.com.laboon.battleroyale.integration;

import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrParticipant;
import br.com.laboon.battleroyale.game.BrPhase;
import br.com.laboon.battleroyale.map.BrMap;
import br.com.laboon.battleroyale.map.ChestPoint;
import br.com.laboon.game.geometry.Coordinate;
import br.com.laboon.game.player.PlayerState;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.ItemDisplay;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Partida Solo do começo ao fim: mundo gerado, jaulas em volta da Cornucópia, banho de sangue, mineração sem PvP,
 * PvP de volta com refill, borda, deathmatch antecipado, vitória, estatísticas e mundo apagado.
 */
class SoloMatchIT extends BattleRoyaleTestBase {

    @Test
    void fullSoloMatch() {
        BrGame g = openRoom("solo");
        assertEquals(BrPhase.WAITING, g.phase());
        String world = g.world().getName();
        assertTrue(world.startsWith("br_"), "cada sala tem um mundo gerado: " + world);
        BrMap map = g.map();
        assertFalse(map.middleChests().isEmpty(), "baús da Cornucópia");
        assertFalse(map.fieldChests().isEmpty(), "baús das ruínas");
        assertTrue(map.deathmatchSpawns().size() >= 3, "jaulas da arena do deathmatch");

        PlayerMock[] p = join(g, 3, "Solo");
        assertEquals(BrPhase.STARTING, g.phase());
        assertEquals(world, p[0].getWorld().getName());

        // jaulas em círculo em volta da Cornucópia; sem dano; baús abastecidos
        seconds(COUNTDOWN + 1);
        assertEquals(BrPhase.CAGES, g.phase());
        assertEquals(3, g.cages().active());
        Coordinate c = map.center();
        for (PlayerMock pl : p) {
            double d = Math.hypot(pl.getLocation().getX() - c.x(), pl.getLocation().getZ() - c.z());
            assertTrue(d > 8 && d < 25, "jaula em volta da Cornucópia (distância " + d + ")");
        }
        // jaula no chão: uma barreira em cada lado (nos pés) e uma em cima da cabeça, chão do mapa embaixo, modelo 3D
        Block feet = p[0].getLocation().getBlock();
        Material ground = feet.getRelative(0, -1, 0).getType();
        assertTrue(ground.isSolid() && ground != Material.BARRIER, "a jaula fica no chão do mapa: " + ground);
        assertEquals(Material.AIR, feet.getType());
        assertEquals(Material.AIR, feet.getRelative(0, 1, 0).getType());
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            assertEquals(Material.BARRIER, feet.getRelative(d[0], 0, d[1]).getType());
            assertTrue(feet.getRelative(d[0], 1, d[1]).getType() != Material.BARRIER, "só uma barreira por lado");
        }
        assertEquals(Material.BARRIER, feet.getRelative(0, 2, 0).getType());
        List<ItemDisplay> models = List.copyOf(feet.getWorld().getEntitiesByClass(ItemDisplay.class));
        assertEquals(3, models.size(), "um modelo de jaula por jogador");
        assertEquals(Material.PAPER, models.getFirst().getItemStack().getType()); // o modelo (battleroyale:cage) só aparece no jogo
        assertEquals(ItemDisplay.ItemDisplayTransform.NONE, models.getFirst().getItemDisplayTransform());
        assertEquals(feet.getY() + 1, models.getFirst().getLocation().getY(), 1e-6, "base do modelo no chão");
        double before = p[1].getHealth();
        p[1].simulateDamage(4, p[0]);
        assertEquals(before, p[1].getHealth(), "sem dano nas jaulas");
        for (ChestPoint chest : map.chests()) {
            assertTrue(anyItems(g.chests().orElseThrow().inventory(chest)), "baú vazio: " + chest.id());
        }

        // jaulas abrem: banho de sangue com PvP
        seconds(CAGES + 1);
        assertEquals(BrPhase.BLOODBATH, g.phase());
        assertEquals(0, g.cages().active(), "jaulas removidas");
        assertEquals(Material.AIR, feet.getRelative(1, 0, 0).getType(), "barreiras tiradas");
        assertEquals(Material.AIR, feet.getRelative(0, 3, 0).getType());
        assertTrue(feet.getWorld().getEntitiesByClass(ItemDisplay.class).stream().noneMatch(e -> e.isValid()), "modelos tirados");
        assertEquals(GameMode.SURVIVAL, p[0].getGameMode());
        before = p[1].getHealth();
        p[1].simulateDamage(2, p[0]);
        assertTrue(p[1].getHealth() < before, "PvP ligado no banho de sangue");
        p[1].setHealth(20);

        // mineração: PvP desligado
        untilElapsed(g, PVP_OFF);
        assertEquals(BrPhase.MINING, g.phase());
        before = p[1].getHealth();
        p[1].simulateDamage(4, p[0]);
        assertEquals(before, p[1].getHealth(), "sem PvP na mineração");

        // PvP de volta + refill
        untilElapsed(g, PVP_ON);
        assertEquals(BrPhase.BATTLE, g.phase());
        assertEquals(1, g.refills(), "reabastecimento junto com a volta do PvP");

        // borda começa a fechar
        untilElapsed(g, BORDER);
        assertEquals(BrPhase.BORDER, g.phase());

        // abate: sobram 2 -> deathmatch antecipado
        p[2].setHealth(1);
        p[2].simulateDamage(10, p[0]);
        assertEquals(PlayerState.SPECTATING, g.participant(p[2].getUniqueId()).orElseThrow().laboon().getState());
        seconds(DM_WARNING + 1);
        assertEquals(BrPhase.DEATHMATCH_CAGES, g.phase(), "deathmatch antecipado com 2 vivos");
        for (PlayerMock pl : new PlayerMock[]{p[0], p[1]}) {
            Location at = pl.getLocation();
            assertTrue(map.inDeathmatchArena(at.getBlockX(), at.getBlockY(), at.getBlockZ()), "vivos na arena");
        }
        seconds(DM_FREEZE + 1);
        assertEquals(BrPhase.DEATHMATCH, g.phase());

        // arena protegida: só sai o que foi colocado
        Location at = p[0].getLocation();
        Block floor = at.getBlock().getRelative(0, -1, 0);
        assertTrue(g.protectedBlock(floor), "chão da arena protegido");
        assertFalse(floor.getType().isAir());

        // vitória
        p[1].setHealth(1);
        p[1].simulateDamage(10, p[0]);
        assertEquals(BrPhase.ENDING, g.phase());
        assertTrue(g.match().getResult().orElseThrow().isWinner(p[0].getUniqueId()));
        BrParticipant winner = g.participant(p[0].getUniqueId()).orElseThrow();
        assertEquals(2, winner.kills());
        assertTrue(winner.deathmatch());

        var stats = plugin.services().stats().get(p[0].getUniqueId(), "solo");
        assertEquals(1, stats.get("wins"));
        assertEquals(2, stats.get("kills"));
        assertEquals(1, stats.get("deathmatches"));
        assertEquals(1, plugin.services().stats().get(p[2].getUniqueId(), "solo").get("losses"));
        assertEquals(0, plugin.services().stats().get(p[2].getUniqueId(), "solo").get("deathmatches"));

        // fim: sala fechada, mundo descarregado
        seconds(ENDING + 2);
        assertTrue(plugin.games().games().isEmpty());
        assertNull(server.getWorld(world), "mundo da sala descarregado");
        assertFalse(plugin.services().index().inGame(p[0].getUniqueId()));
        assertNotEquals(world, p[0].getWorld().getName());
    }

    @Test
    void deathmatchByTimeUsesTieBreakers() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 3, "Time");
        startAndOpen(g);
        untilElapsed(g, DEATHMATCH);
        assertEquals(BrPhase.DEATHMATCH_CAGES, g.phase(), "deathmatch no horário");
        seconds(DM_FREEZE + 1);
        assertEquals(BrPhase.DEATHMATCH, g.phase());
        p[0].setHealth(20);
        p[1].setHealth(12);
        p[2].setHealth(6);
        for (int i = 0; i < DM_DURATION + 2 && g.phase() == BrPhase.DEATHMATCH; i++) seconds(1);
        assertEquals(BrPhase.ENDING, g.phase());
        assertTrue(g.match().getResult().orElseThrow().isWinner(p[0].getUniqueId()), "mais vida vence quando acaba o tempo");
    }

    @Test
    void playerBlocksInTheArenaCanBeBroken() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 2, "Arena");
        startAndOpen(g);
        g.skipToNext(); // mineração
        g.skipToNext(); // PvP
        g.skipToNext(); // borda
        g.skipToNext(); // deathmatch
        seconds(2);
        assertTrue(g.phase() == BrPhase.DEATHMATCH_CAGES || g.phase() == BrPhase.DEATHMATCH, "fase: " + g.phase());
        Location at = p[0].getLocation();
        Block air = at.getBlock().getRelative(1, 1, 0);
        air.setType(Material.COBBLESTONE);
        assertTrue(g.protectedBlock(air), "bloco qualquer da arena é protegido");
        g.markPlaced(air);
        assertFalse(g.protectedBlock(air), "bloco colocado pelo jogador pode ser quebrado");
    }

    @Test
    void spectatorCannotInterfere() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 3, "Spec");
        startAndOpen(g);
        p[2].setHealth(1);
        p[2].simulateDamage(5, p[0]);
        assertEquals(PlayerState.SPECTATING, g.participant(p[2].getUniqueId()).orElseThrow().laboon().getState());
        double hp = p[1].getHealth();
        p[1].simulateDamage(3, p[2]);
        assertEquals(hp, p[1].getHealth(), "espectador não ataca");
        g.leave(p[2].getUniqueId(), true);
        assertFalse(plugin.services().index().inGame(p[2].getUniqueId()));
    }
}
