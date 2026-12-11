package br.com.laboon.battleroyale.loot;

import br.com.laboon.battleroyale.config.DefaultResources;
import br.com.laboon.battleroyale.item.ItemSpec;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LootGeneratorTest {

    private final LootTables tables = LootTables.load(DefaultResources.yaml("loot.yml"), DefaultResources.parser(), new ArrayList<>());
    private final LootGenerator generator = new LootGenerator();

    private List<List<LootDrop>> island(String table, long seed, LootState state) {
        LootTable t = tables.find(table).orElseThrow();
        List<Long> seeds = List.of(LootGenerator.seed(seed, "c1", LootPhase.INITIAL), LootGenerator.seed(seed, "c2", LootPhase.INITIAL),
                LootGenerator.seed(seed, "c3", LootPhase.INITIAL));
        return generator.group(t, ChestType.FIELD, "solo", seeds, state);
    }

    @Test
    void sameSeedSameLoot() {
        assertEquals(describe(island("normal-field-initial", 42, new LootState())), describe(island("normal-field-initial", 42, new LootState())));
        assertNotEquals(describe(island("normal-field-initial", 42, new LootState())), describe(island("normal-field-initial", 43, new LootState())));
    }

    @Test
    void fieldChestsAlwaysHaveAWeaponAndMinimumBlocks() {
        for (long seed = 0; seed < 500; seed++) {
            for (String table : List.of("normal-field-initial")) {
                List<List<LootDrop>> chests = island(table, seed, new LootState());
                assertTrue(chests.stream().flatMap(List::stream).anyMatch(d -> d.item().group() == LootGroup.WEAPON), table + " " + seed);
                int blocks = chests.stream().flatMap(List::stream).filter(d -> d.item().group() == LootGroup.BLOCKS).mapToInt(LootDrop::amount).sum();
                assertTrue(blocks >= tables.find(table).orElseThrow().minBlocks(), table + " " + seed + " blocos=" + blocks);
            }
        }
    }

    @Test
    void noDuplicateArmorPieceInAChest() {
        for (long seed = 0; seed < 500; seed++) {
            for (List<LootDrop> chest : island("normal-field-initial", seed, new LootState())) {
                Set<ItemSpec.ArmorSlot> seen = EnumSet.noneOf(ItemSpec.ArmorSlot.class);
                for (LootDrop d : chest) {
                    ItemSpec.ArmorSlot slot = d.item().spec().armorSlot();
                    if (slot != null) assertTrue(seen.add(slot), "peça repetida no baú, semente " + seed);
                }
            }
        }
    }

    @Test
    void chestsInAGroupDiffer() {
        int identical = 0;
        for (long seed = 0; seed < 200; seed++) {
            List<List<LootDrop>> c = island("normal-field-initial", seed, new LootState());
            if (describe(List.of(c.get(0))).equals(describe(List.of(c.get(1))))) identical++;
        }
        assertTrue(identical < 5, "baús iguais demais: " + identical);
    }

    @Test
    void enderPearlsRespectGlobalLimitPerMatchAndStayInTheMiddle() {
        LootTable middle = tables.find("normal-middle-refill").orElseThrow();
        int limit = middle.globalLimits().get("ENDER_PEARL");
        boolean anyPearl = false;
        for (long seed = 0; seed < 200; seed++) {
            LootState state = new LootState();
            List<Long> seeds = new ArrayList<>();
            for (int i = 0; i < 8; i++) seeds.add(LootGenerator.seed(seed, "m" + i, LootPhase.REFILL));
            int pearls = generator.group(middle, ChestType.MIDDLE, "solo", seeds, state).stream().flatMap(List::stream)
                    .filter(d -> d.item().spec().material().equals("ENDER_PEARL")).mapToInt(LootDrop::amount).sum();
            assertTrue(pearls <= limit, "pearls=" + pearls);
            anyPearl |= pearls > 0;
        }
        assertTrue(anyPearl, "o refill da Cornucópia deve oferecer ender pearls");
        // a mesma tabela num baú do mapa: o item exclusivo do centro não entra
        List<Long> seeds = new ArrayList<>();
        for (int i = 0; i < 50; i++) seeds.add((long) i);
        assertTrue(generator.group(middle, ChestType.FIELD, "solo", seeds, new LootState()).stream().flatMap(List::stream)
                .noneMatch(d -> d.item().spec().material().equals("ENDER_PEARL")));
    }

    @Test
    void specialItemsPerChestAreCapped() {
        LootTable t = tables.find("normal-middle-refill").orElseThrow();
        for (long seed = 0; seed < 300; seed++) {
            List<LootDrop> chest = generator.group(t, ChestType.MIDDLE, "solo", List.of(seed), new LootState()).getFirst();
            long specials = chest.stream().filter(d -> d.item().group() == LootGroup.SPECIAL).count();
            assertTrue(specials <= t.maxSpecialPerChest());
        }
    }

    @Test
    void modeRestrictedItemsOnlyInTheirMode() {
        LootItem onlyInsane = new LootItem(ItemSpec.of("TNT", 1), LootGroup.UTILITY, 100, 1, Rarity.COMMON, Set.of("solo_insane"), Set.of(), null);
        LootItem any = new LootItem(ItemSpec.of("STONE", 16), LootGroup.BLOCKS, 1, 1, Rarity.COMMON, Set.of(), Set.of(), null);
        LootTable t = new LootTable("t", 3, 3, 1, false, 0, Map.of(), List.of(onlyInsane, any));
        Set<String> normal = new HashSet<>(), insane = new HashSet<>();
        for (long s = 0; s < 50; s++) {
            generator.group(t, ChestType.MIDDLE, "solo", List.of(s), new LootState()).getFirst().forEach(d -> normal.add(d.item().spec().material()));
            generator.group(t, ChestType.MIDDLE, "solo_insane", List.of(s), new LootState()).getFirst().forEach(d -> insane.add(d.item().spec().material()));
        }
        assertEquals(Set.of("STONE"), normal);
        assertTrue(insane.contains("TNT"));
    }

    private static List<String> describe(List<List<LootDrop>> chests) {
        List<String> out = new ArrayList<>();
        for (List<LootDrop> c : chests) out.add(c.stream().map(d -> d.item().spec().material() + "x" + d.amount() + d.item().spec().enchants()).toList().toString());
        return out;
    }
}
