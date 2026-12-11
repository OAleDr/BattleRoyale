package br.com.laboon.battleroyale.mode;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Lê {@code modes} do config.yml. Modo inválido vira aviso e fica de fora. */
public final class ModeLoader {

    private ModeLoader() {
    }

    public static List<BrMode> load(ConfigurationSection modes, BorderSettings borderDefaults,
                                    DeathmatchSettings deathmatchDefaults, List<String> issues) {
        List<BrMode> out = new ArrayList<>();
        if (modes == null) {
            issues.add("config.yml: seção 'modes' ausente");
            return out;
        }
        for (String key : modes.getKeys(false)) {
            ConfigurationSection s = modes.getConfigurationSection(key);
            String id = key.toLowerCase(Locale.ROOT);
            if (s == null || !id.matches("[a-z0-9_-]{1,32}")) {
                issues.add("modes." + key + ": id inválido");
                continue;
            }
            if (!s.getBoolean("enabled", true)) continue;
            try {
                int teamSize = Math.max(1, s.getInt("teams.size", 1));
                int max = s.getInt("max-players", 24);
                int min = Math.max(1, s.getInt("min-players", 2));
                if (max < Math.max(2, min)) {
                    issues.add("modes." + key + ": max-players menor que min-players (usando " + Math.max(2, min) + ")");
                    max = Math.max(2, min);
                }
                Map<TimelineEvent, Integer> at = new EnumMap<>(TimelineEvent.class);
                for (TimelineEvent e : TimelineEvent.values()) at.put(e, s.getInt("events." + e.key(), 0));
                List<Integer> warnings = s.getIntegerList("events.warnings");
                if (warnings.isEmpty()) warnings = List.of(60, 30, 10, 5);
                Timeline timeline = new Timeline(at, warnings, List.of(TimelineEvent.PVP_OFF, TimelineEvent.PVP_ON,
                        TimelineEvent.BORDER, TimelineEvent.DEATHMATCH));
                timeline.validate().forEach(i -> issues.add("modes." + key + ".events: " + i));
                out.add(new BrMode(id, s.getString("display-name", key), min, max, teamSize,
                        Math.max(1, s.getInt("countdown", 30)), Math.max(1, s.getInt("full-countdown", 10)),
                        Math.max(0, s.getInt("cage-time", 10)), Math.max(1, s.getInt("ending-time", 10)), timeline,
                        s.getString("loot-table", "normal").toLowerCase(Locale.ROOT),
                        s.getString("stats-mode", teamSize > 1 ? "doubles" : "solo").toLowerCase(Locale.ROOT),
                        s.getStringList("maps"), Math.max(0, s.getInt("warm-rooms", 0)), Math.max(0, s.getInt("max-rooms", 0)),
                        border(s.getConfigurationSection("border"), borderDefaults),
                        deathmatch(s.getConfigurationSection("deathmatch"), deathmatchDefaults)));
            } catch (IllegalArgumentException e) {
                issues.add("modes." + key + ": " + e.getMessage());
            }
        }
        if (out.isEmpty()) issues.add("nenhum modo habilitado em config.yml");
        return out;
    }

    public static BorderSettings border(ConfigurationSection b, BorderSettings d) {
        if (b == null) return d;
        return new BorderSettings(b.getInt("shrink-seconds", d.shrinkSeconds()), b.getDouble("final-radius", d.finalRadius()),
                b.getDouble("damage", d.damage()), b.getDouble("buffer", d.buffer()), b.getInt("warning-distance", d.warning()),
                b.getInt("stages", d.stages()), b.getInt("pause-seconds", d.pauseSeconds()));
    }

    public static DeathmatchSettings deathmatch(ConfigurationSection m, DeathmatchSettings d) {
        if (m == null) return d;
        return new DeathmatchSettings(m.getInt("players", d.players()), m.getInt("warning", d.warning()),
                m.getInt("freeze-seconds", d.freezeSeconds()), m.getInt("shrink-seconds", d.shrinkSeconds()),
                m.getDouble("final-radius", d.finalRadius()), m.getInt("duration", d.duration()));
    }
}
