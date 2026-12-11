package br.com.laboon.battleroyale.util;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.Optional;

/** Marcas do SkyWars em itens e entidades (PersistentDataContainer): itens do lobby, itens especiais, dragões. */
public final class Keys {

    private static NamespacedKey special;
    private static NamespacedKey lobby;
    private static NamespacedKey room;

    private Keys() {
    }

    public static void init(Plugin plugin) {
        special = new NamespacedKey(plugin, "special");
        lobby = new NamespacedKey(plugin, "lobby_item");
        room = new NamespacedKey(plugin, "room");
    }

    public static NamespacedKey special() { return special; }
    public static NamespacedKey lobby() { return lobby; }
    public static NamespacedKey room() { return room; }

    public static Optional<String> get(ItemStack item, NamespacedKey key) {
        if (item == null || !item.hasItemMeta() || key == null) return Optional.empty();
        return Optional.ofNullable(item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING));
    }

    public static void set(ItemStack item, NamespacedKey key, String value) {
        item.editMeta(m -> m.getPersistentDataContainer().set(key, PersistentDataType.STRING, value));
    }
}
