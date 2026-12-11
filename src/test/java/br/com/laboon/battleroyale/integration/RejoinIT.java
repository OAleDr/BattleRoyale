package br.com.laboon.battleroyale.integration;

import br.com.laboon.game.player.PlayerState;
import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrParticipant;
import br.com.laboon.battleroyale.game.BrPhase;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Reconexão (combat.rejoin-seconds) e proteção contra explosões. */
class RejoinIT extends BattleRoyaleTestBase {

    @Override
    void customize(YamlConfiguration config) {
        config.set("combat.rejoin-seconds", 5);
    }

    @Test
    void reconnectWithinTheWindowKeepsThePlayerAndInventory() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 3, "Rejoin");
        startAndOpen(g);
        BrParticipant sp = g.participant(p[0].getUniqueId()).orElseThrow();
        p[0].getInventory().addItem(new org.bukkit.inventory.ItemStack(Material.STONE_SWORD));
        p[0].disconnect();
        assertEquals(PlayerState.DISCONNECTED, sp.laboon().getState(), "aguardando a volta");
        assertTrue(plugin.services().index().inGame(p[0].getUniqueId()));
        p[0].reconnect();
        assertEquals(PlayerState.PLAYING, sp.laboon().getState(), "voltou à partida");
        assertEquals(1, count(p[0], Material.STONE_SWORD), "o inventário volta como estava");
        assertEquals(BrPhase.BLOODBATH, g.phase());
    }

    @Test
    void notReturningInTimeEliminates() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 3, "Late");
        startAndOpen(g);
        p[2].disconnect();
        seconds(6);
        assertFalse(plugin.services().index().inGame(p[2].getUniqueId()));
        assertTrue(g.match().getEliminatedPlayers().contains(p[2].getUniqueId()));
        assertTrue(g.phase().playing(), "a partida segue com os outros dois: " + g.phase());
    }

    @Test
    void explosionsSpareCagesChestsAndTheArena() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 2, "Boom");
        seconds(COUNTDOWN + 1);
        Block cage = p[0].getLocation().getBlock().getRelative(1, 0, 0);
        assertTrue(g.cages().isCageBlock(cage));
        var chest = g.map().middleChests().getFirst();
        Block chestBlock = g.world().getBlockAt(chest.x(), chest.y(), chest.z());
        var dm = g.map().deathmatchCenter();
        Block arena = g.world().getBlockAt((int) Math.floor(dm.x()), (int) Math.floor(dm.y()) - 1, (int) Math.floor(dm.z()));
        Block normal = g.world().getBlockAt((int) g.map().center().x() + 40, g.world().getHighestBlockYAt((int) g.map().center().x() + 40,
                (int) g.map().center().z() + 40), (int) g.map().center().z() + 40);
        List<Block> blocks = new ArrayList<>(List.of(cage, chestBlock, arena, normal));
        TNTPrimed tnt = g.world().spawn(normal.getLocation().add(0, 1, 0), TNTPrimed.class);
        EntityExplodeEvent event = new EntityExplodeEvent(tnt, tnt.getLocation(), blocks, 1f, org.bukkit.ExplosionResult.DESTROY);
        server.getPluginManager().callEvent(event);
        assertEquals(List.of(normal), event.blockList(), "só o bloco comum do mapa pode explodir");
    }

    private static long count(PlayerMock p, Material m) {
        return Arrays.stream(p.getInventory().getContents()).filter(i -> i != null && i.getType() == m).mapToInt(i -> i.getAmount()).sum();
    }
}
