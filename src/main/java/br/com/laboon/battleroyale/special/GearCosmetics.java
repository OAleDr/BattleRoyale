package br.com.laboon.battleroyale.special;

import br.com.laboon.bukkit.LaboonBukkit;
import br.com.laboon.bukkit.cosmetic.Cosmetic;
import br.com.laboon.bukkit.cosmetic.CosmeticCategory;
import br.com.laboon.bukkit.cosmetic.CosmeticService;
import br.com.laboon.bukkit.gui.cosmetic.CosmeticMenus;
import net.kyori.adventure.key.Key;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;

/**
 * Jaula e glider escolhidos pelo jogador nos cosméticos do Laboon (os modelos 3D vêm do pack do Laboon,
 * {@code laboon:cosmetic3d/<id>}). Sem o Laboon carregado (testes), vale o modelo do config.
 */
public final class GearCosmetics {

    /** Modelos padrão (os grátis do catálogo do Laboon). */
    public static final String DEFAULT_CAGE = "laboon:cosmetic3d/cage_classic";
    public static final String DEFAULT_GLIDER = "laboon:cosmetic3d/glider_classic";

    private GearCosmetics() {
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

    /** Abre o menu de jaulas e gliders do Laboon; {@code false} se ele não estiver disponível. */
    public static boolean openMenu(Player player) {
        try {
            LaboonBukkit core = LaboonBukkit.getInstance();
            if (core == null || core.getMenus() == null || core.getMenus().cosmetics() == null) return false;
            core.getMenus().cosmetics().open(player, CosmeticMenus.GEAR);
            return true;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static CosmeticService service() {
        LaboonBukkit core = LaboonBukkit.getInstance();
        return core == null ? null : core.getCosmetics();
    }
}
