package br.com.laboon.battleroyale.loot;

import br.com.laboon.battleroyale.item.ItemFactory;
import br.com.laboon.battleroyale.map.ChestPoint;
import br.com.laboon.battleroyale.world.LazyChests;
import br.com.laboon.battleroyale.map.Island;
import br.com.laboon.battleroyale.map.BrMap;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.logging.Logger;

/**
 * Baús de UMA partida. Cada baú é o bloco configurado no mapa (por id), no mundo da sala — duas partidas nunca
 * dividem um inventário porque cada sala tem a sua cópia do mapa. O loot sai do {@link LootGenerator} com a
 * semente da partida; o estado dos limites ({@link LootState}) também é desta partida.
 */
public final class ChestService {

    private final World world;
    private final BrMap map;
    private final String modeId;
    private final String lootPrefix;
    private final LootTables tables;
    private final ItemFactory items;
    private final LootGenerator generator = new LootGenerator();
    private final LootState state = new LootState();
    private final long seed;
    private final Logger logger;
    private int filledChests;

    public ChestService(World world, BrMap map, String modeId, String lootPrefix, LootTables tables, ItemFactory items,
                        long seed, Logger logger) {
        this.world = world;
        this.map = map;
        this.modeId = modeId;
        this.lootPrefix = lootPrefix;
        this.tables = tables;
        this.items = items;
        this.seed = seed;
        this.logger = logger;
    }

    public long seed() {
        return seed;
    }

    public LootState state() {
        return state;
    }

    /** Baús abastecidos no último preenchimento. */
    public int filledChests() {
        return filledChests;
    }

    /**
     * Abastece todos os baús do mapa para a fase. O inicial sempre substitui; os refills seguem a política.
     *
     * @return quantos baús foram abastecidos
     */
    public int fill(LootPhase phase, RefillPolicy policy) {
        RefillPolicy effective = phase == LootPhase.INITIAL ? RefillPolicy.REPLACE : policy;
        int count = 0;
        List<ChestPoint> field = new ArrayList<>(map.fieldChests());
        for (Island island : map.islands()) field.addAll(island.chests());
        count += fillGroup(field, ChestType.FIELD, phase, effective);
        count += fillGroup(map.middleChests(), ChestType.MIDDLE, phase, effective);
        filledChests = count;
        return count;
    }

    private int fillGroup(List<ChestPoint> points, ChestType type, LootPhase phase, RefillPolicy policy) {
        if (points.isEmpty()) return 0;
        Optional<LootTable> table = tables.find(lootPrefix, type, phase);
        if (table.isEmpty()) {
            logger.warning("Tabela de loot ausente: " + LootTables.id(lootPrefix, type, phase) + " (baús não abastecidos)");
            return 0;
        }
        List<Long> seeds = points.stream().map(p -> LootGenerator.seed(seed, p.id(), phase)).toList();
        List<List<LootDrop>> drops = generator.group(table.get(), type, modeId, seeds, state);
        for (int i = 0; i < points.size(); i++) {
            Inventory inv = inventory(points.get(i));
            if (policy == RefillPolicy.REPLACE) inv.clear();
            place(inv, drops.get(i), new Random(seeds.get(i) ^ 0x5DEECE66DL));
        }
        return points.size();
    }

    private void place(Inventory inv, List<LootDrop> drops, Random random) {
        List<Integer> slots = new ArrayList<>();
        for (int s = 0; s < inv.getSize(); s++) slots.add(s);
        Collections.shuffle(slots, random);
        int next = 0;
        for (LootDrop drop : drops) {
            List<ItemStack> stacks;
            try {
                stacks = items.createAll(drop.item().spec(), drop.amount());
            } catch (RuntimeException e) {
                logger.warning("Item de loot inválido (" + drop.item().spec().material() + "): " + e.getMessage());
                continue;
            }
            for (ItemStack stack : stacks) {
                while (next < slots.size() && !empty(inv.getItem(slots.get(next)))) next++;
                if (next >= slots.size()) return;
                inv.setItem(slots.get(next++), stack);
            }
        }
    }

    /**
     * Inventário do baú configurado. Se o bloco foi quebrado ou trocado, o baú volta na posição original do mapa.
     */
    public Inventory inventory(ChestPoint point) {
        Block block = world.getBlockAt(point.x(), point.y(), point.z());
        BlockState state = block.getState();
        if (!(state instanceof Container)) {
            block.setType(Material.CHEST, false);
            state = block.getState();
        }
        if (state instanceof Chest chest) return chest.getBlockInventory();
        return ((Container) state).getInventory();
    }

    public boolean isMapChest(Block block) {
        if (!block.getWorld().equals(world)) return false;
        return map.chestAt(block.getX(), block.getY(), block.getZ()).isPresent()
                || LazyChests.INSTANCE.contains(world.getName(), block.getX(), block.getY(), block.getZ());
    }

    /**
     * Baú de ruína aberto pela primeira vez (o bloco e os vizinhos, por causa dos baús duplos): recebe o loot de
     * baú do mapa da fase atual. Os baús das ruínas surgem com o terreno, então não entram no {@link #fill}.
     *
     * @return quantos baús foram abastecidos agora (0 se já tinham sido abertos)
     */
    public int fillRuinChest(Block block, LootPhase phase) {
        if (!block.getWorld().equals(world)) return 0;
        int filled = 0;
        for (int[] d : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            Block b = block.getRelative(d[0], 0, d[1]);
            if (!LazyChests.INSTANCE.take(world.getName(), b.getX(), b.getY(), b.getZ())) continue;
            Optional<LootTable> table = tables.find(lootPrefix, ChestType.FIELD, phase);
            if (table.isEmpty()) {
                logger.warning("Tabela de loot ausente: " + LootTables.id(lootPrefix, ChestType.FIELD, phase) + " (baú de ruína vazio)");
                return filled;
            }
            String id = "ruin_chest_" + b.getX() + "_" + b.getY() + "_" + b.getZ();
            long chestSeed = LootGenerator.seed(seed, id, phase);
            List<LootDrop> drops = generator.group(table.get(), ChestType.FIELD, modeId, List.of(chestSeed), state).get(0);
            BlockState st = b.getState();
            if (!(st instanceof Container)) continue;
            Inventory inv = st instanceof Chest chest ? chest.getBlockInventory() : ((Container) st).getInventory();
            inv.clear();
            place(inv, drops, new Random(chestSeed ^ 0x5DEECE66DL));
            filled++;
        }
        return filled;
    }

    private static boolean empty(ItemStack i) {
        return i == null || i.getType().isAir();
    }
}
