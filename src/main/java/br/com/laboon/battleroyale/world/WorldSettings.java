package br.com.laboon.battleroyale.world;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Como o mundo de cada partida é gerado ({@code world:} no config.yml).
 *
 * @param borderRadius       raio da borda no começo, a partir do centro (0,0): 1000 = mapa de 2000×2000 blocos
 * @param pregenRadius       blocos em volta do centro gerados antes da partida (o resto é gerado conforme o jogo)
 * @param seedAttempts       sementes testadas por sala: fica a primeira com o centro em terra e pouco oceano
 * @param flatRadius         raio aplainado em volta da Cornucópia
 * @param cageRadius         raio do círculo de jaulas (mínimo; cresce se houver muitas jaulas)
 * @param cornucopiaChests   baús da Cornucópia
 * @param surfaceRuins       ruínas na superfície (casa, torre, altar, com baús) a cada 100 chunks
 * @param caveRuins          acampamentos de mineiro nas cavernas (1 baú) a cada 100 chunks
 * @param deathmatchRadius   raio da arena do deathmatch
 * @param deathmatchDistance distância da arena até a borda do mapa (longe o bastante para ninguém ver)
 * @param generator          gerador de outro plugin no formato do bukkit.yml ({@code Terra:OVERWORLD}); vazio = o
 *                           próprio (terreno vanilla sem estruturas)
 * @param ores               minérios extras
 * @param generatorSeedAttempts sementes testadas com o gerador de outro plugin (em segundo plano, só pelos biomas)
 */
public record WorldSettings(String prefix, int borderRadius, int pregenRadius, int seedAttempts, int flatRadius,
                            int cageRadius, int cornucopiaChests, double surfaceRuins, double caveRuins,
                            int deathmatchRadius, int deathmatchDistance, String generator, OrePopulator.Settings ores,
                            int generatorSeedAttempts) {

    public static final WorldSettings DEFAULT = new WorldSettings("br_", 1000, 128, 6, 22, 15, 12, 2.0, 1.2, 18, 220, "",
            OrePopulator.Settings.defaults(), 16);

    /** Raio sem ruínas em volta do centro (Cornucópia, jaulas e a rampa). */
    public int ruinKeepOut() {
        return flatRadius + 40;
    }

    public static WorldSettings load(ConfigurationSection s, List<String> issues) {
        if (s == null) return DEFAULT;
        WorldSettings d = DEFAULT;
        int border = clamp(s.getInt("border-radius", d.borderRadius()), 60, 3000, "world.border-radius", issues);
        int flat = clamp(s.getInt("flat-radius", d.flatRadius()), 14, 40, "world.flat-radius", issues);
        int cage = clamp(s.getInt("cage-radius", d.cageRadius()), 8, flat - 4, "world.cage-radius", issues);
        OrePopulator.Settings ores = ores(s.getConfigurationSection("extra-ores"), issues);
        return new WorldSettings(s.getString("folder-prefix", d.prefix()).replaceAll("[^a-z0-9_]", ""),
                border, clamp(s.getInt("pregen-radius", d.pregenRadius()), 32, 256, "world.pregen-radius", issues),
                clamp(s.getInt("seed-attempts", d.seedAttempts()), 1, 20, "world.seed-attempts", issues), flat, cage,
                clamp(s.getInt("cornucopia-chests", d.cornucopiaChests()), 1, 24, "world.cornucopia-chests", issues),
                clamp(s.getDouble("surface-ruins", d.surfaceRuins()), 0, 25, "world.surface-ruins", issues),
                clamp(s.getDouble("cave-ruins", d.caveRuins()), 0, 25, "world.cave-ruins", issues),
                clamp(s.getInt("deathmatch.radius", d.deathmatchRadius()), 10, 40, "world.deathmatch.radius", issues),
                clamp(s.getInt("deathmatch.distance", d.deathmatchDistance()), 120, 2000, "world.deathmatch.distance", issues),
                s.getString("generator", d.generator()).trim(), ores,
                clamp(s.getInt("generator-seed-attempts", d.generatorSeedAttempts()), 1, 40, "world.generator-seed-attempts", issues));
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

    private static double clamp(double v, double min, double max, String key, List<String> issues) {
        if (v < min || v > max) {
            issues.add(key + " deve ficar entre " + min + " e " + max + " (usando " + Math.max(min, Math.min(max, v)) + ")");
        }
        return Math.max(min, Math.min(max, v));
    }

    private static int clamp(int v, int min, int max, String key, List<String> issues) {
        if (v < min || v > max) {
            issues.add(key + " deve ficar entre " + min + " e " + max + " (usando " + Math.max(min, Math.min(max, v)) + ")");
        }
        return Math.max(min, Math.min(max, v));
    }
}
