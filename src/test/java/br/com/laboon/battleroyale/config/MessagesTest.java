package br.com.laboon.battleroyale.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** messages.yml salvo numa versão antiga: as mensagens novas vêm do messages.yml embutido. */
class MessagesTest {

    private static Messages oldFileWithDefaults() {
        YamlConfiguration onDisk = new YamlConfiguration();
        onDisk.set("lobby-items.leave.name", "<red>Sair (antigo)");
        YamlConfiguration bundled = DefaultResources.yaml("messages.yml");
        onDisk.setDefaults(bundled);
        return new Messages(onDisk);
    }

    @Test
    void missingKeysComeFromTheBundledFile() {
        Messages m = oldFileWithDefaults();
        YamlConfiguration bundled = DefaultResources.yaml("messages.yml");
        assertEquals(bundled.getString("lobby-items.cosmetics.name"), m.raw("lobby-items.cosmetics.name"));
        assertEquals(bundled.getStringList("lobby-items.cosmetics.lore"), m.list("lobby-items.cosmetics.lore"));
    }

    @Test
    void theServerFileStillWins() {
        assertEquals("<red>Sair (antigo)", oldFileWithDefaults().raw("lobby-items.leave.name"));
    }

    @Test
    void unknownKeyShowsTheKey() {
        assertEquals("nao.existe", oldFileWithDefaults().raw("nao.existe"));
    }
}
