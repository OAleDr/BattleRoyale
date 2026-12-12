package br.com.laboon.battleroyale.world;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.ChunkGenerator;

import java.util.List;
import java.util.Random;

/**
 * Gerador do mundo de uma partida: o terreno vanilla inteiro (biomas, relevo, cavernas, minérios, árvores e
 * animais), sem as estruturas vanilla (vilas, templos, minas) — o loot do mapa vem só dos baús do Battle Royale —
 * com minérios extras nas paredes de pedra, para a fase de mineração render, e com as ruínas do Battle Royale.
 * O spawn do mundo fica fixo no centro (0,0): o servidor não perde segundos procurando um lugar para ele.
 */
public final class BrChunkGenerator extends ChunkGenerator {

    private final List<BlockPopulator> populators;

    public BrChunkGenerator(List<BlockPopulator> populators) {
        this.populators = List.copyOf(populators);
    }

    @Override public boolean shouldGenerateNoise() { return true; }
    @Override public boolean shouldGenerateSurface() { return true; }
    @Override public boolean shouldGenerateCaves() { return true; }
    @Override public boolean shouldGenerateDecorations() { return true; }
    @Override public boolean shouldGenerateMobs() { return true; }
    @Override public boolean shouldGenerateStructures() { return false; }

    @Override
    public List<BlockPopulator> getDefaultPopulators(World world) {
        return populators;
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        return new Location(world, 0.5, 100, 0.5);
    }
}
