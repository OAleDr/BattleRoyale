package br.com.laboon.battleroyale.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import br.com.laboon.battleroyale.game.BrGame;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

/**
 * Gerador de outro plugin ({@code world.generator: "Terra:OVERWORLD"}): as sementes são testadas pelos biomas em
 * segundo plano e só o mundo escolhido é criado.
 */
class ExternalGeneratorIT extends BattleRoyaleTestBase {

    /** Um "Terra" de mentira: oceano em toda semente ímpar. */
    public static class FakeTerra extends JavaPlugin {
        @Override
        public ChunkGenerator getDefaultWorldGenerator(String worldName, String id) {
            return new ChunkGenerator() {
                @Override
                public BiomeProvider getDefaultBiomeProvider(WorldInfo info) {
                    return new BiomeProvider() {
                        @Override
                        public Biome getBiome(WorldInfo w, int x, int y, int z) {
                            return (w.getSeed() & 1) == 0 ? Biome.SAVANNA : Biome.DEEP_OCEAN;
                        }

                        @Override
                        public List<Biome> getBiomes(WorldInfo w) {
                            return List.of(Biome.SAVANNA, Biome.DEEP_OCEAN);
                        }
                    };
                }
            };
        }
    }

    /** Como o openRoom, mas espera pelo relógio: as sementes são testadas numa thread de verdade. */
    private BrGame openRoomWaiting() {
        java.util.concurrent.CompletableFuture<java.util.Optional<BrGame>> f = plugin.rooms().open(mode("solo"));
        long deadline = System.currentTimeMillis() + 30_000;
        while (!f.isDone() && System.currentTimeMillis() < deadline) {
            server.getScheduler().performTicks(1);
            try {
                Thread.sleep(2);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        org.junit.jupiter.api.Assertions.assertTrue(f.isDone(), "a sala não ficou pronta");
        return f.join().orElseThrow(() -> new AssertionError("sala não abriu"));
    }

    @Test
    void choosesALandSeedAndCreatesOnlyThatWorld() {
        MockBukkit.loadWith(FakeTerra.class, new PluginDescriptionFile("Terra", "1.0", FakeTerra.class.getName()));
        long before = Bukkit.getWorlds().stream().filter(w -> w.getName().startsWith("br_")).count();
        // 4 salas: testando uma semente só (o caminho antigo, seed-attempts: 1 nos testes), todas pares seria 1 em 16
        for (int room = 1; room <= 4; room++) {
            BrGame g = openRoomWaiting();
            World w = g.world();
            assertNotNull(w);
            assertEquals(0, w.getSeed() & 1, "semente de terra (par) na sala " + room);
            assertEquals(before + room, Bukkit.getWorlds().stream().filter(x -> x.getName().startsWith("br_")).count(),
                    "só o mundo escolhido foi criado");
        }
    }
}
