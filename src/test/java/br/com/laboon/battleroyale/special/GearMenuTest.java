package br.com.laboon.battleroyale.special;

import br.com.laboon.bukkit.api.gui.custom.core.GlyphRegistry;
import br.com.laboon.bukkit.api.gui.custom.menu.GuiService;
import br.com.laboon.bukkit.api.gui.custom.menu.Menu;
import br.com.laboon.bukkit.api.resourcepack.TextureResourceManager;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * O menu de jaulas e gliders monta com as texturas do pack do Battle Royale ({@code resourcepack/gui/br}), que
 * precisam estar no {@code files.txt} para chegar ao servidor.
 */
class GearMenuTest {

    private static final Path RESOURCEPACK = Path.of("src/main/resources/resourcepack");

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void buildsWithTheBundledTextures(@TempDir Path temp) throws IOException {
        // cópia: o Laboon grava os modelos gerados ao lado das texturas
        Path pack = temp.resolve("resourcepack");
        try (Stream<Path> files = Files.walk(RESOURCEPACK)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                Path target = pack.resolve(RESOURCEPACK.relativize(file).toString());
                if (Files.isDirectory(file)) Files.createDirectories(target);
                else Files.copy(file, target);
            }
        }
        Plugin plugin = MockBukkit.createMockPlugin("BattleRoyale");
        GlyphRegistry glyphs = new GlyphRegistry("laboon", temp.resolve("sprites"), Key.key("laboon", "gui"),
                Logger.getLogger("test"));
        GuiService gui = new GuiService(null, glyphs);
        TextureResourceManager textures = new TextureResourceManager(plugin, "laboon", glyphs);
        textures.registerDirectory("battleroyale", pack);

        GearMenu menu = GearMenu.create(plugin, gui, textures, () -> null, () -> null, p -> false);

        assertNotNull(menu, "alguma textura do menu faltou");
        Menu registered = gui.menu(GearMenu.ID);
        assertNotNull(registered);
        assertEquals(6, registered.rows());
        String title = PlainTextComponentSerializer.plainText().serialize(gui.renderTitle(registered));
        assertFalse(title.isEmpty());
    }

    @Test
    void everyMenuTextureIsShipped() throws IOException {
        List<String> index = Files.readAllLines(RESOURCEPACK.resolve("files.txt"));
        try (Stream<Path> files = Stream.concat(Files.list(RESOURCEPACK.resolve("gui/br")),
                Files.list(RESOURCEPACK.resolve("item/br")))) {
            for (Path file : (Iterable<Path>) files::iterator) {
                String entry = "resourcepack/" + RESOURCEPACK.relativize(file).toString().replace('\\', '/');
                assertTrue(index.contains(entry), "fora do files.txt: " + entry);
            }
        }
    }
}
