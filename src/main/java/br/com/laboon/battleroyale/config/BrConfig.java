package br.com.laboon.battleroyale.config;

import br.com.laboon.battleroyale.special.GearCosmetics;
import br.com.laboon.battleroyale.item.BalanceLimits;
import br.com.laboon.battleroyale.loot.RefillPolicy;
import br.com.laboon.battleroyale.mode.BorderSettings;
import br.com.laboon.battleroyale.mode.DeathmatchSettings;
import br.com.laboon.battleroyale.mode.ModeLoader;
import br.com.laboon.battleroyale.world.WorldSettings;
import org.bukkit.Color;
import org.bukkit.Difficulty;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.Locale;

/**
 * config.yml do Battle Royale (exceto {@code modes}, lido pelo {@code ModeLoader}). Valores inválidos voltam ao padrão
 * e entram em {@code issues}; nada de tempos ou probabilidades fixos no código.
 */
public record BrConfig(Rooms rooms, String lobbyServer, Combat combat, Loot loot, Cages cages, Rewards rewards,
                       BalanceLimits balance, BorderSettings border, DeathmatchSettings deathmatch,
                       WorldSettings world, int scoreboardRefreshTicks, Respawn respawn, Legendary legendary) {

    public record Rooms(String serverName, boolean joinOnConnect, String storage, boolean standalone,
                        int idleTimeoutSeconds, int maxRooms, double maxMemoryUsage, long reservedMemoryMb,
                        long memoryPerRoomMb, Difficulty difficulty) {}

    /**
     * @param killCreditSeconds janela para creditar a eliminação ao último atacante (inclusive queda no vazio)
     * @param voidMargin        blocos abaixo do limite inferior do mapa em que o jogador morre no vazio
     * @param rejoinSeconds     tempo para reconectar sem ser eliminado (0 = desconectar elimina)
     * @param dropItemsOnDeath  o inventário de quem morre cai no chão (fora do vazio)
     */
    public record Combat(int killCreditSeconds, int voidMargin, int rejoinSeconds, boolean dropItemsOnDeath) {}

    /** @param seed semente do loot ({@code 0} = aleatória por partida; fixa para reproduzir um problema) */
    public record Loot(long seed, RefillPolicy refillPolicy) {}

    /**
     * Jaulas: modelo 3D (item_display) + barreiras.
     *
     * @param color           cor das gemas no solo
     * @param deathmatchColor cor das gemas nas jaulas do deathmatch
     */
    public record Cages(String model, Color color, Color deathmatchColor, boolean teamColored) {}

    /**
     * Quem morre no primeiro PvP (banho de sangue) renasce no ar, de glider, só com a bússola rastreadora e o
     * livro de receitas.
     *
     * @param max    renascimentos por jogador na fase ({@code 0} = sem limite)
     * @param height blocos acima do chão onde o jogador reaparece
     * @param model  modelo do glider sem o Laboon (com ele, vale o glider escolhido nos cosméticos)
     */
    public record Respawn(boolean enabled, int max, int height, String model) {}

    /**
     * Itens lendários fabricados na mesa de trabalho (receitas no livro).
     *
     * @param oncePerPlayer cada lendário só uma vez por jogador em cada partida
     * @param announce      avisa a sala quando alguém fabrica um
     */
    public record Legendary(boolean enabled, boolean oncePerPlayer, boolean announce) {}

    public record Rewards(long coinsWin, long coinsKill, long coinsParticipation, long xpWin, long xpKill,
                          long xpParticipation) {}

    static Color color(String value, String key, int fallback, List<String> issues) {
        String hex = value == null ? "" : value.trim().replace("#", "");
        if (hex.matches("[0-9a-fA-F]{6}")) return Color.fromRGB(Integer.parseInt(hex, 16));
        issues.add(key + " deve ser uma cor #RRGGBB (usando #" + String.format("%06X", fallback) + ")");
        return Color.fromRGB(fallback);
    }

    public static BrConfig load(ConfigurationSection c, List<String> issues) {
        ConfigurationSection r = c.getConfigurationSection("rooms");
        String storage = r == null ? "auto" : r.getString("storage", "auto").trim().toLowerCase(Locale.ROOT);
        if (!List.of("auto", "slime", "pasta", "folder").contains(storage)) {
            issues.add("rooms.storage deve ser auto, slime ou pasta (usando auto)");
            storage = "auto";
        }
        double usage = r == null ? 0.8 : r.getDouble("capacity.max-memory-usage", 0.8);
        if (usage <= 0 || usage > 1) {
            issues.add("rooms.capacity.max-memory-usage deve estar entre 0 e 1 (usando 0.80)");
            usage = 0.8;
        }
        Rooms rooms = new Rooms(r == null ? "" : r.getString("server-name", "").trim(),
                r == null || r.getBoolean("join-on-connect", true), storage, r != null && r.getBoolean("standalone", false),
                r == null ? 60 : Math.max(35, r.getInt("idle-timeout-seconds", 60)),
                r == null ? 0 : Math.max(0, r.getInt("capacity.max-rooms", 0)), usage,
                r == null ? 512 : Math.max(0, r.getLong("capacity.reserved-memory-mb", 512)),
                r == null ? 600 : Math.max(1, r.getLong("capacity.memory-per-room-mb", 600)),
                difficulty(r == null ? "normal" : r.getString("world.difficulty", "normal"), issues));

        Combat combat = new Combat(Math.max(1, c.getInt("combat.kill-credit-seconds", 15)),
                Math.max(1, c.getInt("combat.void-margin", 10)), Math.max(0, c.getInt("combat.rejoin-seconds", 0)),
                c.getBoolean("combat.drop-items-on-death", true));

        RefillPolicy policy;
        try {
            policy = RefillPolicy.valueOf(c.getString("loot.refill-policy", "REPLACE").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            issues.add("loot.refill-policy deve ser REPLACE ou EMPTY_SLOTS (usando REPLACE)");
            policy = RefillPolicy.REPLACE;
        }
        Loot loot = new Loot(c.getLong("loot.seed", 0L), policy);

        // o modelo do config só vale sem o Laboon: com ele, cada jogador usa a jaula escolhida nos cosméticos
        String cageModel = c.getString("cages.model", GearCosmetics.DEFAULT_CAGE).trim().toLowerCase(Locale.ROOT);
        if (cageModel.equals("battleroyale:cage")) cageModel = GearCosmetics.DEFAULT_CAGE; // modelo antigo, removido
        if (!cageModel.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            issues.add("cages.model inválido (usando " + GearCosmetics.DEFAULT_CAGE + ")");
            cageModel = GearCosmetics.DEFAULT_CAGE;
        }
        Cages cages = new Cages(cageModel, color(c.getString("cages.color", "#22D3EE"), "cages.color", 0x22D3EE, issues),
                color(c.getString("cages.deathmatch-color", "#EF4444"), "cages.deathmatch-color", 0xEF4444, issues),
                c.getBoolean("cages.team-colored", true));

        // idem: com o Laboon, cada jogador usa o glider escolhido nos cosméticos
        String chute = c.getString("respawn.glider-model", GearCosmetics.DEFAULT_GLIDER).trim().toLowerCase(Locale.ROOT);
        if (!chute.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            issues.add("respawn.glider-model inválido (usando " + GearCosmetics.DEFAULT_GLIDER + ")");
            chute = GearCosmetics.DEFAULT_GLIDER;
        }
        Respawn respawn = new Respawn(c.getBoolean("respawn.enabled", true), Math.max(0, c.getInt("respawn.max", 0)),
                Math.max(10, Math.min(200, c.getInt("respawn.height", 70))), chute);
        Legendary legendary = new Legendary(c.getBoolean("legendary.enabled", true),
                c.getBoolean("legendary.once-per-player", true), c.getBoolean("legendary.announce", true));

        Rewards rewards = new Rewards(c.getLong("rewards.coins.win", 50), c.getLong("rewards.coins.kill", 10),
                c.getLong("rewards.coins.participation", 5), c.getLong("rewards.experience.win", 100),
                c.getLong("rewards.experience.kill", 20), c.getLong("rewards.experience.participation", 10));

        BorderSettings border = ModeLoader.border(c.getConfigurationSection("border"), BorderSettings.DEFAULT);
        DeathmatchSettings deathmatch = ModeLoader.deathmatch(c.getConfigurationSection("deathmatch"), DeathmatchSettings.DEFAULT);

        return new BrConfig(rooms, c.getString("lobby.server", "auto"), combat, loot, cages, rewards,
                BalanceLimits.load(c.getConfigurationSection("balance")), border, deathmatch,
                WorldSettings.load(c.getConfigurationSection("world"), issues),
                Math.max(5, c.getInt("scoreboard.refresh-ticks", 20)), respawn, legendary);
    }

    private static Difficulty difficulty(String raw, List<String> issues) {
        String v = raw.trim().toUpperCase(Locale.ROOT);
        for (Difficulty d : Difficulty.values()) if (d.name().equals(v)) return d;
        issues.add("rooms.world.difficulty deve ser peaceful, easy, normal ou hard (usando normal)");
        return Difficulty.NORMAL;
    }
}
