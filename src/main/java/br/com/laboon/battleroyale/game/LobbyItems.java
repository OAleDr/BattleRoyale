package br.com.laboon.battleroyale.game;

import br.com.laboon.battleroyale.config.Messages;
import br.com.laboon.battleroyale.util.Keys;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;
import java.util.Optional;

/** Itens da espera: seletor de kit, perks e sair (slots e materiais no config.yml). */
public final class LobbyItems {

    public enum Action { LEAVE }

    private record Entry(Action action, int slot, Material material) {}

    private final Entry[] entries;

    public LobbyItems(ConfigurationSection s) {
        entries = new Entry[]{
                entry(s, Action.LEAVE, 8, Material.RED_BED)};
    }

    private static Entry entry(ConfigurationSection s, Action a, int slot, Material def) {
        String key = a.name().toLowerCase(Locale.ROOT);
        Material m = s == null ? def : Optional.ofNullable(Material.matchMaterial(s.getString(key + ".material", def.name()))).orElse(def);
        int sl = s == null ? slot : Math.max(0, Math.min(8, s.getInt(key + ".slot", slot)));
        return new Entry(a, sl, m);
    }

    public void give(Player p, Messages messages) {
        for (Entry e : entries) {
            ItemStack item = new ItemStack(e.material());
            String key = "lobby-items." + e.action().name().toLowerCase(Locale.ROOT);
            item.editMeta(m -> {
                m.customName(br.com.laboon.battleroyale.util.Text.item(messages.raw(key + ".name")));
                m.lore(br.com.laboon.battleroyale.util.Text.items(messages.list(key + ".lore")));
            });
            Keys.set(item, Keys.lobby(), e.action().name());
            p.getInventory().setItem(e.slot(), item);
        }
    }

    public static Optional<Action> actionOf(ItemStack item) {
        return Keys.get(item, Keys.lobby()).flatMap(v -> {
            try {
                return Optional.of(Action.valueOf(v));
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
        });
    }
}
