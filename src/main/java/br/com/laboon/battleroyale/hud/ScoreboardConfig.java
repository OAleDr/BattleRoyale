package br.com.laboon.battleroyale.hud;

import org.bukkit.configuration.ConfigurationSection;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** scoreboard.yml: título e linhas por fase (MiniMessage com placeholders). */
public record ScoreboardConfig(String title, Map<Stage, List<String>> lines, String dateFormat) {

    public enum Stage { WAITING, STARTING, GAME, DEATHMATCH, ENDING }

    public static ScoreboardConfig load(ConfigurationSection s, List<String> issues) {
        Map<Stage, List<String>> lines = new EnumMap<>(Stage.class);
        for (Stage stage : Stage.values()) {
            List<String> l = s == null ? List.of() : s.getStringList("lines." + stage.name().toLowerCase(java.util.Locale.ROOT));
            if (l.size() > 15) {
                issues.add("scoreboard.yml: " + stage + " com mais de 15 linhas (cortado)");
                l = l.subList(0, 15);
            }
            lines.put(stage, List.copyOf(l));
        }
        if (lines.get(Stage.DEATHMATCH).isEmpty()) lines.put(Stage.DEATHMATCH, lines.get(Stage.GAME));
        return new ScoreboardConfig(s == null ? "<gold><bold>BATTLE ROYALE" : s.getString("title", "<gold><bold>BATTLE ROYALE"),
                lines, s == null ? "dd/MM/yy" : s.getString("date-format", "dd/MM/yy"));
    }
}
