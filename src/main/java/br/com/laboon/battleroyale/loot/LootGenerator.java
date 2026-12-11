package br.com.laboon.battleroyale.loot;

import br.com.laboon.battleroyale.item.ItemSpec;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Sorteio do conteúdo dos baús, sem Bukkit (testável e reproduzível pela semente).
 * <p>
 * Regras:
 * <ol>
 *     <li>sorteio ponderado pelo {@link LootItem#weight()} e depois a {@link LootItem#chance()} do item;</li>
 *     <li>nunca duas peças da mesma parte de armadura no mesmo baú;</li>
 *     <li>no máximo {@link LootTable#maxSpecialPerChest()} itens SPECIAL por baú;</li>
 *     <li>limites globais da partida ({@link LootTable#globalLimits()}) contados em {@link LootState};</li>
 *     <li>só entram itens permitidos para o modo e a categoria do baú (itens do centro nunca vão às ilhas);</li>
 *     <li>no conjunto de baús de uma ilha: pelo menos uma arma e {@link LootTable#minBlocks()} blocos, se a tabela
 *     pedir.</li>
 * </ol>
 * Cada baú usa a própria sequência aleatória derivada da semente da partida, do baú e da fase: a mesma semente
 * reproduz o mesmo loot, e baús diferentes têm conteúdos diferentes.
 */
public final class LootGenerator {

    /** Tentativas extras por item sorteado quando uma regra recusa o item. */
    private static final int RETRIES = 6;

    /**
     * Conteúdo de um grupo de baús (os baús espalhados, ou os da Cornucópia).
     *
     * @param chestSeeds uma semente por baú (ver {@link #seed})
     */
    public List<List<LootDrop>> group(LootTable table, ChestType type, String modeId, List<Long> chestSeeds,
                                      LootState state) {
        List<LootItem> pool = table.items().stream().filter(i -> i.allows(modeId, type)).toList();
        List<List<LootDrop>> chests = new ArrayList<>();
        List<Random> randoms = new ArrayList<>();
        for (long seed : chestSeeds) {
            Random random = new Random(seed);
            randoms.add(random);
            chests.add(chest(table, pool, random, state));
        }
        if (!chests.isEmpty() && type == ChestType.FIELD) {
            Random random = randoms.getFirst();
            if (table.guaranteeWeapon()) guaranteeWeapon(pool, chests, random, state, table);
            if (table.minBlocks() > 0) guaranteeBlocks(pool, chests, random, table.minBlocks());
        }
        return chests;
    }

    /** Conteúdo de um único baú. */
    public List<LootDrop> chest(LootTable table, List<LootItem> pool, Random random, LootState state) {
        List<LootDrop> out = new ArrayList<>();
        if (pool.isEmpty()) return out;
        int rolls = table.minRolls() + (table.maxRolls() > table.minRolls()
                ? random.nextInt(table.maxRolls() - table.minRolls() + 1) : 0);
        Set<ItemSpec.ArmorSlot> armor = EnumSet.noneOf(ItemSpec.ArmorSlot.class);
        int specials = 0;
        for (int roll = 0; roll < rolls; roll++) {
            for (int attempt = 0; attempt <= RETRIES; attempt++) {
                LootItem item = pick(pool, random);
                if (random.nextDouble() >= item.chance()) break; // rodada vazia: dá variedade aos baús
                ItemSpec.ArmorSlot slot = item.spec().armorSlot();
                if (slot != null && armor.contains(slot)) continue;
                if (item.group() == LootGroup.SPECIAL && specials >= table.maxSpecialPerChest()) continue;
                int amount = amount(item, random);
                amount = clampToLimit(table, item, amount, state);
                if (amount <= 0) continue;
                if (slot != null) armor.add(slot);
                if (item.group() == LootGroup.SPECIAL) specials++;
                state.add(item.limit(), amount);
                out.add(new LootDrop(item, amount));
                break;
            }
        }
        return out;
    }

    private static int clampToLimit(LootTable table, LootItem item, int amount, LootState state) {
        Integer limit = table.globalLimits().get(item.limit());
        if (limit == null) return amount;
        return Math.min(amount, limit - state.count(item.limit()));
    }

    private void guaranteeWeapon(List<LootItem> pool, List<List<LootDrop>> chests, Random random, LootState state,
                                 LootTable table) {
        boolean has = chests.stream().flatMap(List::stream).anyMatch(d -> d.item().group() == LootGroup.WEAPON);
        if (has) return;
        List<LootItem> weapons = pool.stream().filter(i -> i.group() == LootGroup.WEAPON).toList();
        if (weapons.isEmpty()) return;
        LootItem item = pick(weapons, random);
        int amount = Math.max(1, clampToLimit(table, item, amount(item, random), state));
        state.add(item.limit(), amount);
        chests.get(random.nextInt(chests.size())).add(new LootDrop(item, amount));
    }

    private void guaranteeBlocks(List<LootItem> pool, List<List<LootDrop>> chests, Random random, int minBlocks) {
        int blocks = chests.stream().flatMap(List::stream).filter(d -> d.item().group() == LootGroup.BLOCKS)
                .mapToInt(LootDrop::amount).sum();
        List<LootItem> options = pool.stream().filter(i -> i.group() == LootGroup.BLOCKS).toList();
        if (options.isEmpty()) return;
        while (blocks < minBlocks) {
            LootItem item = pick(options, random);
            int amount = Math.min(64, Math.max(amount(item, random), Math.min(64, minBlocks - blocks)));
            chests.get(random.nextInt(chests.size())).add(new LootDrop(item, amount));
            blocks += amount;
        }
    }

    private static int amount(LootItem item, Random random) {
        int min = item.spec().min(), max = item.spec().max();
        return max > min ? min + random.nextInt(max - min + 1) : min;
    }

    static LootItem pick(List<LootItem> pool, Random random) {
        int total = 0;
        for (LootItem i : pool) total += i.weight();
        int r = random.nextInt(total);
        for (LootItem i : pool) {
            r -= i.weight();
            if (r < 0) return i;
        }
        return pool.getLast();
    }

    /** Semente de um baú numa fase, derivada da semente da partida. */
    public static long seed(long matchSeed, String chestId, LootPhase phase) {
        long h = matchSeed * 0x9E3779B97F4A7C15L;
        h ^= chestId.hashCode() * 0xC2B2AE3D27D4EB4FL;
        h ^= (phase.ordinal() + 1L) * 0x165667B19E3779F9L;
        return h ^ (h >>> 31);
    }
}
