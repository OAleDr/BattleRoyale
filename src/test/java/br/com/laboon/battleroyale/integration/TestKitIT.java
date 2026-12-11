package br.com.laboon.battleroyale.integration;

import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.special.Legendary;
import br.com.laboon.battleroyale.special.SpecialItems;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/** {@code /br test}: quem abriu a partida de teste recebe todos os itens especiais quando as jaulas abrem. */
class TestKitIT extends BattleRoyaleTestBase {

    private static List<ItemStack> items(PlayerMock p) {
        return Arrays.stream(p.getInventory().getContents()).filter(Objects::nonNull).filter(i -> !i.getType().isAir()).toList();
    }

    @Test
    void testKitArrivesWhenCagesOpen() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 2, "Kit");
        g.giveTestKitOnStart(p[0].getUniqueId());
        startAndOpen(g);

        List<ItemStack> kit = items(p[0]);
        for (Legendary l : Legendary.values()) {
            assertTrue(kit.stream().anyMatch(i -> SpecialItems.legendaryOf(i).orElse(null) == l), "falta " + l + ": " + kit);
        }
        assertTrue(SpecialItems.is(p[0].getInventory().getHelmet(), SpecialItems.HELMET), "o elmo já vem vestido");
        assertTrue(kit.stream().anyMatch(i -> SpecialItems.is(i, SpecialItems.PLAYER_COMPASS)));
        assertTrue(kit.stream().anyMatch(i -> SpecialItems.is(i, SpecialItems.RECIPE_BOOK)));
        assertTrue(kit.stream().anyMatch(i -> i.getType() == Material.ARROW));

        assertTrue(items(p[1]).stream().noneMatch(i -> SpecialItems.legendaryOf(i).isPresent()),
                "só quem abriu o teste recebe o kit");
    }

    /** O elmo do Battle Royale: todos entram com ele, não protege nada e não cai no chão quando o jogador morre. */
    @Test
    void everyoneStartsWithTheCosmeticHelmet() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 3, "Elmo");
        startAndOpen(g);
        for (PlayerMock pl : p) {
            ItemStack helmet = pl.getInventory().getHelmet();
            assertTrue(SpecialItems.is(helmet, SpecialItems.HELMET), "elmo na cabeça de " + pl.getName());
            assertEquals(Material.PAPER, helmet.getType(), "não é armadura");
            assertTrue(helmet.getItemMeta().getAttributeModifiers() == null || helmet.getItemMeta().getAttributeModifiers().isEmpty(),
                    "sem proteção nem outros atributos");
            assertTrue(helmet.getEnchantments().isEmpty(), "sem encantamentos");
        }
        assertEquals(20.0, p[0].getAttribute(org.bukkit.attribute.Attribute.ARMOR) == null ? 20.0
                : 20.0 + p[0].getAttribute(org.bukkit.attribute.Attribute.ARMOR).getValue(), 1e-6, "armadura zero");

        // morre fora do primeiro PvP: o elmo não fica no chão
        untilElapsed(g, PVP_OFF);
        org.bukkit.Location at = p[2].getLocation();
        g.match().handleDeath(p[2].getUniqueId(), br.com.laboon.game.death.DeathCause.FALL, null);
        assertTrue(at.getWorld().getEntitiesByClass(org.bukkit.entity.Item.class).stream()
                .noneMatch(e -> SpecialItems.is(e.getItemStack(), SpecialItems.HELMET)), "o elmo não cai no chão");
    }
}
