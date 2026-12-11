package br.com.laboon.battleroyale.special;

import org.bukkit.Material;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Itens lendários do Battle Royale: fabricados na mesa de trabalho com o que se acha minerando (receitas no livro
 * de receitas). Cada um tem a arte própria no resource pack ({@code battleroyale:<id>}).
 *
 * @param damage         dano total do ataque ({@code 0} = o do item base)
 * @param speed          ataques por segundo ({@code 0} = o do item base)
 * @param cooldown       recarga da habilidade, em segundos ({@code 0} = sem habilidade ativa)
 */
public enum Legendary {

    DRAGON_KATANA("dragon_katana", Material.DIAMOND_SWORD, "<gradient:#ff4d4d:#f5b942><b>Dragon Katana</b></gradient>",
            8, 1.8, 18, Map.of("fire_aspect", 1),
            List.of("<gray>Lâmina de dragão: põe fogo em quem acerta.",
                    "<gold>Botão direito: <white>investida flamejante",
                    "<dark_gray>avança e queima quem estiver no caminho"),
            new String[]{" RD", "GDR", "SG "},
            ingredients('R', Material.REDSTONE, 'D', Material.DIAMOND, 'G', Material.GOLD_INGOT, 'S', Material.STICK)),

    STORMBREAKER("stormbreaker", Material.DIAMOND_AXE, "<gradient:#7dd3fc:#f5b942><b>Stormbreaker</b></gradient>",
            9, 1.0, 25, Map.of(),
            List.of("<gray>Martelo pesado que quebra escudos.",
                    "<gold>Botão direito: <white>chama um raio",
                    "<dark_gray>dano em área onde você mira (até 28 blocos)"),
            new String[]{"ILI", "IDI", " S "},
            ingredients('I', Material.IRON_INGOT, 'L', Material.LAPIS_LAZULI, 'D', Material.DIAMOND, 'S', Material.STICK)),

    VOID_DAGGER("void_dagger", Material.IRON_SWORD, "<gradient:#a855f7:#4c1d95><b>Void Dagger</b></gradient>",
            6, 2.4, 20, Map.of(),
            List.of("<gray>Adaga rápida do vazio.",
                    "<gold>Botão direito: <white>passo do vazio",
                    "<dark_gray>aparece nas costas do inimigo (até 10 blocos)"),
            new String[]{" L ", "CDC", " S "},
            ingredients('L', Material.LAPIS_LAZULI, 'C', Material.COAL, 'D', Material.DIAMOND, 'S', Material.STICK)),

    FROSTBLADE("frostblade", Material.DIAMOND_SWORD, "<gradient:#e0f2fe:#38bdf8><b>Frostblade</b></gradient>",
            7, 1.6, 22, Map.of(),
            List.of("<gray>Cada golpe deixa o inimigo lento.",
                    "<gold>Botão direito: <white>congelar",
                    "<dark_gray>prende o inimigo na mira por 1,5 s (até 12 blocos)"),
            new String[]{" D ", "LDL", " S "},
            ingredients('D', Material.DIAMOND, 'L', Material.LAPIS_LAZULI, 'S', Material.STICK)),

    PHOENIX_BOW("phoenix_bow", Material.BOW, "<gradient:#f97316:#facc15><b>Phoenix Bow</b></gradient>",
            0, 0, 6, Map.of("power", 2, "flame", 1),
            List.of("<gray>Flechas de fogo.",
                    "<gold>Tiro carregado: <white>explosão de fênix",
                    "<dark_gray>pequena explosão onde a flecha cai (não quebra blocos)"),
            new String[]{"RGR", "GBG", "RGR"},
            ingredients('R', Material.REDSTONE, 'G', Material.GOLD_INGOT, 'B', Material.BOW)),

    BATTLE_ROYALE_HELMET("battle_royale_helmet", Material.DIAMOND_HELMET,
            "<gradient:#f5b942:#22d3ee><b>Elmo do Battle Royale</b></gradient>",
            0, 0, 0, Map.of("protection", 3, "unbreaking", 3),
            List.of("<gray>Elmo reforçado do campeão.",
                    "<gold>Passivo: <white>metade do dano da borda"),
            new String[]{"IGI", "DLD"},
            ingredients('I', Material.IRON_INGOT, 'G', Material.GOLD_INGOT, 'D', Material.DIAMOND, 'L', Material.LAPIS_LAZULI));

    private final String id;
    private final Material base;
    private final String name;
    private final double damage;
    private final double speed;
    private final int cooldown;
    private final Map<String, Integer> enchants;
    private final List<String> lore;
    private final String[] shape;
    private final Map<Character, Material> ingredients;

    Legendary(String id, Material base, String name, double damage, double speed, int cooldown,
              Map<String, Integer> enchants, List<String> lore, String[] shape, Map<Character, Material> ingredients) {
        this.id = id;
        this.base = base;
        this.name = name;
        this.damage = damage;
        this.speed = speed;
        this.cooldown = cooldown;
        this.enchants = enchants;
        this.lore = lore;
        this.shape = shape;
        this.ingredients = ingredients;
    }

    public String id() { return id; }
    public Material base() { return base; }
    public String displayName() { return name; }
    public double damage() { return damage; }
    public double speed() { return speed; }
    public int cooldown() { return cooldown; }
    public Map<String, Integer> enchants() { return enchants; }
    public List<String> lore() { return lore; }
    public String[] shape() { return shape.clone(); }
    public Map<Character, Material> ingredients() { return ingredients; }

    /** Grade 3x3 da receita (linha por linha; {@code null} = vazio), para o livro de receitas. */
    public Material[] grid() {
        Material[] out = new Material[9];
        for (int row = 0; row < shape.length; row++) {
            for (int col = 0; col < shape[row].length(); col++) {
                out[row * 3 + col] = ingredients.get(shape[row].charAt(col));
            }
        }
        return out;
    }

    /** Quanto de cada material a receita gasta. */
    public Map<Material, Integer> cost() {
        Map<Material, Integer> out = new LinkedHashMap<>();
        for (Material m : grid()) if (m != null) out.merge(m, 1, Integer::sum);
        return out;
    }

    public static java.util.Optional<Legendary> byId(String id) {
        for (Legendary l : values()) if (l.id.equals(id)) return java.util.Optional.of(l);
        return java.util.Optional.empty();
    }

    private static Map<Character, Material> ingredients(Object... kv) {
        Map<Character, Material> out = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) out.put((Character) kv[i], (Material) kv[i + 1]);
        return out;
    }
}
