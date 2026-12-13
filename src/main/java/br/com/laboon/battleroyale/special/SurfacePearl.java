package br.com.laboon.battleroyale.special;

import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.Optional;

/**
 * Pérola de superfície: quem está a {@value #MIN_DEPTH} blocos ou mais abaixo do chão daquela coluna volta para cima
 * dele, na mesma posição (x, z) e olhando para o mesmo lado. Não é arremessada: o clique é que teleporta.
 */
public final class SurfacePearl {

    /** Profundidade mínima (blocos abaixo da superfície) para a pérola funcionar. */
    public static final int MIN_DEPTH = 10;

    /** Por que a pérola não funcionou (ou {@link #OK}). */
    public enum Result { OK, NOT_DEEP, UNSAFE }

    /** Resultado do cálculo: o destino só existe quando {@link Result#OK}. */
    public record Target(Result result, Location to) {
    }

    private SurfacePearl() {
    }

    /** Para onde a pérola levaria o jogador que está em {@code from}. */
    public static Target target(Location from) {
        World w = from.getWorld();
        if (w == null) return new Target(Result.UNSAFE, null);
        int x = from.getBlockX(), z = from.getBlockZ();
        int surface = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        if (surface - from.getBlockY() < MIN_DEPTH) return new Target(Result.NOT_DEEP, null);
        Block top = w.getBlockAt(x, surface, z);
        if (top.getType() == Material.LAVA || top.getType() == Material.MAGMA_BLOCK || top.getType() == Material.FIRE) {
            return new Target(Result.UNSAFE, null);
        }
        double y = surface + 1;
        try {
            if (!top.isPassable()) y = top.getBoundingBox().getMaxY();
        } catch (RuntimeException | LinkageError e) {
            // servidor sem colisão de blocos (testes): fica em cima do bloco
        }
        if (y + 2 > w.getMaxHeight()) return new Target(Result.UNSAFE, null);
        Location to = new Location(w, x + 0.5, y, z + 0.5, from.getYaw(), from.getPitch());
        return new Target(Result.OK, to);
    }

    /** Teleporta o jogador para a superfície; devolve o resultado (só {@link Result#OK} gasta a pérola). */
    public static Result use(Player p) {
        Target t = target(p.getLocation());
        if (t.result() != Result.OK) return t.result();
        p.setFallDistance(0);
        p.teleport(t.to());
        return Result.OK;
    }

    /** Usada quando o modo permite: fora das jaulas e do deathmatch. */
    public static Optional<String> blockedPhase(br.com.laboon.battleroyale.game.BrPhase phase) {
        return switch (phase) {
            case MINING, BATTLE, BORDER, BLOODBATH -> Optional.empty();
            default -> Optional.of("surface-pearl.phase");
        };
    }
}
