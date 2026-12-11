package br.com.laboon.battleroyale.config;

import br.com.laboon.battleroyale.item.BalanceLimits;
import br.com.laboon.battleroyale.item.ItemSpecParser;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** Arquivos de configuração padrão do JAR, para os testes. */
public final class DefaultResources {

    private DefaultResources() {
    }

    public static YamlConfiguration yaml(String name) {
        try (var in = Objects.requireNonNull(DefaultResources.class.getResourceAsStream("/" + name), name);
             var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static ItemSpecParser parser() {
        return new ItemSpecParser(name -> Material.matchMaterial(name) != null,
                BalanceLimits.load(yaml("config.yml").getConfigurationSection("balance")));
    }
}
