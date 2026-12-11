package br.com.laboon.battleroyale.item;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Lê {@link ItemSpec} do YAML (loot e kits). Valores inválidos viram avisos em {@code issues} e o item é ignorado;
 * níveis de encantamento acima do limite de equilíbrio ({@link BalanceLimits}) são reduzidos.
 * <pre>
 * - material: DIAMOND_SWORD
 *   amount: 1            # ou min/max
 *   enchants: {sharpness: 1}
 *   potion: {effect: speed, amplifier: 0, duration: 1200, splash: false}
 *   special: corrupted_pearl
 * </pre>
 */
public final class ItemSpecParser {

    private final Predicate<String> materialExists;
    private final BalanceLimits limits;

    /** @param materialExists confere o nome do material (Bukkit em produção; qualquer predicado nos testes) */
    public ItemSpecParser(Predicate<String> materialExists, BalanceLimits limits) {
        this.materialExists = materialExists;
        this.limits = limits;
    }

    public ItemSpec parse(Map<?, ?> raw, String where, List<String> issues) {
        Object mat = raw.get("material");
        if (mat == null) {
            issues.add(where + ": material ausente");
            return null;
        }
        String material = String.valueOf(mat).trim().toUpperCase(Locale.ROOT);
        if (!materialExists.test(material)) {
            issues.add(where + ": material desconhecido '" + material + "'");
            return null;
        }
        int amount = intOf(raw.get("amount"), 1);
        int min = intOf(raw.get("min"), amount);
        int max = intOf(raw.get("max"), Math.max(min, amount));
        if (min < 1 || max < min || max > 64) {
            issues.add(where + ": quantidade inválida (" + min + "-" + max + "), usando 1");
            min = 1;
            max = 1;
        }
        Map<String, Integer> enchants = new LinkedHashMap<>();
        if (raw.get("enchants") instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> e : map.entrySet()) {
                String key = String.valueOf(e.getKey()).trim().toLowerCase(Locale.ROOT);
                int level = intOf(e.getValue(), 1);
                int capped = limits.cap(key, level);
                if (capped != level) issues.add(where + ": " + key + " " + level + " acima do limite, usando " + capped);
                if (capped > 0) enchants.put(key, capped);
            }
        }
        PotionSpec potion = null;
        if (raw.get("potion") instanceof Map<?, ?> p) {
            try {
                potion = new PotionSpec(String.valueOf(p.get("effect")), intOf(p.get("amplifier"), 0),
                        intOf(p.get("duration"), 0), Boolean.parseBoolean(String.valueOf(p.get("splash"))));
                int cap = limits.capPotion(potion.effect(), potion.amplifier());
                if (cap != potion.amplifier()) {
                    issues.add(where + ": poção " + potion.effect() + " acima do limite, usando nível " + (cap + 1));
                    potion = new PotionSpec(potion.effect(), cap, potion.durationTicks(), potion.splash());
                }
            } catch (RuntimeException e) {
                issues.add(where + ": poção inválida (" + e.getMessage() + ")");
                return null;
            }
        }
        List<String> lore = new ArrayList<>();
        if (raw.get("lore") instanceof List<?> l) l.forEach(x -> lore.add(String.valueOf(x)));
        Object name = raw.get("name");
        Object special = raw.get("special");
        return new ItemSpec(material, min, max, enchants, potion, name == null ? null : String.valueOf(name), lore,
                special == null ? null : String.valueOf(special));
    }

    /** Lista de itens de uma seção ({@code items:}). */
    public List<ItemSpec> parseList(ConfigurationSection parent, String key, String where, List<String> issues) {
        List<ItemSpec> out = new ArrayList<>();
        int i = 0;
        for (Map<?, ?> raw : parent.getMapList(key)) {
            ItemSpec spec = parse(raw, where + "." + key + "[" + i++ + "]", issues);
            if (spec != null) out.add(spec);
        }
        return out;
    }

    public static int intOf(Object o, int def) {
        if (o instanceof Number n) return n.intValue();
        if (o != null) {
            try {
                return Integer.parseInt(String.valueOf(o).trim());
            } catch (NumberFormatException ignored) {
                return def;
            }
        }
        return def;
    }

    public static double doubleOf(Object o, double def) {
        if (o instanceof Number n) return n.doubleValue();
        if (o != null) {
            try {
                return Double.parseDouble(String.valueOf(o).trim());
            } catch (NumberFormatException ignored) {
                return def;
            }
        }
        return def;
    }
}
