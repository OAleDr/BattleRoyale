package br.com.laboon.battleroyale.world;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Como o mundo de cada partida é gerado ({@code world:} no config.yml).
 *
 * @param borderRadius       raio da borda no começo (área jogável: um quadrado de 2×raio de lado)
 * @param pregenMargin       blocos além da borda gerados antes da partida (sem travar quando alguém corre até a borda)
 * @param centerSearch       quantos lugares testar para o centro (o melhor tem menos oceano e rio)
 * @param flatRadius         raio aplainado em volta da Cornucópia
 * @param cageRadius         raio do círculo de jaulas (mínimo; cresce se houver muitas jaulas)
 * @param cornucopiaChests   baús da Cornucópia
 * @param surfaceRuins       ruínas na superfície (cada uma com 1 ou 2 baús)
 * @param caveRuins          acampamentos de mineiro dentro das cavernas (1 baú cada)
 * @param deathmatchRadius   raio da arena do deathmatch
 * @param deathmatchDistance distância da arena até a borda do mapa (longe o bastante para ninguém ver)
 * @param ores               minérios extras
 */
public record WorldSettings(String prefix, int borderRadius, int pregenMargin, int centerSearch, int flatRadius,
                            int cageRadius, int cornucopiaChests, int surfaceRuins, int caveRuins, int deathmatchRadius,
                            int deathmatchDistance, OrePopulator.Settings ores) {

    public static final WorldSettings DEFAULT = new WorldSettings("br_", 160, 32, 40, 22, 15, 12, 16, 10, 18, 220,
            OrePopulator.Settings.defaults());

    public static WorldSettings load(ConfigurationSection s, List<String> issues) {
        if (s == null) return DEFAULT;
        WorldSettings d = DEFAULT;
        int border = clamp(s.getInt("border-radius", d.borderRadius()), 60, 600, "world.border-radius", issues);
        int flat = clamp(s.getInt("flat-radius", d.flatRadius()), 14, 40, "world.flat-radius", issues);
        int cage = clamp(s.getInt("cage-radius", d.cageRadius()), 8, flat - 4, "world.cage-radius", issues);
        OrePopulator.Settings ores = ores(s.getConfigurationSection("extra-ores"), issues);
        return new WorldSettings(s.getString("folder-prefix", d.prefix()).replaceAll("[^a-z0-9_]", ""),
                border, clamp(s.getInt("pregen-margin", d.pregenMargin()), 0, 96, "world.pregen-margin", issues),
                clamp(s.getInt("center-search", d.centerSearch()), 1, 200, "world.center-search", issues), flat, cage,
                clamp(s.getInt("cornucopia-chests", d.cornucopiaChests()), 1, 24, "world.cornucopia-chests", issues),
                clamp(s.getInt("surface-ruins", d.surfaceRuins()), 0, 60, "world.surface-ruins", issues),
                clamp(s.getInt("cave-ruins", d.caveRuins()), 0, 60, "world.cave-ruins", issues),
                clamp(s.getInt("deathmatch.radius", d.deathmatchRadius()), 10, 40, "world.deathmatch.radius", issues),
                clamp(s.getInt("deathmatch.distance", d.deathmatchDistance()), 120, 2000, "world.deathmatch.distance", issues),
                ores);
    }

    private static OrePopulator.Settings ores(ConfigurationSection s, List<String> issues) {
        OrePopulator.Settings d = OrePopulator.Settings.defaults();
        if (s == null) return d;
        if (!s.getBoolean("enabled", true)) return new OrePopulator.Settings(false, List.of());
        List<OrePopulator.Vein> veins = new ArrayList<>();
        for (OrePopulator.Vein v : d.veins()) {
            String key = v.stone().name().toLowerCase(Locale.ROOT).replace("_ore", "");
            ConfigurationSection o = s.getConfigurationSection(key);
            if (o == null) {
                veins.add(v);
                continue;
            }
            veins.add(new OrePopulator.Vein(v.stone(), v.deepslate(), clamp(o.getInt("per-chunk", v.perChunk()), 0, 30,
                    "world.extra-ores." + key + ".per-chunk", issues), clamp(o.getInt("size", v.size()), 1, 16,
                    "world.extra-ores." + key + ".size", issues), v.minY(), v.maxY(),
                    Math.max(0, Math.min(1, o.getDouble("chance", v.chance())))));
        }
        return new OrePopulator.Settings(true, veins);
    }

    private static int clamp(int v, int min, int max, String key, List<String> issues) {
        if (v < min || v > max) {
            issues.add(key + " deve ficar entre " + min + " e " + max + " (usando " + Math.max(min, Math.min(max, v)) + ")");
        }
        return Math.max(min, Math.min(max, v));
    }
}
