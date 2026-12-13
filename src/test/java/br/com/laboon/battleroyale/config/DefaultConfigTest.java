package br.com.laboon.battleroyale.config;

import br.com.laboon.battleroyale.game.BrPhase;
import br.com.laboon.battleroyale.item.ItemSpec;
import br.com.laboon.battleroyale.loot.ChestType;
import br.com.laboon.battleroyale.loot.LootItem;
import br.com.laboon.battleroyale.loot.LootPhase;
import br.com.laboon.battleroyale.loot.LootTables;
import br.com.laboon.battleroyale.mode.BrMode;
import br.com.laboon.battleroyale.mode.ModeLoader;
import br.com.laboon.battleroyale.mode.TimelineEvent;
import org.bukkit.Difficulty;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class DefaultConfigTest {

    @Test
    void configHasNoIssuesAndTheHungerGamesTimeline() {
        List<String> issues = new ArrayList<>();
        YamlConfiguration c = DefaultResources.yaml("config.yml");
        BrConfig cfg = BrConfig.load(c, issues);
        List<BrMode> modes = ModeLoader.load(c.getConfigurationSection("modes"), cfg.border(), cfg.deathmatch(), issues);
        assertEquals(List.of(), issues);
        assertEquals(List.of("solo"), modes.stream().map(BrMode::id).toList(), "duplas desligado por padrão");
        BrMode solo = modes.getFirst();
        assertEquals(24, solo.maxPlayers());
        assertEquals(24, solo.islands(), "uma jaula por jogador");
        assertEquals("solo", solo.statsMode());
        // 2 min de PvP, 10 min de mineração, PvP de volta, borda, deathmatch
        assertEquals(120, solo.timeline().secondOf(TimelineEvent.PVP_OFF).orElseThrow());
        assertEquals(720, solo.timeline().secondOf(TimelineEvent.PVP_ON).orElseThrow());
        assertEquals(900, solo.timeline().secondOf(TimelineEvent.BORDER).orElseThrow());
        assertEquals(1620, solo.timeline().secondOf(TimelineEvent.DEATHMATCH).orElseThrow());
        assertTrue(solo.timeline().secondOf(TimelineEvent.BORDER).orElseThrow() + solo.border().shrinkSeconds()
                <= solo.timeline().secondOf(TimelineEvent.DEATHMATCH).orElseThrow(), "a borda termina antes do deathmatch");
        assertEquals(Difficulty.NORMAL, cfg.rooms().difficulty());
        assertEquals(1000, cfg.world().borderRadius(), "mapa de 2000x2000 com centro em 0,0");
        assertEquals("Terra:OVERWORLD", cfg.world().generator(), "terreno do Terra; sem o plugin, o gerador próprio");
        assertTrue(cfg.world().ores().enabled());
    }

    @Test
    void duosModeLoadsWhenEnabled() {
        List<String> issues = new ArrayList<>();
        YamlConfiguration c = DefaultResources.yaml("config.yml");
        c.set("modes.duplas.enabled", true);
        BrConfig cfg = BrConfig.load(c, issues);
        List<BrMode> modes = ModeLoader.load(c.getConfigurationSection("modes"), cfg.border(), cfg.deathmatch(), issues);
        assertEquals(List.of(), issues);
        BrMode duo = modes.stream().filter(BrMode::teams).findFirst().orElseThrow();
        assertEquals(12, duo.islands());
        assertEquals("doubles", duo.statsMode());
    }

    @Test
    void lootHasFourTablesWithoutIssues() {
        List<String> issues = new ArrayList<>();
        LootTables tables = LootTables.load(DefaultResources.yaml("loot.yml"), DefaultResources.parser(), issues);
        assertEquals(List.of(), issues);
        for (ChestType type : ChestType.values()) {
            for (LootPhase phase : LootPhase.values()) {
                assertTrue(tables.find("normal", type, phase).isPresent(), LootTables.id("normal", type, phase));
            }
        }
        assertEquals(4, tables.ids().size());
        // a Cornucópia tem o melhor equipamento; itens exclusivos dela não estão nos baús do mapa
        assertTrue(materials(tables, "normal-middle-initial").contains("IRON_SWORD"));
        assertFalse(materials(tables, "normal-field-initial").contains("ENDER_PEARL"));
        for (String id : tables.ids()) {
            if (!id.contains("-field-")) continue;
            for (LootItem i : tables.find(id).orElseThrow().items()) {
                assertTrue(i.chestTypes().isEmpty() || i.chestTypes().contains(ChestType.FIELD), id + " " + i.spec().material());
            }
        }
    }

    private static Set<String> materials(LootTables t, String id) {
        return t.find(id).orElseThrow().items().stream().map(i -> i.spec().material()).collect(Collectors.toSet());
    }

    @Test
    void enchantAboveBalanceIsCapped() {
        List<String> issues = new ArrayList<>();
        ItemSpec spec = DefaultResources.parser().parse(Map.of("material", "DIAMOND_SWORD", "enchants", Map.of("sharpness", 10)), "x", issues);
        assertEquals(2, spec.enchants().get("sharpness"));
        assertEquals(1, issues.size());
        assertNull(DefaultResources.parser().parse(Map.of("material", "NAO_EXISTE"), "y", issues));
    }

    @Test
    void scoreboardAndEveryMessageTheGameUsesExist() {
        List<String> issues = new ArrayList<>();
        var sb = br.com.laboon.battleroyale.hud.ScoreboardConfig.load(DefaultResources.yaml("scoreboard.yml"), issues);
        assertEquals(List.of(), issues);
        assertTrue(sb.title().contains("BATTLE ROYALE"));
        Messages m = new Messages(DefaultResources.yaml("messages.yml"));
        List<String> keys = new ArrayList<>(List.of("join.joined", "join.left", "join.no-room", "join.already",
                "join.unknown-mode", "join.searching", "leave.left", "leave.not-in-game", "lobby.connecting",
                "rejoin.disconnected", "rejoin.back", "countdown.tick", "countdown.cancelled", "countdown.announce",
                "cages.closed", "cages.opened", "events.none", "deathmatch.early", "deathmatch.teleport",
                "death.timeout", "spectator.info", "results.draw-name", "results.lines", "victory.broadcast",
                "states.pvp-on", "states.pvp-off", "bossbar.waiting", "bossbar.cages", "bossbar.next", "bossbar.ending",
                "stats.lines", "help.player", "help.admin", "no-permission", "lobby-items.leave.name"));
        for (TimelineEvent e : TimelineEvent.values()) {
            for (String part : List.of("name", "warning", "now")) keys.add("events." + e.key() + "." + part);
        }
        for (String t : List.of("countdown", "cages", "start", "pvp-off", "pvp-on", "refill", "border", "deathmatch",
                "deathmatch-cages", "death", "victory", "defeat", "draw")) {
            keys.add("titles." + t + ".title");
        }
        for (String cause : List.of("void", "disconnect", "killed", "fall", "fire", "generic")) {
            keys.add("death." + cause);
            if (!cause.equals("killed")) keys.add("death." + cause + "-killed");
        }
        for (BrPhase phase : BrPhase.values()) keys.add("states." + phase.name().toLowerCase(Locale.ROOT));
        for (String key : keys) assertTrue(m.has(key), "mensagem ausente: " + key);
    }
}
