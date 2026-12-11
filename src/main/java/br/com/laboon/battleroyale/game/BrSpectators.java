package br.com.laboon.battleroyale.game;

import br.com.laboon.bukkit.game.spectator.SpectatorHost;
import br.com.laboon.bukkit.game.spectator.SpectatorKit;
import br.com.laboon.game.Game;
import br.com.laboon.battleroyale.room.BrRooms;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Espectador do SkyWars ({@link SpectatorKit}): quem morre de vez ou termina a partida assiste voando, segue os
 * vivos, escolhe o próximo mapa (ou o aleatório) e volta ao lobby pela barra. Sem o kit instalado (testes) cai no
 * modo SPECTATOR do Minecraft, como antes.
 */
public final class BrSpectators {

    private static SpectatorKit kit;
    private static BrRooms rooms;

    private BrSpectators() {
    }

    public static void install(Plugin plugin, BrRooms swRooms) {
        kit = SpectatorKit.install(plugin);
        rooms = swRooms;
    }

    /** Vira espectador da partida (com os itens); sem o kit, modo SPECTATOR. */
    static void enter(Player player, BrGame game) {
        if (kit == null || rooms == null) {
            player.setGameMode(GameMode.SPECTATOR);
            return;
        }
        kit.enter(player, new Host(game));
    }

    public static void leave(Player player) {
        if (kit != null) kit.leave(player);
    }

    /** Com o kit, a barra explica os itens; sem ele vale a mensagem antiga ("/br sair"). */
    static boolean hasKit() {
        return kit != null && rooms != null;
    }

    public static boolean isSpectator(Player player) {
        return kit != null && kit.isSpectator(player);
    }

    private record Host(BrGame game) implements SpectatorHost {

        @Override
        public String gameName() {
            return "Battle Royale " + game.mode().displayName();
        }

        @Override
        public Material gameIcon() {
            return Material.GOLDEN_SWORD;
        }

        @Override
        public List<Player> targets(Player viewer) {
            return game.alivePlayers();
        }

        @Override
        public List<MapOption> maps(Player viewer) {
            // mapas gerados na hora: uma opção só ("Aleatório"), com quantos jogam e quantas salas aceitam entrada
            int players = 0;
            int open = 0;
            for (Game g : rooms.rooms().rooms()) {
                Optional<BrGame> sg = rooms.attach(g);
                if (sg.isEmpty() || !sg.get().mode().id().equals(game.mode().id())) continue;
                players += sg.get().participants().size();
                if (sg.get().phase().allowsJoin()) open++;
            }
            List<MapOption> out = new ArrayList<>();
            out.add(new MapOption("aleatorio", "Aleatório", Material.GRASS_BLOCK, players, open));
            return out;
        }

        @Override
        public String currentMap(Player viewer) {
            return game.map().name();
        }

        @Override
        public void playAgain(Player player, String mapId) {
            UUID id = player.getUniqueId();
            String modeId = game.mode().id();
            game.leave(id, false); // devolve o corpo e tira do espectador
            leave(player);
            Bukkit.getScheduler().runTask(rooms.plugin(), () -> {
                Player online = Bukkit.getPlayer(id);
                if (online == null) return;
                rooms.join(online, modeId, null).whenComplete((outcome, error) -> {
                    if (error == null && outcome != null && outcome.success()) return;
                    Player p = Bukkit.getPlayer(id);
                    if (p != null) {
                        p.sendMessage(br.com.laboon.battleroyale.util.Text.parse("<red>Nenhuma partida disponível agora. Tente de novo em instantes."));
                    }
                });
            });
        }

        @Override
        public void toLobby(Player player) {
            game.leave(player.getUniqueId(), true);
            leave(player);
        }

        @Override
        public Location respawn(Player player) {
            return game.spectatorLocation();
        }
    }
}
