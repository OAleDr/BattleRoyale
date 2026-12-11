package br.com.laboon.battleroyale.game;

import br.com.laboon.battleroyale.mode.BorderSettings;
import br.com.laboon.battleroyale.mode.BrMode;
import br.com.laboon.battleroyale.mode.DeathmatchSettings;
import br.com.laboon.battleroyale.mode.Timeline;
import br.com.laboon.battleroyale.mode.TimelineEvent;
import br.com.laboon.game.GameSettings;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SettingsTest {

    static BrMode mode(String id, int teamSize, int max) {
        Map<TimelineEvent, Integer> at = new EnumMap<>(TimelineEvent.class);
        at.put(TimelineEvent.PVP_OFF, 120);
        at.put(TimelineEvent.PVP_ON, 720);
        at.put(TimelineEvent.REFILL, 720);
        at.put(TimelineEvent.BORDER, 900);
        at.put(TimelineEvent.DEATHMATCH, 1320);
        at.put(TimelineEvent.END, 1500);
        return new BrMode(id, id, 2, max, teamSize, 30, 10, 10, 10, new Timeline(at, List.of(60), List.of()), "normal",
                teamSize > 1 ? "doubles" : "solo", List.of(), 0, 0, BorderSettings.DEFAULT, DeathmatchSettings.DEFAULT);
    }

    @Test
    void capacityFollowsTheMode() {
        GameSettings solo = BrGameMode.settings(mode("solo", 1, 24), null, 0, 10);
        assertEquals(24, solo.maxPlayers());
        assertFalse(solo.teamsEnabled());
        GameSettings duo = BrGameMode.settings(mode("duplas", 2, 24), null, 0, 10);
        assertEquals(24, duo.maxPlayers());
        assertTrue(duo.teamsEnabled());
        assertEquals(12, duo.teamCount());
        assertEquals(2, duo.teamSize());
        assertEquals(10, duo.damageWindowSeconds());
        assertEquals(0, duo.timeLimitSeconds(), "o fim por tempo é do Battle Royale (deathmatch), não do Laboon");
    }

    @Test
    void rulesHaveNoFriendlyFireAndAllowSpectators() {
        var rules = new BrGameMode(BrGameMode.settings(mode("solo", 1, 24), null, 0, 10), false).createRules();
        assertFalse(rules.enabled(br.com.laboon.game.rules.GameRule.FRIENDLY_FIRE));
        assertTrue(rules.enabled(br.com.laboon.game.rules.GameRule.ALLOW_SPECTATING));
        assertFalse(rules.enabled(br.com.laboon.game.rules.GameRule.ALLOW_REJOIN));
    }
}
