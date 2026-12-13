package br.com.laboon.battleroyale.integration;

import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrParticipant;
import br.com.laboon.battleroyale.game.BrPhase;
import br.com.laboon.battleroyale.special.Legendary;
import br.com.laboon.battleroyale.special.GearCosmetics;
import br.com.laboon.battleroyale.special.Gliders;
import br.com.laboon.battleroyale.special.PlayerTracker;
import br.com.laboon.battleroyale.special.SpecialItems;
import br.com.laboon.game.player.PlayerState;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/** Quem morre no primeiro PvP volta de glider, só com a bússola e o livro de receitas; ninguém morre de verdade. */
class RespawnIT extends BattleRoyaleTestBase {

    @Override
    void customize(YamlConfiguration config) {
        config.set("respawn.enabled", true);
        config.set("respawn.max", 0); // o padrão: sem limite
    }

    private static List<ItemStack> items(PlayerMock p) {
        return Arrays.stream(p.getInventory().getContents()).filter(Objects::nonNull).filter(i -> !i.getType().isAir()).toList();
    }

    @Test
    void deathInBloodbathRespawnsWithGlider() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 3, "Para");
        startAndOpen(g);

        p[1].getInventory().addItem(new ItemStack(Material.IRON_SWORD));
        Location deathAt = p[1].getLocation();
        p[1].setHealth(2);
        p[1].simulateDamage(10, p[0]);

        BrParticipant victim = g.participant(p[1].getUniqueId()).orElseThrow();
        assertEquals(PlayerState.PLAYING, victim.laboon().getState(), "renasce em vez de ser eliminado");
        assertEquals(1, victim.respawns());
        assertFalse(victim.died());
        assertEquals(GameMode.SURVIVAL, p[1].getGameMode());
        assertEquals(20.0, p[1].getHealth(), 1e-6, "volta com a vida cheia");
        assertEquals(1, g.participant(p[0].getUniqueId()).orElseThrow().kills(), "o abate do banho de sangue conta");

        List<ItemStack> kit = items(p[1]);
        assertEquals(3, kit.size(), "só a bússola, o livro e o elmo: " + kit);
        assertTrue(SpecialItems.is(p[1].getInventory().getHelmet(), SpecialItems.HELMET), "o elmo volta na cabeça");
        assertTrue(kit.stream().anyMatch(i -> SpecialItems.is(i, SpecialItems.PLAYER_COMPASS)));
        assertTrue(kit.stream().anyMatch(i -> SpecialItems.is(i, SpecialItems.RECIPE_BOOK)));
        assertTrue(deathAt.getWorld().getEntitiesByClass(Item.class).stream()
                .anyMatch(e -> e.getItemStack().getType() == Material.IRON_SWORD), "os itens ficam onde morreu");

        int ground = p[1].getWorld().getHighestBlockYAt(p[1].getLocation());
        assertTrue(p[1].getLocation().getY() > ground + 20, "cai do céu: y=" + p[1].getLocation().getY() + " chão=" + ground);
        assertTrue(Gliders.get().orElseThrow().active(p[1].getUniqueId()), "glider aberto");
        assertFalse(p[1].getPassengers().isEmpty(), "modelo do glider preso ao jogador");
        assertTrue(p[1].getVehicle() instanceof ItemDisplay, "sentado no assento do glider (sem animação de andar)");
        assertTrue(p[1].getPassengers().getFirst() instanceof ItemDisplay, "o glider é um item display");
        // o MockBukkit não guarda o item_model; o modelo usado sem o Laboon é o glider grátis
        assertEquals(GearCosmetics.DEFAULT_GLIDER, GearCosmetics.glider(p[1],
                net.kyori.adventure.key.Key.key(GearCosmetics.DEFAULT_GLIDER)).asString());
        // plana para onde olha
        Location before = Gliders.get().orElseThrow().position(p[1].getUniqueId()).orElseThrow();
        p[1].setRotation(-90, 0); // leste (+x)
        server.getScheduler().performTicks(10);
        Location after = Gliders.get().orElseThrow().position(p[1].getUniqueId()).orElseThrow();
        assertTrue(after.getX() - before.getX() > 2, "plana para a frente: " + before + " -> " + after);
        assertEquals(before.getZ(), after.getZ(), 0.05);
        assertTrue(after.getY() < before.getY(), "desce devagar");
        assertTrue(before.getY() - after.getY() < 3.5, "sem despencar: " + (before.getY() - after.getY()));

        // segunda morte no banho de sangue: volta de novo (sem limite)
        p[1].simulateDamage(100, p[0]);
        assertEquals(PlayerState.PLAYING, victim.laboon().getState(), "volta de novo");
        assertEquals(2, victim.respawns());
        assertFalse(victim.died());
        assertEquals(2, g.participant(p[0].getUniqueId()).orElseThrow().kills());
    }

    @Test
    void inBloodbathNobodyWinsButKillsCount() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 2, "Final");
        startAndOpen(g);
        assertEquals(BrPhase.BLOODBATH, g.phase());

        for (int i = 0; i < 3; i++) {
            p[1].simulateDamage(100, p[0]);
            p[0].simulateDamage(100, p[1]);
        }

        assertEquals(BrPhase.BLOODBATH, g.phase(), "a partida não acaba no banho de sangue");
        assertTrue(g.match().getResult().isEmpty(), "ninguém vence");
        for (PlayerMock pl : p) {
            BrParticipant bp = g.participant(pl.getUniqueId()).orElseThrow();
            assertEquals(PlayerState.PLAYING, bp.laboon().getState());
            assertEquals(3, bp.respawns());
            assertEquals(3, bp.kills(), "os abates contam");
            assertFalse(bp.died());
        }
    }

    @Test
    void afterBloodbathTheKillCountsAndTheLastOneWins() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 2, "Depois");
        startAndOpen(g);
        p[1].simulateDamage(100, p[0]);                       // banho de sangue: volta, o abate conta
        untilElapsed(g, PVP_OFF);
        assertEquals(BrPhase.MINING, g.phase());
        g.match().handleDeath(p[1].getUniqueId(), br.com.laboon.game.death.DeathCause.FALL, null);
        assertEquals(BrPhase.ENDING, g.phase());
        assertTrue(g.match().getResult().orElseThrow().isWinner(p[0].getUniqueId()), "vitória de quem sobrou");
        assertEquals(1, plugin.services().stats().get(p[0].getUniqueId(), "solo").get("wins"), "a vitória conta");
        assertEquals(1, g.participant(p[0].getUniqueId()).orElseThrow().kills(), "o abate do banho de sangue conta");
        assertEquals(1, plugin.services().stats().get(p[0].getUniqueId(), "solo").get("kills"), "e vai para as estatísticas");
    }

    /** O caso do /br test sozinho: cair no banho de sangue não dá vitória, e a partida sem adversário não conta. */
    @Test
    void aloneTheFallInBloodbathIsNoVictory() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 1, "Sozinho");
        assertTrue(g.forceStart());
        for (int i = 0; i < 20 * (COUNTDOWN + CAGES + 3) && g.phase() != BrPhase.BLOODBATH; i++) server.getScheduler().performTicks(1);
        assertEquals(BrPhase.BLOODBATH, g.phase());

        g.match().handleDeath(p[0].getUniqueId(), br.com.laboon.game.death.DeathCause.FALL, null);
        assertEquals(BrPhase.BLOODBATH, g.phase(), "não acaba");
        assertTrue(g.match().getResult().isEmpty(), "ninguém vence");
        assertEquals(PlayerState.PLAYING, g.participant(p[0].getUniqueId()).orElseThrow().laboon().getState());

        untilElapsed(g, PVP_OFF);
        assertEquals(BrPhase.MINING, g.phase(), "sozinho a partida continua depois do banho de sangue");
        assertTrue(g.match().getResult().isEmpty());
        assertEquals(0L, plugin.services().stats().get(p[0].getUniqueId(), "solo").getOrDefault("wins", 0L), "sem vitória");
    }

    /** O adversário sai no banho de sangue: quem ficou só vence quando o banho de sangue acaba. */
    @Test
    void opponentLeavingInBloodbathDecidesOnlyAfterIt() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 2, "Sai");
        startAndOpen(g);
        p[1].simulateDamage(100, p[0]);
        g.leave(p[1].getUniqueId(), true);
        assertEquals(BrPhase.BLOODBATH, g.phase(), "ninguém vence no banho de sangue");
        assertTrue(g.match().getResult().isEmpty());

        untilElapsed(g, PVP_OFF);
        assertEquals(BrPhase.ENDING, g.phase(), "acabou o banho de sangue: sobrou um");
        assertTrue(g.match().getResult().orElseThrow().isWinner(p[0].getUniqueId()));
        assertEquals(1, plugin.services().stats().get(p[0].getUniqueId(), "solo").get("wins"));
        assertEquals(1, plugin.services().stats().get(p[0].getUniqueId(), "solo").get("kills"), "o abate conta");
    }

    @Test
    void miningPhaseGivesSurfacePearl() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 2, "Perola");
        startAndOpen(g);
        assertFalse(items(p[0]).stream().anyMatch(i -> SpecialItems.is(i, SpecialItems.SURFACE_PEARL)), "não no banho de sangue");
        untilElapsed(g, PVP_OFF);
        assertEquals(BrPhase.MINING, g.phase());
        for (PlayerMock pl : p) {
            assertTrue(items(pl).stream().anyMatch(i -> SpecialItems.is(i, SpecialItems.SURFACE_PEARL)), "pérola na mineração");
        }
    }

    @Test
    void compassTracksNearestEnemy() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 3, "Rastro");
        startAndOpen(g);
        Location base = p[0].getLocation().clone();
        p[1].teleport(base.clone().add(30, 0, 0));
        p[2].teleport(base.clone().add(0, 0, 12));
        assertEquals(p[2], PlayerTracker.nearestEnemy(g, p[0]).orElseThrow(), "o mais perto é quem rastreia");

        // segurando a bússola, a agulha se atualiza sozinha
        p[0].getInventory().setItemInMainHand(SpecialItems.playerCompass(plugin.services().messages().get()));
        server.getScheduler().performTicks(11);
        assertEquals(p[2].getLocation().getBlockX(), p[0].getCompassTarget().getBlockX());
        assertEquals(p[2].getLocation().getBlockZ(), p[0].getCompassTarget().getBlockZ());

        // o alvo se afasta: passa a apontar para o outro
        p[2].teleport(base.clone().add(0, 0, 50));
        server.getScheduler().performTicks(11);
        assertEquals(p[1].getLocation().getBlockX(), p[0].getCompassTarget().getBlockX());
    }

    @Test
    void afterBloodbathDeathEliminates() {
        BrGame g = openRoom("solo");
        PlayerMock[] p = join(g, 3, "Mine");
        startAndOpen(g);
        untilElapsed(g, PVP_OFF);
        assertEquals(BrPhase.MINING, g.phase());
        g.match().handleDeath(p[2].getUniqueId(), br.com.laboon.game.death.DeathCause.FALL, null);
        assertEquals(PlayerState.SPECTATING, g.participant(p[2].getUniqueId()).orElseThrow().laboon().getState(),
                "fora do primeiro PvP não renasce");
    }

    @Test
    void legendaryRecipesAreRegistered() {
        openRoom("solo");
        for (Legendary l : Legendary.values()) {
            var recipe = Bukkit.getRecipe(SpecialItems.recipeKey(l));
            assertNotNull(recipe, "receita de " + l.id());
            assertEquals(l, SpecialItems.legendaryOf(recipe.getResult()).orElseThrow());
            assertEquals(l, SpecialItems.legendaryOf(recipe).orElseThrow());
        }
    }
}
