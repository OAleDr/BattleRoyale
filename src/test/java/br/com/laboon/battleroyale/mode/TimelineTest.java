package br.com.laboon.battleroyale.mode;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TimelineTest {

    private final Timeline classic = new Timeline(Map.of(TimelineEvent.PVP_OFF, 120, TimelineEvent.PVP_ON, 720,
            TimelineEvent.BORDER, 900, TimelineEvent.DEATHMATCH, 1320, TimelineEvent.END, 1500), List.of(60, 30, 10, 5),
            List.of(TimelineEvent.PVP_OFF, TimelineEvent.PVP_ON, TimelineEvent.DEATHMATCH));

    @Test
    void warningsBeforeWarnedEvents() {
        for (int before : new int[]{60, 30, 10, 5}) {
            assertEquals(List.of(new Timeline.Warning(TimelineEvent.PVP_OFF, before)), classic.due(120 - before));
            assertEquals(List.of(new Timeline.Warning(TimelineEvent.DEATHMATCH, before)), classic.due(1320 - before));
        }
        assertEquals(List.of(), classic.due(121));
        assertEquals(List.of(), classic.due(900 - 30), "a borda não está na lista de avisos");
    }

    @Test
    void triggersAtTheConfiguredSecond() {
        assertEquals(List.of(new Timeline.Trigger(TimelineEvent.PVP_OFF)), classic.due(120));
        assertEquals(List.of(new Timeline.Trigger(TimelineEvent.PVP_ON)), classic.due(720));
        assertEquals(List.of(new Timeline.Trigger(TimelineEvent.BORDER)), classic.due(900));
        assertEquals(List.of(new Timeline.Trigger(TimelineEvent.END)), classic.due(1500));
        assertEquals(1500, classic.endSecond());
    }

    @Test
    void nextEventForTheScoreboard() {
        assertEquals(new Timeline.Next(TimelineEvent.PVP_OFF, 35), classic.next(85).orElseThrow());
        assertEquals(new Timeline.Next(TimelineEvent.PVP_ON, 600), classic.next(120).orElseThrow());
        assertEquals(new Timeline.Next(TimelineEvent.END, 180), classic.next(1320).orElseThrow());
        assertTrue(classic.next(1500).isEmpty());
    }

    @Test
    void validationCatchesWrongOrder() {
        assertEquals(List.of(), classic.validate());
        Timeline wrong = new Timeline(Map.of(TimelineEvent.PVP_OFF, 700, TimelineEvent.PVP_ON, 200), List.of(), List.of());
        assertFalse(wrong.validate().isEmpty());
    }

    @Test
    void disabledEventIsSkipped() {
        Timeline noRefill = new Timeline(Map.of(TimelineEvent.PVP_OFF, 10, TimelineEvent.END, 20), List.of(5), List.of(TimelineEvent.PVP_OFF));
        assertTrue(noRefill.secondOf(TimelineEvent.REFILL).isEmpty());
        assertEquals(List.of(new Timeline.Trigger(TimelineEvent.END)), noRefill.due(20));
    }
}
