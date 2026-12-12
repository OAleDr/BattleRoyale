package br.com.laboon.battleroyale.integration;

import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrPhase;
import br.com.laboon.battleroyale.game.LobbyItems;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.Arrays;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@code /br test}: a partida espera {@code TEST_DELAY} s na ilha de espera, com o baú de jaulas e gliders, antes de
 * começar; {@code /br iniciar} na sala começa na hora.
 */
class TestCommandIT extends BattleRoyaleTestBase {

    private static final int DELAY = 20;

    private static boolean hasCosmeticsChest(PlayerMock p) {
        return Arrays.stream(p.getInventory().getContents()).filter(Objects::nonNull)
                .anyMatch(i -> LobbyItems.actionOf(i).orElse(null) == LobbyItems.Action.COSMETICS);
    }

    private PlayerMock admin(String name) {
        PlayerMock p = server.addPlayer(name);
        p.setOp(true);
        return p;
    }

    @Test
    void testWaitsOnTheIslandWithTheCosmeticsChest() {
        BrGame g = openRoom("solo");
        PlayerMock p = admin("Tester");
        assertTrue(p.performCommand("br test solo"));
        assertTrue(g.participants().stream().anyMatch(x -> x.id().equals(p.getUniqueId())), "entrou na sala pronta");
        server.getScheduler().performTicks(20L * (DELAY - 2));
        assertTrue(g.phase().lobby(), "ainda na ilha de espera: " + g.phase());
        assertTrue(hasCosmeticsChest(p), "o baú de jaulas e gliders fica na mão");

        server.getScheduler().performTicks(20L * 4);
        assertEquals(BrPhase.CAGES, g.phase(), "começou sozinha no fim da espera");
        assertFalse(hasCosmeticsChest(p));
    }

    @Test
    void startCommandSkipsTheWait() {
        BrGame g = openRoom("solo");
        PlayerMock p = admin("Pressa");
        assertTrue(p.performCommand("br test solo"));
        server.getScheduler().performTicks(40L);
        assertTrue(g.phase().lobby());
        assertTrue(p.performCommand("br iniciar"));
        server.getScheduler().performTicks(2L);
        assertEquals(BrPhase.CAGES, g.phase());
        server.getScheduler().performTicks(20L * DELAY); // a espera cancelada não faz nada depois
        assertNotEquals(BrPhase.WAITING, g.phase());
    }

    @Test
    void theCosmeticsScreenOpensOnTheIslandButMapContainersDoNot() {
        BrGame g = openRoom("solo");
        PlayerMock p = admin("Vitrine");
        assertTrue(p.performCommand("br test solo"));
        server.getScheduler().performTicks(40L);
        assertTrue(g.phase().lobby());

        br.com.laboon.bukkit.api.gui.GuiHolder holder = new br.com.laboon.bukkit.api.gui.GuiHolder();
        org.bukkit.inventory.Inventory screen = server.createInventory(holder, 54, net.kyori.adventure.text.Component.text("Cosméticos"));
        holder.inventory(screen);
        p.openInventory(screen);
        assertSame(screen, p.getOpenInventory().getTopInventory(), "a tela de cosméticos abre na espera");
        p.closeInventory();

        org.bukkit.inventory.Inventory chest = server.createInventory(null, 27);
        p.openInventory(chest);
        assertNotSame(chest, p.getOpenInventory().getTopInventory(), "baús continuam bloqueados na espera");
    }

    @Test
    void theCosmeticsChestHasItsName() {
        openRoom("solo");
        PlayerMock p = admin("Nome");
        assertTrue(p.performCommand("br test solo"));
        ItemStack chest = Arrays.stream(p.getInventory().getContents()).filter(Objects::nonNull)
                .filter(i -> LobbyItems.actionOf(i).orElse(null) == LobbyItems.Action.COSMETICS).findFirst().orElseThrow();
        String name = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(Objects.requireNonNull(chest.getItemMeta().customName()));
        assertTrue(name.startsWith("Cosméticos"), name);
    }
}
