package br.com.laboon.battleroyale.integration;

import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrPhase;
import br.com.laboon.battleroyale.world.LazyChests;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Baú de ruína (gerado com o terreno durante a partida): recebe o loot na primeira vez que alguém abre e não é
 * reabastecido nas aberturas seguintes; conta como baú do mapa.
 */
class RuinChestIT extends BattleRoyaleTestBase {

    @Test
    void ruinChestGetsLootOnFirstOpen() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 2, "Ruina");
        seconds(COUNTDOWN + CAGES + 2);
        assertEquals(BrPhase.BLOODBATH, g.phase());

        // como o RuinPopulator faz ao gerar um chunk: põe o baú e registra
        String world = g.world().getName();
        Block block = g.world().getBlockAt(30, 70, 30);
        block.setType(Material.CHEST);
        LazyChests.INSTANCE.add(world, 30, 70, 30);
        assertTrue(g.chests().orElseThrow().isMapChest(block), "baú de ruína é baú do mapa");

        Chest chest = (Chest) block.getState();
        assertFalse(anyItems(chest.getBlockInventory()), "vazio antes de abrir");
        rightClick(p[0], block);
        p[0].openInventory(chest.getInventory());
        assertTrue(anyItems(((Chest) block.getState()).getBlockInventory()), "loot na primeira abertura");
        p[0].closeInventory();

        // esvazia e abre de novo: não volta a encher
        ((Chest) block.getState()).getBlockInventory().clear();
        rightClick(p[1], block);
        p[1].openInventory(((Chest) block.getState()).getInventory());
        assertFalse(anyItems(((Chest) block.getState()).getBlockInventory()), "só a primeira abertura dá loot");
    }

    private void rightClick(PlayerMock player, Block block) {
        server.getPluginManager().callEvent(new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, null, block, BlockFace.UP));
    }
}
