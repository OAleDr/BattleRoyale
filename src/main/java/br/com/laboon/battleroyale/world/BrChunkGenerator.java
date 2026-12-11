package br.com.laboon.battleroyale.world;

import org.bukkit.World;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.ChunkGenerator;

import java.util.List;

/**
 * Gerador do mundo de uma partida: o terreno vanilla inteiro (biomas, relevo, cavernas, minérios, árvores e
 * animais), sem as estruturas vanilla (vilas, templos, minas) — o loot do mapa vem só dos baús do Battle Royale —
 * e com minérios extras nas paredes de pedra, para a fase de mineração render.
 */
public final class BrChunkGenerator extends ChunkGenerator {

    private final OrePopulator.Settings ores;

    public BrChunkGenerator(OrePopulator.Settings ores) {
        this.ores = ores;
    }

    @Override public boolean shouldGenerateNoise() { return true; }
    @Override public boolean shouldGenerateSurface() { return true; }
    @Override public boolean shouldGenerateCaves() { return true; }
    @Override public boolean shouldGenerateDecorations() { return true; }
    @Override public boolean shouldGenerateMobs() { return true; }
    @Override public boolean shouldGenerateStructures() { return false; }

    @Override
    public List<BlockPopulator> getDefaultPopulators(World world) {
        return ores.enabled() ? List.of(new OrePopulator(ores)) : List.of();
    }
}
