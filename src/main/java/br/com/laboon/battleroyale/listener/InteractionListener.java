package br.com.laboon.battleroyale.listener;

import br.com.laboon.battleroyale.game.LobbyItems;
import br.com.laboon.battleroyale.special.GearCosmetics;
import br.com.laboon.battleroyale.game.BrGame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;

import java.util.Optional;

/**
 * Espera, jaulas e espectadores: sem baús, sem pegar/largar itens, sem fome; o item da espera tira o jogador da
 * sala. Conta os baús do mapa abertos por quem está jogando (estatística {@code chests_opened}).
 */
public final class InteractionListener implements Listener {

    private final Guard guard;
    private final java.util.function.Consumer<Player> leave;

    public InteractionListener(Guard guard, java.util.function.Consumer<Player> leave) {
        this.guard = guard;
        this.leave = leave;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        Optional<BrGame> game = guard.game(p);
        if (game.isEmpty()) return;
        BrGame g = game.get();
        Optional<LobbyItems.Action> action = LobbyItems.actionOf(event.getItem());
        if (action.isPresent()) {
            event.setCancelled(true);
            if (event.getAction() == Action.PHYSICAL) return;
            if (action.get() == LobbyItems.Action.LEAVE) leave.accept(p);
            if (action.get() == LobbyItems.Action.COSMETICS && !GearCosmetics.openMenu(p)) {
                g.messages().send(p, "lobby-items.cosmetics.unavailable");
            }
            return;
        }
        if (!guard.playing(g, p)) {
            event.setCancelled(true);
            return;
        }
        // baú de ruína: o loot entra no clique, antes de o baú abrir
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null
                && event.getClickedBlock().getState() instanceof org.bukkit.block.Container) {
            g.chests().ifPresent(c -> c.fillRuinChest(event.getClickedBlock(), g.lootPhase()));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        guard.game(event.getPlayer()).filter(g -> !guard.playing(g, event.getPlayer())).ifPresent(g -> event.setCancelled(true));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player p)) return;
        if (event.getInventory().getType() == InventoryType.PLAYER || event.getInventory().getType() == InventoryType.CRAFTING) return;
        if (isMenu(event.getInventory())) return; // telas do Laboon (cosméticos da espera, confirmação de compra)
        guard.game(p).ifPresent(g -> {
            if (!guard.playing(g, p)) {
                event.setCancelled(true);
                return;
            }
            org.bukkit.Location at = event.getInventory().getLocation();
            if (at == null) return;
            g.chests().ifPresent(c -> c.fillRuinChest(at.getBlock(), g.lootPhase())); // baú de ruína: loot na 1ª abertura
            if (g.chests().map(c -> c.isMapChest(at.getBlock())).orElse(false)) g.openedChest(p.getUniqueId());
        });
    }

    /** Inventário de uma tela do Laboon (não é baú, fornalha nem bancada do mapa). */
    static boolean isMenu(org.bukkit.inventory.Inventory inventory) {
        try {
            org.bukkit.inventory.InventoryHolder holder;
            try {
                holder = inventory.getHolder(false); // sem copiar o estado do bloco
            } catch (RuntimeException e) { // implementações sem a versão sem cópia
                holder = inventory.getHolder();
            }
            return holder instanceof br.com.laboon.bukkit.api.gui.custom.menu.MenuHolder
                    || holder instanceof br.com.laboon.bukkit.api.gui.GuiHolder;
        } catch (LinkageError e) {
            return false;
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        guard.game(p).filter(g -> g.phase().lobby() || !guard.playing(g, p)).ifPresent(g -> event.setCancelled(true));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        guard.game(event.getPlayer()).filter(g -> !guard.playing(g, event.getPlayer())).ifPresent(g -> event.setCancelled(true));
        // o elmo, a bússola e o livro são da partida: não vão para o chão
        if (br.com.laboon.battleroyale.special.SpecialItems.keptOnDeath(event.getItemDrop().getItemStack())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        guard.game(p).filter(g -> !guard.playing(g, p)).ifPresent(g -> event.setCancelled(true));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        guard.game(event.getPlayer()).filter(g -> g.phase().lobby()).ifPresent(g -> event.setCancelled(true));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        guard.game(p).filter(g -> !guard.playing(g, p)).ifPresent(g -> event.setCancelled(true));
    }
}
