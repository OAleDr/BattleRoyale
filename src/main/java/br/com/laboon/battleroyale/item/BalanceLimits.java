package br.com.laboon.battleroyale.item;

import org.bukkit.configuration.ConfigurationSection;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Limites de equilíbrio do PvP ({@code balance} do config.yml): nível máximo de cada encantamento e de cada poção.
 * Valem para o loot e para os kits; itens acima do limite são reduzidos no carregamento (com aviso).
 */
public final class BalanceLimits {

    private final Map<String, Integer> enchants;
    private final Map<String, Integer> potions;
    private final int defaultEnchant;

    public BalanceLimits(Map<String, Integer> enchants, Map<String, Integer> potions, int defaultEnchant) {
        this.enchants = Map.copyOf(enchants);
        this.potions = Map.copyOf(potions);
        this.defaultEnchant = defaultEnchant;
    }

    public static BalanceLimits defaults() {
        return new BalanceLimits(Map.of("sharpness", 3, "protection", 4, "power", 3, "unbreaking", 5,
                "feather_falling", 4, "blast_protection", 4, "projectile_protection", 4, "knockback", 1,
                "efficiency", 3, "fire_aspect", 1), Map.of("speed", 1, "regeneration", 1, "instant_health", 1,
                "resistance", 0, "slowness", 4), 3);
    }

    public static BalanceLimits load(ConfigurationSection s) {
        if (s == null) return defaults();
        BalanceLimits d = defaults();
        Map<String, Integer> enchants = new HashMap<>(d.enchants);
        Map<String, Integer> potions = new HashMap<>(d.potions);
        ConfigurationSection e = s.getConfigurationSection("max-enchant-level");
        if (e != null) for (String k : e.getKeys(false)) enchants.put(k.toLowerCase(Locale.ROOT), e.getInt(k));
        ConfigurationSection p = s.getConfigurationSection("max-potion-amplifier");
        if (p != null) for (String k : p.getKeys(false)) potions.put(k.toLowerCase(Locale.ROOT), p.getInt(k));
        return new BalanceLimits(enchants, potions, s.getInt("default-max-enchant-level", d.defaultEnchant));
    }

    public int cap(String enchant, int level) {
        return Math.max(0, Math.min(level, enchants.getOrDefault(enchant, defaultEnchant)));
    }

    public int capPotion(String effect, int amplifier) {
        return Math.max(0, Math.min(amplifier, potions.getOrDefault(effect, 1)));
    }
}
