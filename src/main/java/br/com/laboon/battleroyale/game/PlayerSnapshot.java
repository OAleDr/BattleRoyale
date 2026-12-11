package br.com.laboon.battleroyale.game;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Estado do jogador antes de entrar na sala (inventário, posição, vida...), devolvido ao sair. Uma posição num
 * mundo que já não existe (outra sala) volta ao spawn do mundo principal.
 */
public record PlayerSnapshot(ItemStack[] contents, ItemStack[] armor, Location location, GameMode gameMode,
                             double health, int food, float saturation, int level, float exp,
                             Collection<PotionEffect> effects, boolean allowFlight) {

    public static PlayerSnapshot capture(Player p) {
        return new PlayerSnapshot(clone(p.getInventory().getContents()), clone(p.getInventory().getArmorContents()),
                p.getLocation().clone(), p.getGameMode(), p.getHealth(), p.getFoodLevel(), p.getSaturation(),
                p.getLevel(), p.getExp(), new ArrayList<>(p.getActivePotionEffects()), p.getAllowFlight());
    }

    public void restore(Player p) {
        reset(p);
        p.getInventory().setContents(clone(contents));
        p.getInventory().setArmorContents(clone(armor));
        p.setGameMode(gameMode);
        double max = p.getAttribute(Attribute.MAX_HEALTH) == null ? 20 : p.getAttribute(Attribute.MAX_HEALTH).getValue();
        p.setHealth(Math.max(1, Math.min(max, health)));
        p.setFoodLevel(food);
        p.setSaturation(saturation);
        p.setLevel(level);
        p.setExp(exp);
        effects.forEach(p::addPotionEffect);
        p.setAllowFlight(allowFlight);
        Location target = location;
        if (target.getWorld() == null || Bukkit.getWorld(target.getWorld().getUID()) == null
                || target.getWorld().getName().startsWith("room_")) {
            target = Bukkit.getWorlds().getFirst().getSpawnLocation();
        }
        p.teleport(target);
    }

    /** Limpa o jogador para a sala (inventário, efeitos, fogo, vida, fome, experiência). */
    public static void reset(Player p) {
        p.getInventory().clear();
        p.getInventory().setArmorContents(new ItemStack[4]);
        p.setItemOnCursor(null);
        for (PotionEffect e : List.copyOf(p.getActivePotionEffects())) p.removePotionEffect(e.getType());
        p.setFireTicks(0);
        p.setFallDistance(0);
        double max = p.getAttribute(Attribute.MAX_HEALTH) == null ? 20 : p.getAttribute(Attribute.MAX_HEALTH).getValue();
        p.setHealth(max);
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setLevel(0);
        p.setExp(0);
        p.setAllowFlight(false);
        p.setFlying(false);
        p.setInvulnerable(false);
    }

    private static ItemStack[] clone(ItemStack[] items) {
        ItemStack[] out = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) out[i] = items[i] == null ? null : items[i].clone();
        return out;
    }
}
