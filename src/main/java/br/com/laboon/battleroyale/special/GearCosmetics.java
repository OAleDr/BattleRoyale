package br.com.laboon.battleroyale.special;

import br.com.laboon.battleroyale.game.LobbyItems;
import br.com.laboon.bukkit.LaboonBukkit;
import br.com.laboon.bukkit.api.gui.custom.menu.GuiService;
import br.com.laboon.bukkit.api.resourcepack.TextureResourceManager;
import br.com.laboon.bukkit.cosmetic.Cosmetic;
import br.com.laboon.bukkit.cosmetic.CosmeticCategory;
import br.com.laboon.bukkit.cosmetic.CosmeticService;
import br.com.laboon.bukkit.gui.LaboonMenus;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * Jaula e glider escolhidos pelo jogador nos cosméticos do Laboon (os modelos 3D vêm do pack do Laboon,
 * {@code laboon:cosmetic3d/<id>}). Sem o Laboon carregado (testes), vale o modelo do config. A escolha é feita só
 * aqui no Battle Royale, no menu da ilha de espera ({@link GearMenu}).
 */
public final class GearCosmetics {

    /** Modelos padrão (os grátis do catálogo do Laboon). */
    public static final String DEFAULT_CAGE = "laboon:cosmetic3d/cage_classic";
    public static final String DEFAULT_GLIDER = "laboon:cosmetic3d/glider_classic";

    /** Menu da ilha de espera (nulo sem o Laboon completo ou sem as texturas). */
    private static volatile GearMenu menu;

    private GearCosmetics() {
    }

    /**
     * Monta o menu da ilha de espera (no onEnable, antes de o Laboon exportar o pack). A tela volta depois de uma
     * prévia só se o jogador ainda tem o baú dos cosméticos (continua na ilha).
     *
     * @return {@code false} se o menu ficou indisponível (sem o Laboon completo ou sem as texturas)
     */
    public static boolean install(Plugin plugin) {
        try {
            GuiService gui = Bukkit.getServicesManager().load(GuiService.class);
            TextureResourceManager textures = Bukkit.getServicesManager().load(TextureResourceManager.class);
            menu = GearMenu.create(plugin, gui, textures, GearCosmetics::service, GearCosmetics::laboonMenus,
                    GearCosmetics::inWaitingIsland);
        } catch (RuntimeException | LinkageError e) {
            menu = null;
        }
        return menu != null;
    }

    private static boolean inWaitingIsland(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && LobbyItems.actionOf(item).orElse(null) == LobbyItems.Action.COSMETICS) return true;
        }
        return false;
    }

    private static LaboonMenus laboonMenus() {
        LaboonBukkit core = LaboonBukkit.getInstance();
        return core == null ? null : core.getMenus();
    }

    public static void uninstall() {
        menu = null;
    }

    public static Key cage(Player player, Key fallback) {
        return model(player, CosmeticCategory.CAGE, fallback);
    }

    public static Key glider(Player player, Key fallback) {
        return model(player, CosmeticCategory.GLIDER, fallback);
    }

    private static Key model(Player player, CosmeticCategory category, Key fallback) {
        if (player == null) return fallback;
        try {
            CosmeticService service = service();
            Cosmetic active = service == null ? null : service.active(player, category);
            if (active == null) return fallback;
            NamespacedKey key = active.icon().model();
            return Key.key(key.namespace(), key.value());
        } catch (RuntimeException | LinkageError e) {
            return fallback;
        }
    }

    /** Abre o menu de jaulas e gliders; {@code false} se ele não estiver disponível. */
    public static boolean openMenu(Player player) {
        GearMenu current = menu;
        if (current == null) return false;
        try {
            return current.open(player);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static CosmeticService service() {
        LaboonBukkit core = LaboonBukkit.getInstance();
        return core == null ? null : core.getCosmetics();
    }
}
