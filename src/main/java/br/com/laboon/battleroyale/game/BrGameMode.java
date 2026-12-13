package br.com.laboon.battleroyale.game;

import br.com.laboon.game.GameSettings;
import br.com.laboon.game.GameType;
import br.com.laboon.game.match.Match;
import br.com.laboon.game.match.MatchResult;
import br.com.laboon.game.mode.EliminationMode;
import br.com.laboon.game.rules.GameRule;
import br.com.laboon.game.rules.RuleSet;
import br.com.laboon.battleroyale.map.BrMap;
import br.com.laboon.battleroyale.mode.BrMode;

/**
 * Modo do Laboon-Game para o SkyWars: último sobrevivente vence ({@link EliminationMode}, com times no doubles).
 * Sem respawn, sem fogo amigo, espectadores ligados. O fim por tempo é decidido pelo {@link BrGame} (critérios
 * de desempate), não pelo limite de tempo do Laboon.
 */
public final class BrGameMode extends EliminationMode {

    private java.util.function.Predicate<Match> decides = m -> true;

    public BrGameMode(GameSettings settings, boolean rejoin) {
        super(GameType.BATTLE_ROYALE, settings);
        rules(() -> {
            RuleSet r = RuleSet.preset(GameType.BATTLE_ROYALE);
            r.disable(GameRule.FRIENDLY_FIRE, GameRule.KEEP_INVENTORY, GameRule.MOB_SPAWNING);
            r.enable(GameRule.ALLOW_SPECTATING, GameRule.PVP, GameRule.BLOCK_BREAK, GameRule.BLOCK_PLACE);
            r.set(GameRule.ALLOW_REJOIN, rejoin);
            return r;
        });
    }

    /** Só declara vencedor quando o {@link BrGame} permite (nunca nas jaulas nem no banho de sangue). */
    public BrGameMode decideWhen(java.util.function.Predicate<Match> predicate) {
        this.decides = java.util.Objects.requireNonNull(predicate);
        return this;
    }

    @Override
    public java.util.Optional<MatchResult> checkWinner(Match match) {
        if (!decides.test(match)) return java.util.Optional.empty();
        return super.checkWinner(match);
    }

    /**
     * Configuração da partida para o modo no mapa: a capacidade é limitada pelas ilhas do mapa (uma ilha por
     * jogador no solo, uma por dupla no doubles).
     *
     * @param map {@code null} = configuração de referência (sem mapa)
     */
    public static GameSettings settings(BrMode mode, BrMap map, int rejoinSeconds, int killCreditSeconds) {
        int islands = map == null ? mode.islands() : Math.min(map.islands().size(), mode.islands());
        int max = Math.max(1, Math.min(mode.maxPlayers(), islands * mode.teamSize()));
        int min = Math.max(1, Math.min(mode.minPlayers(), max));
        return GameSettings.builder()
                .minPlayers(min)
                .maxPlayers(max)
                .teamsEnabled(mode.teams())
                .teamSize(mode.teamSize())
                .teamCount(mode.teams() ? islands : 0)
                .lobbyCountdownSeconds(mode.countdown())
                .fullCountdownSeconds(Math.min(mode.fullCountdown(), mode.countdown()))
                .endingDelaySeconds(mode.endingSeconds())
                .timeLimitSeconds(0)
                .respawnDelaySeconds(0)
                .rejoinTimeoutSeconds(rejoinSeconds)
                .damageWindowSeconds(Math.max(1, killCreditSeconds))
                .autoStart(true)
                .build();
    }
}
