package br.com.laboon.battleroyale.game;

import br.com.laboon.game.player.GamePlayer;
import br.com.laboon.game.player.SimpleGamePlayer;
import br.com.laboon.game.team.TeamColor;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Jogador numa sala: o {@link GamePlayer} do Laboon-Game (estado, time, estatísticas da partida) e o que é só do
 * Battle Royale (jaula, baús abertos, deathmatch, foto para restaurar).
 */
public final class BrParticipant {

    private final UUID id;
    private final String name;
    private final GamePlayer player;
    private final PlayerSnapshot snapshot;
    private int island = -1;
    private TeamColor team;
    private int chestsOpened;
    private boolean deathmatch;
    private int kills;
    private boolean died;
    private int survivedUntil = -1;
    private boolean recorded;
    private int respawns;
    private final java.util.Set<String> crafted = new java.util.HashSet<>();

    public BrParticipant(Player p, PlayerSnapshot snapshot) {
        this.id = p.getUniqueId();
        this.name = p.getName();
        this.player = new SimpleGamePlayer(id, name, p);
        this.snapshot = snapshot;
    }

    public UUID id() { return id; }
    public String name() { return name; }
    public GamePlayer laboon() { return player; }
    public PlayerSnapshot snapshot() { return snapshot; }
    public int island() { return island; }
    public void island(int v) { island = v; }
    public TeamColor team() { return team; }
    public void team(TeamColor v) { team = v; }
    public int chestsOpened() { return chestsOpened; }
    public void openedChest() { chestsOpened++; }
    /** Chegou vivo ao deathmatch. */
    public boolean deathmatch() { return deathmatch; }
    public void deathmatch(boolean v) { deathmatch = v; }
    public int kills() { return kills; }
    public void addKill() { kills++; }
    public boolean died() { return died; }
    public void died(int atSecond) { died = true; survivedUntil = atSecond; }
    public int survivedUntil() { return survivedUntil; }
    public boolean recorded() { return recorded; }
    public void recorded(boolean v) { recorded = v; }

    /** Vezes que renasceu de paraquedas no primeiro PvP. */
    public int respawns() { return respawns; }
    public void respawned() { respawns++; }
    /** Lendários que já fabricou nesta partida. */
    public boolean crafted(String legendary) { return crafted.contains(legendary); }
    public void craft(String legendary) { crafted.add(legendary); }

    public boolean alive() {
        return player.isAlive();
    }
}
