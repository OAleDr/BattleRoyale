package br.com.laboon.battleroyale.game;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Cages temporárias: uma caixa de vidro em volta de cada spawn durante a fase CAGES. Cada bloco alterado guarda o
 * original e volta a ele quando a cage abre — a cage nunca vira parte do mapa.
 */
public final class CageService {

    private record Changed(Block block, BlockData original) {}

    private final Map<UUID, List<Changed>> cages = new LinkedHashMap<>();

    /** Monta a cage em volta da posição (pés do jogador) e devolve onde ele deve ficar. */
    public Location build(UUID owner, Location at, Material material) {
        remove(owner);
        List<Changed> changed = new ArrayList<>();
        Block feet = at.getBlock();
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        set(changed, feet.getRelative(0, -1, 0), material);
        for (int dy = 0; dy <= 2; dy++) {
            set(changed, feet.getRelative(0, dy, 0), Material.AIR);
            for (int[] s : sides) set(changed, feet.getRelative(s[0], dy, s[1]), material);
        }
        set(changed, feet.getRelative(0, 3, 0), material);
        cages.put(owner, changed);
        Location inside = feet.getLocation().add(0.5, 0, 0.5);
        inside.setYaw(at.getYaw());
        inside.setPitch(at.getPitch());
        return inside;
    }

    private static void set(List<Changed> changed, Block block, Material material) {
        if (block.getType() == material) return;
        changed.add(new Changed(block, block.getBlockData().clone()));
        block.setType(material, false);
    }

    /** Abre a cage de um jogador (restaura os blocos na ordem inversa). */
    public void remove(UUID owner) {
        List<Changed> changed = cages.remove(owner);
        if (changed == null) return;
        for (int i = changed.size() - 1; i >= 0; i--) {
            Changed c = changed.get(i);
            c.block().setBlockData(c.original(), false);
        }
    }

    public void removeAll() {
        for (UUID id : List.copyOf(cages.keySet())) remove(id);
    }

    public boolean isCageBlock(Block block) {
        for (List<Changed> list : cages.values()) {
            for (Changed c : list) if (c.block().equals(block)) return true;
        }
        return false;
    }

    public int active() {
        return cages.size();
    }
}
