package br.com.laboon.battleroyale.hud;

import br.com.laboon.bukkit.api.LaboonScoreboard;
import br.com.laboon.battleroyale.util.Text;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * Placares de UMA sala (sidebar do {@link LaboonScoreboard} do Laboon, um por jogador). Atualizados pela tarefa
 * única da sala; ninguém de fora da sala recebe nada daqui. No doubles, cada placar também colore o nome dos
 * jogadores pela cor da dupla (identificação visual do time).
 */
public final class BrScoreboards {

    /** Valores dos placeholders para um jogador. */
    public interface Values extends Function<Player, String[]> {}

    private final Logger logger;
    private final Map<UUID, LaboonScoreboard> boards = new HashMap<>();
    private boolean warned;

    public BrScoreboards(Logger logger) {
        this.logger = logger;
    }

    public void add(Player p, String title) {
        remove(p.getUniqueId());
        try {
            LaboonScoreboard board = new LaboonScoreboard(p, "");
            // imagem do Battle Royale (pack do Laboon) no título; o texto do config fica para quem não tem o pack
            board.setTitle(br.com.laboon.bukkit.display.ModeLogo.BATTLE_ROYALE.component());
            board.show();
            boards.put(p.getUniqueId(), board);
        } catch (RuntimeException | LinkageError e) {
            if (!warned) logger.warning("[Placar] indisponível: " + e);
            warned = true;
        }
    }

    public void remove(UUID id) {
        LaboonScoreboard board = boards.remove(id);
        if (board == null) return;
        try {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) board.destroy();
        } catch (RuntimeException ignored) {
            // jogador saindo
        }
    }

    public void clear() {
        for (UUID id : List.copyOf(boards.keySet())) remove(id);
    }

    /** Redesenha as linhas de todos (a primeira linha da lista fica no topo). */
    public void render(List<String> lines, Values values) {
        for (Map.Entry<UUID, LaboonScoreboard> e : boards.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) continue;
            LaboonScoreboard board = e.getValue();
            try {
                String[] v = values.apply(p);
                List<net.kyori.adventure.text.Component> parsed = new java.util.ArrayList<>(lines.size());
                for (String line : lines) parsed.add(Text.parse(line, v));
                board.setLines(parsed); // linha larga (mapa de nome grande) quebra em duas
                board.update();
            } catch (RuntimeException ex) {
                if (!warned) logger.warning("[Placar] falha ao atualizar: " + ex);
                warned = true;
            }
        }
    }

    /**
     * Cores dos times no placar de cada jogador da sala (nome e tab). {@code teams}: nome → cor RGB e rótulo.
     */
    public void teams(Map<String, TeamLabel> teams) {
        for (LaboonScoreboard board : boards.values()) {
            Scoreboard sb = board.getScoreboard();
            for (Team t : List.copyOf(sb.getTeams())) if (t.getName().startsWith("sw_team_")) t.unregister();
            Map<String, Team> byColor = new HashMap<>();
            for (Map.Entry<String, TeamLabel> e : teams.entrySet()) {
                TeamLabel label = e.getValue();
                Team team = byColor.computeIfAbsent(label.key(), k -> {
                    Team t = sb.registerNewTeam("sw_team_" + k);
                    NamedTextColor named = NamedTextColor.nearestTo(TextColor.color(label.rgb()));
                    t.color(named);
                    t.prefix(Text.parse("<" + named + ">[" + label.tag() + "] "));
                    t.setAllowFriendlyFire(false);
                    return t;
                });
                team.addEntry(e.getKey());
            }
        }
    }

    public record TeamLabel(String key, int rgb, String tag) {}
}
