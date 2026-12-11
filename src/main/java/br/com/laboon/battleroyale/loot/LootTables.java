package br.com.laboon.battleroyale.loot;

import br.com.laboon.battleroyale.item.ItemSpec;
import br.com.laboon.battleroyale.item.ItemSpecParser;
import org.bukkit.configuration.ConfigurationSection;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Tabelas do loot.yml. Cada modo aponta para um prefixo ({@code loot-table: normal}) e a tabela de um baú é
 * {@code <prefixo>-<categoria>-<fase>}: {@code normal-field-initial}, {@code normal-middle-refill}...
 */
public final class LootTables {

    private final Map<String, LootTable> tables;

    public LootTables(Map<String, LootTable> tables) {
        this.tables = Map.copyOf(tables);
    }

    public Optional<LootTable> find(String id) {
        return Optional.ofNullable(tables.get(id.toLowerCase(Locale.ROOT)));
    }

    /** Tabela de uma categoria e fase para o prefixo do modo. */
    public Optional<LootTable> find(String prefix, ChestType type, LootPhase phase) {
        return find(id(prefix, type, phase));
    }

    public static String id(String prefix, ChestType type, LootPhase phase) {
        return prefix.toLowerCase(Locale.ROOT) + "-" + type.key() + "-" + phase.key();
    }

    public Set<String> ids() {
        return tables.keySet();
    }

    public static LootTables load(ConfigurationSection root, ItemSpecParser parser, List<String> issues) {
        Map<String, LootTable> out = new LinkedHashMap<>();
        ConfigurationSection all = root == null ? null : root.getConfigurationSection("tables");
        if (all == null) {
            issues.add("loot.yml: seção 'tables' ausente");
            return new LootTables(out);
        }
        for (String id : all.getKeys(false)) {
            ConfigurationSection s = all.getConfigurationSection(id);
            if (s == null) continue;
            String where = "loot.yml tables." + id;
            int minRolls = s.getInt("rolls.min", 4), maxRolls = s.getInt("rolls.max", Math.max(minRolls, 7));
            if (minRolls < 0 || maxRolls < minRolls || maxRolls > 27) {
                issues.add(where + ": rolls inválido (usando 4-7)");
                minRolls = 4;
                maxRolls = 7;
            }
            Map<String, Integer> limits = new LinkedHashMap<>();
            ConfigurationSection l = s.getConfigurationSection("global-limits");
            if (l != null) for (String k : l.getKeys(false)) limits.put(k.toUpperCase(Locale.ROOT), Math.max(0, l.getInt(k)));
            java.util.ArrayList<LootItem> items = new java.util.ArrayList<>();
            int i = 0;
            for (Map<?, ?> raw : s.getMapList("items")) {
                String w = where + ".items[" + i++ + "]";
                ItemSpec spec = parser.parse(raw, w, issues);
                if (spec == null) continue;
                try {
                    LootGroup group = LootGroup.valueOf(String.valueOf(raw.containsKey("group") ? raw.get("group") : "UTILITY")
                            .toUpperCase(Locale.ROOT));
                    Rarity rarity = Rarity.valueOf(String.valueOf(raw.containsKey("rarity") ? raw.get("rarity") : "COMMON")
                            .toUpperCase(Locale.ROOT));
                    Set<ChestType> types = EnumSet.noneOf(ChestType.class);
                    if (raw.get("chests") instanceof List<?> c) {
                        for (Object o : c) types.add(ChestType.valueOf(String.valueOf(o).toUpperCase(Locale.ROOT)));
                    }
                    Set<String> modes = new HashSet<>();
                    if (raw.get("modes") instanceof List<?> m) m.forEach(o -> modes.add(String.valueOf(o).toLowerCase(Locale.ROOT)));
                    Object limit = raw.get("limit-key");
                    items.add(new LootItem(spec, group, Math.max(1, ItemSpecParser.intOf(raw.get("weight"), 10)),
                            Math.min(1, Math.max(0.001, ItemSpecParser.doubleOf(raw.get("chance"), 1.0))), rarity, modes, types,
                            limit == null ? null : String.valueOf(limit).toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException e) {
                    issues.add(w + ": " + e.getMessage());
                }
            }
            if (items.isEmpty()) issues.add(where + ": nenhum item válido");
            // itens exclusivos da Cornucópia nunca entram numa tabela dos baús espalhados (e vice-versa)
            ChestType tableType = null;
            for (ChestType t : ChestType.values()) if (id.contains("-" + t.key() + "-")) tableType = t;
            ChestType only = tableType;
            items.removeIf(it -> {
                boolean wrong = only != null && !it.chestTypes().isEmpty() && !it.chestTypes().contains(only);
                if (wrong) issues.add(where + ": " + it.spec().material() + " não é permitido nesta categoria (removido)");
                return wrong;
            });
            out.put(id.toLowerCase(Locale.ROOT), new LootTable(id.toLowerCase(Locale.ROOT), minRolls, maxRolls,
                    Math.max(0, s.getInt("max-special-per-chest", 1)), s.getBoolean("guarantee-weapon", false),
                    Math.max(0, s.getInt("min-blocks", 0)), limits, items));
        }
        return new LootTables(out);
    }
}
