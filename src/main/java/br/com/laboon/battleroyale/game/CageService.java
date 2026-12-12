package br.com.laboon.battleroyale.game;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import net.kyori.adventure.key.Key;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Jaulas no chão, uma por jogador durante a contagem (e no início do deathmatch).
 * <ul>
 *   <li>o que se vê é o modelo 3D da jaula escolhida nos cosméticos do Laboon ({@code laboon:cosmetic3d/cage_*})
 *       num {@link ItemDisplay}, com as gemas na cor da dupla;</li>
 *   <li>o que segura o jogador são 5 barreiras invisíveis: uma na frente, uma atrás, uma de cada lado (na altura dos
 *       pés) e uma em cima da cabeça. Com o teto colado na cabeça não dá para pular por cima das laterais. O chão é
 *       o do mapa, nada é colocado embaixo (só uma barreira se ali for vazio);</li>
 *   <li>cada bloco trocado guarda o original e volta a ele quando a jaula abre: nada fica no mapa.</li>
 * </ul>
 */
public final class CageService {

    /** O modelo tem 8 unidades por bloco: escala 2 no display. */
    private static final float SCALE = 2f;
    /** O item é desenhado centrado no display: a base do modelo fica 1 bloco abaixo dele. */
    private static final double MODEL_BASE = 1.0;

    private record Changed(Block block, BlockData original) {}

    private record Cage(List<Changed> blocks, ItemDisplay model) {}

    private final Map<UUID, Cage> cages = new LinkedHashMap<>();
    private final Key model;
    private final Logger logger;

    public CageService(Key model, Logger logger) {
        this.model = model;
        this.logger = logger;
    }

    /**
     * Monta a jaula em volta da posição (pés do jogador) e devolve onde ele deve ficar.
     *
     * @param color cor das gemas (dupla); {@code null} usa a cor padrão do modelo
     */
    public Location build(UUID owner, Location at, Color color) {
        return build(owner, at, color, model);
    }

    /** Igual a {@link #build(UUID, Location, Color)}, com o modelo da jaula escolhida pelo jogador. */
    public Location build(UUID owner, Location at, Color color, Key cageModel) {
        remove(owner);
        List<Changed> changed = new ArrayList<>();
        Block feet = at.getBlock();
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        Block below = feet.getRelative(0, -1, 0);
        if (!below.getType().isSolid()) set(changed, below, Material.BARRIER);
        // espaço do jogador (pés e cabeça) livre
        set(changed, feet, Material.AIR);
        set(changed, feet.getRelative(0, 1, 0), Material.AIR);
        for (int[] s : sides) set(changed, feet.getRelative(s[0], 0, s[1]), Material.BARRIER);
        set(changed, feet.getRelative(0, 2, 0), Material.BARRIER);
        Location inside = feet.getLocation().add(0.5, 0, 0.5);
        inside.setYaw(at.getYaw());
        inside.setPitch(at.getPitch());
        cages.put(owner, new Cage(changed, spawnModel(inside, color, cageModel == null ? model : cageModel)));
        return inside;
    }

    /** Modelo usado quando o jogador não tem uma jaula escolhida (sem o Laboon). */
    public Key defaultModel() {
        return model;
    }

    private ItemDisplay spawnModel(Location inside, Color color, Key model) {
        Location where = inside.clone().add(0, MODEL_BASE, 0);
        where.setPitch(0);
        ItemStack item = new ItemStack(Material.PAPER);
        item.editMeta(meta -> meta.setItemModel(new NamespacedKey(model.namespace(), model.value())));
        if (color != null) item.setData(DataComponentTypes.DYED_COLOR, DyedItemColor.dyedItemColor(color));
        try {
            return where.getWorld().spawn(where, ItemDisplay.class, d -> {
                d.setItemStack(item);
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                        new Vector3f(SCALE, SCALE, SCALE), new AxisAngle4f()));
                d.setViewRange(2f);
                d.setPersistent(false);
            });
        } catch (RuntimeException e) {
            // servidor sem entidades de display (ex.: testes): as barreiras seguram do mesmo jeito
            logger.log(Level.WARNING, "Modelo da jaula não criado (as barreiras seguram do mesmo jeito)", e);
            return null;
        }
    }

    private static void set(List<Changed> changed, Block block, Material material) {
        if (block.getType() == material) return;
        changed.add(new Changed(block, block.getBlockData().clone()));
        block.setType(material, false);
    }

    /** Abre a jaula de um jogador (restaura os blocos na ordem inversa e tira o modelo). */
    public void remove(UUID owner) {
        Cage cage = cages.remove(owner);
        if (cage == null) return;
        List<Changed> changed = cage.blocks();
        for (int i = changed.size() - 1; i >= 0; i--) {
            Changed c = changed.get(i);
            c.block().setBlockData(c.original(), false);
        }
        if (cage.model() != null && cage.model().isValid()) cage.model().remove();
    }

    public void removeAll() {
        for (UUID id : List.copyOf(cages.keySet())) remove(id);
    }

    public boolean isCageBlock(Block block) {
        for (Cage cage : cages.values()) {
            for (Changed c : cage.blocks()) if (c.block().equals(block)) return true;
        }
        return false;
    }

    public int active() {
        return cages.size();
    }
}
