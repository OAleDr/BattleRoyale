package br.com.laboon.battleroyale.game;

import br.com.laboon.game.scheduler.GameScheduler;
import br.com.laboon.game.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;

/**
 * {@link GameScheduler} do Laboon-Game sobre o scheduler do Bukkit (mesmo do CTF): timers, contagens e o relógio da
 * partida rodam na thread principal. Duração convertida em ticks (50 ms).
 */
public final class BukkitGameScheduler implements GameScheduler {

    private static final ScheduledTask CANCELLED = new ScheduledTask() {
        @Override public void cancel() {}
        @Override public boolean isCancelled() { return true; }
    };

    private final Plugin plugin;

    public BukkitGameScheduler(Plugin plugin) {
        this.plugin = plugin;
    }

    static long ticks(Duration d) {
        return Math.max(0, (d.toMillis() + 49) / 50);
    }

    @Override
    public ScheduledTask runLater(Runnable task, Duration delay) {
        if (!plugin.isEnabled()) return CANCELLED;
        return wrap(Bukkit.getScheduler().runTaskLater(plugin, task, ticks(delay)));
    }

    @Override
    public ScheduledTask runRepeating(Runnable task, Duration initialDelay, Duration period) {
        if (period.isZero() || period.isNegative()) throw new IllegalArgumentException("period deve ser > 0");
        if (!plugin.isEnabled()) return CANCELLED;
        return wrap(Bukkit.getScheduler().runTaskTimer(plugin, task, ticks(initialDelay), Math.max(1, ticks(period))));
    }

    @Override
    public long nowMillis() {
        return System.currentTimeMillis();
    }

    private static ScheduledTask wrap(BukkitTask task) {
        return new ScheduledTask() {
            @Override public void cancel() { task.cancel(); }
            @Override public boolean isCancelled() { return task.isCancelled(); }
        };
    }
}
