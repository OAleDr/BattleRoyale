package br.com.laboon.battleroyale.listener;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * Lugar seguro do servidor para quem ainda não está numa sala (esperando o mapa ser gerado): em cima do chão no
 * spawn do mundo principal. Sem isso o jogador aparecia onde saiu da última vez, às vezes dentro da terra.
 */
public final class Holding {

    private Holding() {
    }

    public static Location spot() {
        World world = Bukkit.getWorlds().getFirst();
        Location spawn = world.getSpawnLocation();
        int y = world.getHighestBlockYAt(spawn.getBlockX(), spawn.getBlockZ());
        return new Location(world, spawn.getBlockX() + 0.5, Math.max(y + 1, world.getMinHeight() + 1), spawn.getBlockZ() + 0.5,
                spawn.getYaw(), 0f);
    }

    public static void place(Player player) {
        player.setFallDistance(0f);
        player.teleport(spot());
    }
}
