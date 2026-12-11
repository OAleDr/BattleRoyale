package br.com.laboon.battleroyale.item;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Item descrito na configuração (loot, kits): material, quantidade, encantamentos, poção e itens especiais. Pura,
 * sem Bukkit: a conversão para {@code ItemStack} fica no {@link ItemFactory}.
 *
 * @param material    nome do material (validado no carregamento)
 * @param min         quantidade mínima
 * @param max         quantidade máxima (igual a {@code min} para quantidade fixa)
 * @param enchants    encantamento (chave do registro) → nível
 * @param potion      poção, ou {@code null}
 * @param name        nome exibido (MiniMessage), ou {@code null}
 * @param lore        linhas da descrição (MiniMessage)
 * @param special     item especial do SkyWars ({@code corrupted_pearl}), ou {@code null}
 */
public record ItemSpec(String material, int min, int max, Map<String, Integer> enchants, PotionSpec potion,
                       String name, List<String> lore, String special) {

    public ItemSpec {
        material = Objects.requireNonNull(material, "material").toUpperCase(Locale.ROOT);
        if (min < 1 || max < min) throw new IllegalArgumentException("quantidade inválida: " + min + "-" + max);
        enchants = Map.copyOf(enchants == null ? Map.of() : enchants);
        lore = List.copyOf(lore == null ? List.of() : lore);
        special = special == null || special.isBlank() ? null : special.toLowerCase(Locale.ROOT);
    }

    public static ItemSpec of(String material, int amount) {
        return new ItemSpec(material, amount, amount, Map.of(), null, null, List.of(), null);
    }

    /** Peça de armadura (para não repetir capacete, peitoral, calça ou bota no mesmo baú). */
    public ArmorSlot armorSlot() {
        return ArmorSlot.of(material);
    }

    public enum ArmorSlot {
        HELMET, CHESTPLATE, LEGGINGS, BOOTS;

        public static ArmorSlot of(String material) {
            for (ArmorSlot slot : values()) {
                if (material.endsWith("_" + slot.name())) return slot;
            }
            return null;
        }
    }
}
