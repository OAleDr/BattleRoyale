package br.com.laboon.battleroyale.world;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Baús das ruínas, que surgem conforme o mapa é gerado ({@link RuinPopulator}, fora da thread principal). Cada baú
 * fica pendente até alguém abri-lo pela primeira vez: aí recebe o loot da fase atual da partida. Assim um mapa de
 * 2000×2000 blocos não precisa existir inteiro antes da partida.
 */
public final class LazyChests {

    public static final LazyChests INSTANCE = new LazyChests();

    private final Map<String, Set<Long>> all = new ConcurrentHashMap<>();
    private final Map<String, Set<Long>> pending = new ConcurrentHashMap<>();

    LazyChests() {}

    static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    /** Baú novo de uma ruína (chamado durante a geração do chunk). */
    public void add(String world, int x, int y, int z) {
        long k = key(x, y, z);
        all.computeIfAbsent(world, w -> ConcurrentHashMap.newKeySet()).add(k);
        pending.computeIfAbsent(world, w -> ConcurrentHashMap.newKeySet()).add(k);
    }

    /** Tira o baú da fila: true só na primeira vez (é quem deve receber o loot). */
    public boolean take(String world, int x, int y, int z) {
        Set<Long> set = pending.get(world);
        return set != null && set.remove(key(x, y, z));
    }

    /** Baú gerado por uma ruína (aberto ou não). */
    public boolean contains(String world, int x, int y, int z) {
        Set<Long> set = all.get(world);
        return set != null && set.contains(key(x, y, z));
    }

    /** Quantos baús de ruína o mundo já gerou. */
    public int count(String world) {
        Set<Long> set = all.get(world);
        return set == null ? 0 : set.size();
    }

    /** Mundo descartado: esquece os baús dele. */
    public void forget(String world) {
        all.remove(world);
        pending.remove(world);
    }
}
