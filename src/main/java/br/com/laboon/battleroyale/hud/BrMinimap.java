package br.com.laboon.battleroyale.hud;

import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.bukkit.api.minimap.MinimapOptions;
import br.com.laboon.bukkit.api.minimap.MinimapService;
import br.com.laboon.bukkit.api.minimap.MinimapSource;
import br.com.laboon.game.player.PlayerState;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;

/**
 * Minimapa redondo do Laboon (canto superior direito, acima do placar) durante a partida: terreno, zona da borda
 * (azul parada, vermelha fechando), círculo claro da próxima zona e a dupla em azul. É a única classe que toca a
 * API do minimapa, então sem o Laboon (ou com um Laboon antigo) o jogo segue sem minimapa.
 */
public final class BrMinimap {

    private static BrMinimap instance;

    private final MinimapService service;
    private final MinimapOptions options;

    private BrMinimap(MinimapService service, MinimapOptions options) {
        this.service = service;
        this.options = options;
    }

    /** Liga o minimapa se o Laboon oferecer o serviço e a config ({@code minimap.enabled}) permitir. */
    public static void install(Plugin plugin) {
        instance = null;
        ConfigurationSection c = plugin.getConfig().getConfigurationSection("minimap");
        if (c != null && !c.getBoolean("enabled", true)) return;
        try {
            MinimapService service = Bukkit.getServicesManager().load(MinimapService.class);
            if (service == null) {
                plugin.getLogger().info("Minimapa desligado: o Laboon não oferece o serviço de minimapa.");
                return;
            }
            MinimapOptions options = c == null ? MinimapOptions.DEFAULT : new MinimapOptions(
                    c.getInt("blocks-per-pixel", MinimapOptions.DEFAULT.blocksPerPixel()),
                    c.getInt("radius", MinimapOptions.DEFAULT.radius()),
                    c.getInt("size-percent", MinimapOptions.DEFAULT.sizePercent()));
            instance = new BrMinimap(service, options);
        } catch (LinkageError | RuntimeException e) {
            plugin.getLogger().log(Level.INFO, "Minimapa desligado: versão do Laboon sem minimapa (" + e + ")");
        }
    }

    public static Optional<BrMinimap> get() {
        return Optional.ofNullable(instance);
    }

    public static void uninstall() {
        instance = null;
    }

    /** Mostra (ou atualiza) o minimapa do jogador para esta sala. */
    public void show(Player player, BrGame game) {
        if (player == null || !player.isOnline()) return;
        service.show(player, options, new Source(game));
    }

    /** Depois de mover o veículo em que o jogador está montado (glider): as molduras voltam para o jogador. */
    public void remount(Player player) {
        try {
            service.remount(player);
        } catch (LinkageError e) {
            // Laboon antigo, sem remount: o minimapa volta quando o glider pousa
        }
    }

    public void hide(Player player) {
        if (player != null) service.hide(player);
    }

    /** Zona = borda circular da sala; marcadores = parceiros de dupla vivos. */
    private record Source(BrGame game) implements MinimapSource {

        @Override
        public Zone zone(Player viewer) {
            if (game.disposed() || !game.border().active()) return null;
            return new Zone(game.border().centerX(), game.border().centerZ(), game.border().radius(),
                    game.border().shrinking(), nextRadius());
        }

        /**
         * Até onde a zona vai fechar: o fim da etapa enquanto fecha ou está parada entre etapas; antes da fase da
         * borda, o fim da primeira etapa.
         */
        private double nextRadius() {
            if (game.border().shrinking() || game.border().paused()) return game.border().targetRadius();
            return switch (game.phase()) {
                case BLOODBATH, MINING, BATTLE -> game.mode().border().firstStageRadius(game.border().radius());
                default -> 0;
            };
        }

        @Override
        public List<Marker> markers(Player viewer) {
            if (!game.match().isTeamGame()) return List.of();
            List<Marker> out = new ArrayList<>(2);
            for (var p : game.participants()) {
                if (p.id().equals(viewer.getUniqueId()) || p.laboon().getState() != PlayerState.PLAYING) continue;
                if (!game.sameTeam(viewer.getUniqueId(), p.id())) continue;
                Player mate = Bukkit.getPlayer(p.id());
                if (mate == null || mate.getWorld() != viewer.getWorld()) continue;
                out.add(new Marker(mate.getX(), mate.getZ(), Type.TEAMMATE));
                if (out.size() == 4) break;
            }
            return out;
        }
    }
}
