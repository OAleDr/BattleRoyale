package br.com.laboon.battleroyale.util;

import br.com.laboon.game.geometry.Coordinate;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Coordenadas do domínio ({@link Coordinate}) ↔ Bukkit ↔ YAML, no mesmo formato dos mapas do CTF. */
public final class Coords {

    private Coords() {
    }

    public static Coordinate of(Location l) {
        return new Coordinate(round(l.getX()), round(l.getY()), round(l.getZ()), (float) round(l.getYaw()), (float) round(l.getPitch()));
    }

    /** Centro do bloco (spawns, cages, centro do mapa definidos no editor). */
    public static Coordinate blockCenter(Location l) {
        return new Coordinate(l.getBlockX() + 0.5, l.getBlockY(), l.getBlockZ() + 0.5,
                (float) (Math.round(l.getYaw() / 45.0) * 45.0), 0f);
    }

    public static Coordinate block(Block b) {
        return new Coordinate(b.getX(), b.getY(), b.getZ());
    }

    public static Location location(World w, Coordinate c) {
        return new Location(w, c.x(), c.y(), c.z(), c.yaw(), c.pitch());
    }

    public static Block block(World w, Coordinate c) {
        return w.getBlockAt((int) Math.floor(c.x()), (int) Math.floor(c.y()), (int) Math.floor(c.z()));
    }

    public static Map<String, Object> toMap(Coordinate c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("x", c.x());
        m.put("y", c.y());
        m.put("z", c.z());
        if (c.yaw() != 0) m.put("yaw", (double) c.yaw());
        if (c.pitch() != 0) m.put("pitch", (double) c.pitch());
        return m;
    }

    public static Optional<Coordinate> fromSection(ConfigurationSection s) {
        return s == null ? Optional.empty() : fromMap(s.getValues(false));
    }

    public static Optional<Coordinate> fromMap(Map<?, ?> m) {
        if (m == null) return Optional.empty();
        Double x = num(m.get("x")), y = num(m.get("y")), z = num(m.get("z"));
        if (x == null || y == null || z == null) return Optional.empty();
        Double yaw = num(m.get("yaw")), pitch = num(m.get("pitch"));
        return Optional.of(new Coordinate(x, y, z, yaw == null ? 0f : yaw.floatValue(), pitch == null ? 0f : pitch.floatValue()));
    }

    public static String format(Coordinate c) {
        return String.format(Locale.ROOT, "%.1f, %.1f, %.1f", c.x(), c.y(), c.z());
    }

    public static double distance(Coordinate a, Coordinate b) {
        double dx = a.x() - b.x(), dy = a.y() - b.y(), dz = a.z() - b.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static Double num(Object o) {
        double v;
        if (o instanceof Number n) v = n.doubleValue();
        else if (o instanceof String s) {
            try {
                v = Double.parseDouble(s.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        } else return null;
        return Double.isFinite(v) && Math.abs(v) < 3.0E7 ? v : null;
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
