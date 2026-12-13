package br.com.laboon.battleroyale.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.WorldInfo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

/** Escolha de semente com o gerador de outro plugin: só pelos biomas, sem criar mundo. */
class SeedChoiceTest {

    @BeforeEach
    void mock() {
        MockBukkit.mock();
    }

    @AfterEach
    void unmock() {
        MockBukkit.unmock();
    }

    /** Oceano em toda semente que não é múltipla de 4; terra nas outras. */
    private static BiomeProvider oceanUnlessMultipleOf4(AtomicInteger calls) {
        return new BiomeProvider() {
            @Override
            public Biome getBiome(WorldInfo info, int x, int y, int z) {
                calls.incrementAndGet();
                return Math.floorMod(info.getSeed(), 4) == 0 ? Biome.PLAINS : Biome.OCEAN;
            }

            @Override
            public List<Biome> getBiomes(WorldInfo info) {
                return List.of(Biome.PLAINS, Biome.OCEAN);
            }
        };
    }

    @Test
    void keepsTestingUntilASeedWithLittleWater() {
        WorldSettings s = WorldSettings.DEFAULT;
        WorldFactory.SeedChoice choice = WorldFactory.chooseSeed(oceanUnlessMultipleOf4(new AtomicInteger()), s);
        // com 16 tentativas a chance de não achar terra é (3/4)^16, ~1%; repete até achar para o teste não oscilar
        for (int i = 0; i < 20 && choice.water() > 0; i++) choice = WorldFactory.chooseSeed(oceanUnlessMultipleOf4(new AtomicInteger()), s);
        assertEquals(0, Math.floorMod(choice.seed(), 4), "ficou com a semente de terra");
        assertEquals(0.0, choice.water());
        assertTrue(choice.attempts() <= s.generatorSeedAttempts());
    }

    @Test
    void oneAttemptOnlyTestsOneSeed() {
        WorldSettings d = WorldSettings.DEFAULT;
        WorldSettings one = new WorldSettings(d.prefix(), d.borderRadius(), d.pregenRadius(), d.seedAttempts(), d.flatRadius(),
                d.cageRadius(), d.cornucopiaChests(), d.surfaceRuins(), d.caveRuins(), d.deathmatchRadius(),
                d.deathmatchDistance(), d.generator(), d.ores(), 1);
        AtomicInteger calls = new AtomicInteger();
        WorldFactory.SeedChoice choice = WorldFactory.chooseSeed(oceanUnlessMultipleOf4(calls), one);
        assertEquals(1, choice.attempts());
        assertTrue(calls.get() > 0);
    }

    @Test
    void seedInfoCarriesTheSeed() {
        WorldInfo info = WorldFactory.seedInfo(123456789L);
        assertEquals(123456789L, info.getSeed());
        assertEquals(World.Environment.NORMAL, info.getEnvironment());
        assertTrue(info.getMaxHeight() > info.getMinHeight());
        assertEquals(info.getUID(), WorldFactory.seedInfo(123456789L).getUID());
    }
}
