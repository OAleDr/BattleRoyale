package br.com.laboon.battleroyale.integration;

import br.com.laboon.battleroyale.BattleRoyalePlugin;
import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrPhase;
import br.com.laboon.battleroyale.game.JoinOutcome;
import br.com.laboon.battleroyale.mode.BrMode;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Base dos testes de integração: servidor MockBukkit, um plugin "Laboon" simulado e o Battle Royale carregado de
 * verdade (onEnable completo) com tempos curtos. A sala gera o mundo pelo {@code WorldFactory} real (o MockBukkit
 * devolve um mundo plano, sem o gerador vanilla), com Cornucópia, jaulas, ruínas e arena do deathmatch.
 */
abstract class BattleRoyaleTestBase {

    /** Tempos curtos dos modos de teste (segundos). */
    static final int COUNTDOWN = 3, CAGES = 2, PVP_OFF = 4, PVP_ON = 8, REFILL = 8, BORDER = 10, DEATHMATCH = 16,
            END = 40, ENDING = 2, DM_WARNING = 2, DM_FREEZE = 2, DM_DURATION = 6;

    protected ServerMock server;
    protected Plugin laboon;
    protected BattleRoyalePlugin plugin;

    @BeforeEach
    void boot() {
        server = MockBukkit.mock();
        server.addSimpleWorld("world"); // o mundo principal do servidor (para onde os jogadores voltam)
        laboon = MockBukkit.createMockPlugin("Laboon");
        writeConfig();
        plugin = MockBukkit.load(BattleRoyalePlugin.class);
        assertTrue(plugin.isEnabled(), "plugin habilitado");
    }

    @AfterEach
    void shutdown() {
        MockBukkit.unmock();
    }

    // ------------------------------------------------------------------ config

    File dataFolder() {
        YamlConfiguration meta = resource("/plugin.yml");
        try {
            return new File(server.getPluginManager().getParentTemporaryDirectory(), meta.getString("name") + "-" + meta.getString("version"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static YamlConfiguration resource(String path) {
        try (var in = Objects.requireNonNull(BattleRoyalePlugin.class.getResourceAsStream(path));
             var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    void writeConfig() {
        YamlConfiguration y = resource("/config.yml");
        y.set("rooms.standalone", true);
        y.set("rooms.join-on-connect", false);
        y.set("rooms.capacity.max-memory-usage", 1.0);
        y.set("rooms.capacity.reserved-memory-mb", 0);
        y.set("rooms.capacity.memory-per-room-mb", 1);
        y.set("waiting-island.enabled", false);
        y.set("world.border-radius", 60);
        y.set("world.pregen-radius", 32);
        y.set("world.seed-attempts", 1);
        y.set("world.surface-ruins", 4);
        y.set("world.deathmatch.distance", 120);
        y.set("border.shrink-seconds", 4);
        y.set("border.stages", 1); // etapas e pausas: StagedBorderIT
        y.set("deathmatch.players", 2);
        y.set("deathmatch.warning", DM_WARNING);
        y.set("deathmatch.freeze-seconds", DM_FREEZE);
        y.set("deathmatch.shrink-seconds", 3);
        y.set("deathmatch.duration", DM_DURATION);
        for (String mode : List.of("solo", "duplas")) {
            String p = "modes." + mode + ".";
            y.set(p + "enabled", true);
            y.set(p + "min-players", 2);
            y.set(p + "warm-rooms", 0);
            y.set(p + "countdown", COUNTDOWN);
            y.set(p + "full-countdown", 1);
            y.set(p + "cage-time", CAGES);
            y.set(p + "ending-time", ENDING);
            y.set(p + "events.pvp-off", PVP_OFF);
            y.set(p + "events.pvp-on", PVP_ON);
            y.set(p + "events.refill", REFILL);
            y.set(p + "events.border", BORDER);
            y.set(p + "events.deathmatch", DEATHMATCH);
            y.set(p + "events.end", END);
            y.set(p + "events.warnings", List.of(2));
        }
        y.set("respawn.enabled", false); // ligado só no RespawnIT
        customize(y);
        File file = new File(dataFolder(), "config.yml");
        file.getParentFile().mkdirs();
        try {
            y.save(file);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Ajustes extras do config.yml por teste. */
    void customize(YamlConfiguration config) {
    }

    // ------------------------------------------------------------------ partida

    BrMode mode(String id) {
        return plugin.rooms().mode(id).orElseThrow();
    }

    /** Abre uma sala (gera o mundo) e espera ficar pronta, rodando o agendador. */
    BrGame openRoom(String mode) {
        CompletableFuture<Optional<BrGame>> f = plugin.rooms().open(mode(mode));
        for (int i = 0; i < 400 && !f.isDone(); i++) server.getScheduler().performTicks(1);
        assertTrue(f.isDone(), "a sala não ficou pronta");
        return f.join().orElseThrow(() -> new AssertionError("sala não abriu"));
    }

    PlayerMock[] join(BrGame game, int n, String prefix) {
        PlayerMock[] out = new PlayerMock[n];
        for (int i = 0; i < n; i++) {
            out[i] = server.addPlayer(prefix + i);
            assertEquals(JoinOutcome.JOINED, game.join(out[i]));
        }
        return out;
    }

    /** Avança até o relógio oficial da partida chegar a {@code elapsed}. */
    void untilElapsed(BrGame g, int elapsed) {
        for (int i = 0; i < 20 * 600 && g.elapsed() < elapsed && g.phase().clockRunning(); i++) server.getScheduler().performTicks(1);
        assertEquals(elapsed, g.elapsed());
    }

    void seconds(int s) {
        server.getScheduler().performTicks(20L * s);
    }

    /** Da contagem até as jaulas abrirem. */
    void startAndOpen(BrGame game) {
        seconds(COUNTDOWN + 1);
        assertEquals(BrPhase.CAGES, game.phase());
        seconds(CAGES + 1);
        assertEquals(BrPhase.BLOODBATH, game.phase());
    }

    static boolean anyItems(org.bukkit.inventory.Inventory inv) {
        for (var i : inv.getContents()) if (i != null && !i.getType().isAir()) return true;
        return false;
    }
}
