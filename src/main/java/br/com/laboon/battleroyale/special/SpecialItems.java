package br.com.laboon.battleroyale.special;

import br.com.laboon.battleroyale.config.Messages;
import br.com.laboon.battleroyale.util.Text;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.UseCooldown;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;

/**
 * Itens especiais do Battle Royale: os lendários (com receitas na mesa de trabalho), o livro de receitas e a bússola
 * rastreadora. Todos marcados no PDC ({@code battleroyale:special_item}) e com o modelo do resource pack do plugin.
 */
public final class SpecialItems {

    public static final String NAMESPACE = "battleroyale";
    public static final String RECIPE_BOOK = "recipe_book";
    public static final String PLAYER_COMPASS = "player_compass";
    /** Elmo do Battle Royale: todo jogador entra com ele; é só aparência (não protege). */
    public static final String HELMET = "battle_royale_helmet";
    /** Pérola de superfície: entregue na fase de mineração; um clique leva de volta para cima (ver {@link SurfacePearl}). */
    public static final String SURFACE_PEARL = "surface_pearl";
    private static final String LEGENDARY_PREFIX = "legendary:";

    private static Plugin plugin;
    private static NamespacedKey kind;
    private static final List<NamespacedKey> registered = new ArrayList<>();

    private SpecialItems() {
    }

    public static void init(Plugin p) {
        plugin = p;
        kind = new NamespacedKey(p, "special_item");
    }

    public static Plugin plugin() {
        return plugin;
    }

    // ------------------------------------------------------------------ itens

    public static ItemStack legendary(Legendary l) {
        ItemStack item = new ItemStack(l.base());
        item.editMeta(meta -> {
            meta.setItemModel(new NamespacedKey(NAMESPACE, l.id()));
            meta.displayName(Text.item(l.displayName()));
            List<Component> lore = new ArrayList<>(Text.items(l.lore()));
            lore.add(Component.empty());
            lore.add(Text.item("<gold><b>✦ LENDÁRIO"));
            meta.lore(lore);
            if (l.damage() > 0) {
                meta.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(
                        new NamespacedKey(plugin, l.id() + "_damage"), l.damage() - 1, AttributeModifier.Operation.ADD_NUMBER,
                        EquipmentSlotGroup.MAINHAND));
            }
            if (l.speed() > 0) {
                meta.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(
                        new NamespacedKey(plugin, l.id() + "_speed"), l.speed() - 4, AttributeModifier.Operation.ADD_NUMBER,
                        EquipmentSlotGroup.MAINHAND));
            }
            for (Map.Entry<String, Integer> e : l.enchants().entrySet()) {
                Enchantment ench = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(e.getKey()));
                if (ench != null) meta.addEnchant(ench, e.getValue(), true);
            }
            meta.setUnbreakable(true);
            meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
            meta.getPersistentDataContainer().set(kind, PersistentDataType.STRING, LEGENDARY_PREFIX + l.id());
        });
        if (l.cooldown() > 0 && l != Legendary.PHOENIX_BOW) {
            // grupo de recarga próprio: o jogo mostra a recarga da habilidade só neste item
            try {
                item.setData(DataComponentTypes.USE_COOLDOWN,
                        UseCooldown.useCooldown(l.cooldown()).cooldownGroup(cooldownGroup(l)).build());
            } catch (RuntimeException | LinkageError ignored) {
                // servidor sem o componente: a recarga continua valendo, só sem a animação no item
            }
        }
        return item;
    }

    public static ItemStack recipeBook(Messages m) {
        ItemStack item = new ItemStack(Material.BOOK);
        item.editMeta(meta -> {
            meta.setItemModel(new NamespacedKey(NAMESPACE, RECIPE_BOOK));
            meta.displayName(Text.item(m.raw("recipe-book.name")));
            meta.lore(Text.items(m.list("recipe-book.lore")));
            meta.getPersistentDataContainer().set(kind, PersistentDataType.STRING, RECIPE_BOOK);
        });
        return item;
    }

    public static ItemStack surfacePearl(Messages m) {
        ItemStack item = new ItemStack(Material.ENDER_PEARL);
        item.editMeta(meta -> {
            meta.displayName(Text.item(m.raw("surface-pearl.name")));
            meta.lore(Text.items(m.list("surface-pearl.lore")));
            meta.setEnchantmentGlintOverride(true);
            meta.setMaxStackSize(1);
            meta.getPersistentDataContainer().set(kind, PersistentDataType.STRING, SURFACE_PEARL);
        });
        return item;
    }

    /** Bússola rastreadora: a agulha aponta para o inimigo mais próximo (ver {@link PlayerTracker}). */
    public static ItemStack playerCompass(Messages m) {
        ItemStack item = new ItemStack(Material.COMPASS);
        item.editMeta(meta -> {
            meta.displayName(Text.item(m.raw("compass.name")));
            meta.lore(Text.items(m.list("compass.lore")));
            meta.getPersistentDataContainer().set(kind, PersistentDataType.STRING, PLAYER_COMPASS);
        });
        return item;
    }

    /**
     * Elmo do Battle Royale, só de aparência: não é armadura (sem proteção nem durabilidade), mas vai na cabeça e o
     * jogo desenha o modelo 3D dele ali. Um elmo de verdade fabricado na partida pode tomar o lugar dele.
     */
    public static ItemStack helmet(Messages m) {
        ItemStack item = new ItemStack(Material.PAPER);
        item.editMeta(meta -> {
            meta.setItemModel(new NamespacedKey(NAMESPACE, HELMET));
            meta.displayName(Text.item(m.raw("helmet.name")));
            meta.lore(Text.items(m.list("helmet.lore")));
            meta.setMaxStackSize(1);
            meta.getPersistentDataContainer().set(kind, PersistentDataType.STRING, HELMET);
        });
        try {
            item.setData(DataComponentTypes.EQUIPPABLE, io.papermc.paper.datacomponent.item.Equippable
                    .equippable(org.bukkit.inventory.EquipmentSlot.HEAD)
                    .equipSound(Key.key("minecraft", "item.armor.equip_iron"))
                    .damageOnHurt(false)
                    .dispensable(false)
                    .build());
        } catch (RuntimeException | LinkageError ignored) {
            // servidor de teste sem o componente: o elmo vai para a cabeça mesmo assim (setHelmet)
        }
        return item;
    }

    /** Itens que a partida dá e que nunca caem no chão (morte ou Q): elmo, bússola e livro de receitas. */
    public static boolean keptOnDeath(ItemStack item) {
        return is(item, PLAYER_COMPASS) || is(item, RECIPE_BOOK) || is(item, HELMET);
    }

    public static Key cooldownGroup(Legendary l) {
        return Key.key(NAMESPACE, "ability_" + l.id());
    }

    // ------------------------------------------------------------------ identificação

    public static Optional<String> kindOf(ItemStack item) {
        if (item == null || kind == null || !item.hasItemMeta()) return Optional.empty();
        return Optional.ofNullable(item.getItemMeta().getPersistentDataContainer().get(kind, PersistentDataType.STRING));
    }

    public static boolean is(ItemStack item, String what) {
        return kindOf(item).map(what::equals).orElse(false);
    }

    public static Optional<Legendary> legendaryOf(ItemStack item) {
        return kindOf(item).filter(k -> k.startsWith(LEGENDARY_PREFIX))
                .flatMap(k -> Legendary.byId(k.substring(LEGENDARY_PREFIX.length())));
    }

    /** Receita do plugin que fabrica um lendário. */
    public static Optional<Legendary> legendaryOf(Recipe recipe) {
        if (!(recipe instanceof ShapedRecipe shaped) || plugin == null) return Optional.empty();
        NamespacedKey key = shaped.getKey();
        if (!key.getNamespace().equals(plugin.getName().toLowerCase(java.util.Locale.ROOT))) return Optional.empty();
        return Legendary.byId(key.getKey());
    }

    // ------------------------------------------------------------------ receitas

    public static NamespacedKey recipeKey(Legendary l) {
        return new NamespacedKey(plugin, l.id());
    }

    public static synchronized void registerRecipes() {
        for (Legendary l : Legendary.values()) {
            NamespacedKey key = recipeKey(l);
            try {
                Bukkit.removeRecipe(key);
                ShapedRecipe recipe = new ShapedRecipe(key, legendary(l));
                recipe.shape(l.shape());
                l.ingredients().forEach(recipe::setIngredient);
                if (Bukkit.addRecipe(recipe)) registered.add(key);
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Receita do lendário " + l.id() + " não registrada", e);
            }
        }
    }

    public static synchronized void unregisterRecipes() {
        for (NamespacedKey key : registered) {
            try {
                Bukkit.removeRecipe(key);
            } catch (RuntimeException ignored) {
                // servidor desligando
            }
        }
        registered.clear();
    }

    /** As receitas aparecem também no livro de receitas do próprio Minecraft (mesa de trabalho). */
    public static void discover(Player p) {
        if (registered.isEmpty()) return;
        try {
            p.discoverRecipes(List.copyOf(registered));
        } catch (RuntimeException ignored) {
            // ambiente de teste sem livro de receitas
        }
    }
}
