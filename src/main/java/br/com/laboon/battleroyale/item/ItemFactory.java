package br.com.laboon.battleroyale.item;

import br.com.laboon.battleroyale.util.Keys;
import br.com.laboon.battleroyale.util.Text;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/** {@link ItemSpec} → {@link ItemStack}. Encantamentos e efeitos desconhecidos são ignorados com aviso. */
public final class ItemFactory {

    /** Itens especiais do SkyWars (marcados no PDC). */
    public static final String CORRUPTED_PEARL = "corrupted_pearl";

    private final Logger logger;
    private final Map<String, String> specialNames;

    /** @param specialNames nome exibido de cada item especial (messages.yml) */
    public ItemFactory(Logger logger, Map<String, String> specialNames) {
        this.logger = logger;
        this.specialNames = Map.copyOf(specialNames);
    }

    public ItemStack create(ItemSpec spec, int amount) {
        Material material = Material.matchMaterial(spec.material());
        if (material == null) throw new IllegalArgumentException("material desconhecido: " + spec.material());
        if (spec.potion() != null && material == Material.POTION && spec.potion().splash()) material = Material.SPLASH_POTION;
        ItemStack item = new ItemStack(material, Math.max(1, Math.min(amount, material.getMaxStackSize())));
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        for (Map.Entry<String, Integer> e : spec.enchants().entrySet()) {
            Enchantment ench = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(e.getKey()));
            if (ench == null) {
                logger.warning("Encantamento desconhecido: " + e.getKey());
                continue;
            }
            if (meta instanceof EnchantmentStorageMeta book) book.addStoredEnchant(ench, e.getValue(), true);
            else meta.addEnchant(ench, e.getValue(), true);
        }
        if (spec.potion() != null && meta instanceof PotionMeta potion) {
            PotionEffectType type = Registry.MOB_EFFECT.get(NamespacedKey.minecraft(spec.potion().effect()));
            if (type == null) {
                logger.warning("Efeito desconhecido: " + spec.potion().effect());
            } else {
                int duration = type.isInstant() ? 1 : Math.max(20, spec.potion().durationTicks());
                potion.addCustomEffect(new PotionEffect(type, duration, spec.potion().amplifier()), true);
                potion.setColor(type.getColor());
                if (spec.name() == null) {
                    potion.customName(Text.item("<white>" + effectName(spec.potion().effect()) + " " + roman(spec.potion().amplifier() + 1)
                            + (spec.potion().splash() ? " <gray>(arremesso)" : "")));
                }
            }
        }
        if (spec.special() != null && specialNames.containsKey(spec.special())) {
            meta.customName(Text.item(specialNames.get(spec.special())));
        }
        if (spec.name() != null) meta.customName(Text.item(spec.name()));
        if (!spec.lore().isEmpty()) meta.lore(Text.items(spec.lore()));
        item.setItemMeta(meta);
        if (spec.special() != null) Keys.set(item, Keys.special(), spec.special());
        return item;
    }

    public ItemStack create(ItemSpec spec) {
        return create(spec, spec.min());
    }

    /**
     * A quantidade inteira, em quantos itens forem precisos: poções e baldes não empilham, então "2 poções" são
     * dois itens.
     */
    public java.util.List<ItemStack> createAll(ItemSpec spec, int amount) {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        ItemStack first = create(spec, amount);
        int max = Math.max(1, first.getMaxStackSize());
        int left = Math.max(1, amount);
        while (left > 0) {
            ItemStack stack = first.clone();
            stack.setAmount(Math.min(max, left));
            out.add(stack);
            left -= stack.getAmount();
        }
        return out;
    }

    static String effectName(String key) {
        return switch (key) {
            case "speed" -> "Poção de Velocidade";
            case "regeneration" -> "Poção de Regeneração";
            case "instant_health" -> "Poção de Cura";
            case "resistance" -> "Poção de Resistência";
            case "strength" -> "Poção de Força";
            case "fire_resistance" -> "Poção de Resistência ao Fogo";
            default -> "Poção de " + key.replace('_', ' ');
        };
    }

    public static String roman(int n) {
        return switch (n) {
            case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; case 4 -> "IV"; case 5 -> "V";
            default -> String.valueOf(n);
        };
    }

    /** "Sharpness I, Unbreaking V" para as descrições. */
    public static String describeEnchants(Map<String, Integer> enchants) {
        StringBuilder sb = new StringBuilder();
        enchants.forEach((k, v) -> {
            if (!sb.isEmpty()) sb.append(", ");
            String name = k.replace('_', ' ');
            sb.append(Character.toUpperCase(name.charAt(0))).append(name.substring(1)).append(' ').append(roman(v));
        });
        return sb.toString();
    }

    public static String describe(ItemSpec spec, int amount) {
        StringBuilder sb = new StringBuilder();
        if (amount > 1) sb.append(amount).append("x ");
        if (spec.special() != null) {
            sb.append(spec.special().replace('_', ' '));
        } else if (spec.potion() != null) {
            sb.append(effectName(spec.potion().effect())).append(' ').append(roman(spec.potion().amplifier() + 1));
            if (spec.potion().splash()) sb.append(" (arremesso)");
            if (spec.potion().durationTicks() > 20) sb.append(" ").append(spec.potion().durationTicks() / 20).append("s");
        } else {
            String m = spec.material().toLowerCase(Locale.ROOT).replace('_', ' ');
            sb.append(Character.toUpperCase(m.charAt(0))).append(m.substring(1));
        }
        if (!spec.enchants().isEmpty()) sb.append(" (").append(describeEnchants(spec.enchants())).append(")");
        return sb.toString();
    }
}
