package br.com.laboon.battleroyale.special;

import br.com.laboon.battleroyale.config.Messages;
import br.com.laboon.battleroyale.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Livro de receitas dos lendários: a primeira tela mostra os seis itens; clicando em um, aparece a receita na grade
 * 3×3 da mesa de trabalho, com o que precisa juntar.
 */
public final class RecipeBookMenu implements Listener {

    /** Posições dos lendários na tela inicial (45 espaços). */
    static final int[] OVERVIEW = {11, 13, 15, 29, 31, 33};
    /** Grade 3×3 da receita e o resultado. */
    static final int[] GRID = {10, 11, 12, 19, 20, 21, 28, 29, 30};
    static final int ARROW = 23;
    static final int RESULT = 25;
    static final int BACK = 40;

    private final java.util.function.Supplier<Messages> messageSource;
    /** Lendários que o jogador já fabricou nesta partida (marca na tela). */
    private final java.util.function.BiPredicate<Player, Legendary> crafted;
    private Messages messages;

    public RecipeBookMenu(java.util.function.Supplier<Messages> messages, java.util.function.BiPredicate<Player, Legendary> crafted) {
        this.messageSource = messages;
        this.crafted = crafted;
    }

    /** Dono do inventário: identifica a tela e guarda qual receita está aberta. */
    public static final class Holder implements InventoryHolder {
        private final Legendary showing;
        private Inventory inventory;

        Holder(Legendary showing) {
            this.showing = showing;
        }

        public Legendary showing() {
            return showing;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public void open(Player p) {
        messages = messageSource.get();
        Holder h = new Holder(null);
        Inventory inv = Bukkit.createInventory(h, 45, Text.parse(messages.raw("legendary.menu-title")));
        h.inventory = inv;
        fill(inv);
        Legendary[] all = Legendary.values();
        for (int i = 0; i < all.length && i < OVERVIEW.length; i++) inv.setItem(OVERVIEW[i], overviewIcon(p, all[i]));
        p.openInventory(inv);
        p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1f);
    }

    public void openRecipe(Player p, Legendary l) {
        messages = messageSource.get();
        Holder h = new Holder(l);
        Inventory inv = Bukkit.createInventory(h, 45,
                Text.parse(messages.raw("legendary.recipe-title").replace("<item>", l.displayName())));
        h.inventory = inv;
        fill(inv);
        Material[] grid = l.grid();
        for (int i = 0; i < GRID.length; i++) {
            Material m = grid[i];
            inv.setItem(GRID[i], m == null ? pane(Material.LIGHT_GRAY_STAINED_GLASS_PANE) : new ItemStack(m));
        }
        ItemStack arrow = new ItemStack(Material.CRAFTING_TABLE);
        arrow.editMeta(meta -> {
            meta.displayName(Text.item(messages.raw("legendary.arrow")));
            List<Component> lore = new ArrayList<>();
            for (Map.Entry<Material, Integer> e : l.cost().entrySet()) {
                lore.add(Text.item("<gray>• <white>" + e.getValue() + "x </white><yellow>" + pretty(e.getKey())));
            }
            meta.lore(lore);
        });
        inv.setItem(ARROW, arrow);
        inv.setItem(RESULT, SpecialItems.legendary(l));
        ItemStack back = new ItemStack(Material.ARROW);
        back.editMeta(meta -> meta.displayName(Text.item(messages.raw("legendary.back"))));
        inv.setItem(BACK, back);
        p.openInventory(inv);
        p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.2f);
    }

    private ItemStack overviewIcon(Player p, Legendary l) {
        ItemStack item = SpecialItems.legendary(l);
        item.editMeta(meta -> {
            List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
            lore.add(Component.empty());
            if (crafted.test(p, l)) lore.add(Text.item(messages.raw("legendary.crafted-mark")));
            lore.add(Text.item(messages.raw("legendary.click")));
            meta.lore(lore);
        });
        return item;
    }

    private static void fill(Inventory inv) {
        ItemStack pane = pane(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, pane);
    }

    private static ItemStack pane(Material m) {
        ItemStack pane = new ItemStack(m);
        pane.editMeta(meta -> meta.displayName(Component.empty()));
        return pane;
    }

    static String pretty(Material m) {
        String[] parts = m.name().toLowerCase(java.util.Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Holder h)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player p) || event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getRawSlot();
        if (h.showing() == null) {
            Legendary[] all = Legendary.values();
            for (int i = 0; i < all.length && i < OVERVIEW.length; i++) {
                if (OVERVIEW[i] == slot) {
                    Legendary l = all[i];
                    Bukkit.getScheduler().runTask(SpecialItems.plugin(), () -> openRecipe(p, l));
                    return;
                }
            }
        } else if (slot == BACK) {
            Bukkit.getScheduler().runTask(SpecialItems.plugin(), () -> open(p));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Holder) event.setCancelled(true);
    }
}
