package br.com.laboon.battleroyale.room;

import br.com.laboon.core.messaging.Channels;
import br.com.laboon.core.messaging.PlayerActionMessage;
import br.com.laboon.core.messaging.PlayerActionSerializer;
import br.com.laboon.core.server.ServerInfo;
import br.com.laboon.core.server.ServerRegistry;
import br.com.laboon.core.server.ServerRole;
import br.com.laboon.core.server.room.RoomServices;
import br.com.laboon.battleroyale.config.Messages;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * "Voltar ao lobby" pelo proxy do Laboon (mesmo caminho do CTF e do Laboon-BW: {@code PlayerActionMessage.connect}).
 * {@code lobby.server: auto} escolhe o lobby com menos jogadores. Sem rede, o jogador só sai da sala.
 */
public final class LobbyService {

    private final Plugin plugin;
    private final Supplier<String> server;
    private final Supplier<Messages> messages;
    private final RoomServices network;

    public LobbyService(Plugin plugin, Supplier<String> server, Supplier<Messages> messages, RoomServices network) {
        this.plugin = plugin;
        this.server = server;
        this.messages = messages;
        this.network = network;
    }

    public void sendToLobby(Player player) {
        String target = server.get();
        if (network == null || target == null || target.isBlank() || !plugin.isEnabled()) return;
        if (!target.equalsIgnoreCase("auto")) {
            connect(player, target);
            return;
        }
        UUID id = player.getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Optional<String> lobby;
            try {
                lobby = new ServerRegistry(network.redis()).findByRole(ServerRole.LOBBY).stream()
                        .filter(ServerInfo::isAvailable).min(Comparator.comparingInt(ServerInfo::getPlayers)).map(ServerInfo::getName);
            } catch (RuntimeException | LinkageError e) {
                lobby = Optional.empty();
            }
            Optional<String> found = lobby;
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player online = Bukkit.getPlayer(id);
                if (online != null) found.ifPresent(name -> connect(online, name));
            });
        });
    }

    private void connect(Player player, String target) {
        try {
            network.messageBus().publish(Channels.PLAYER_ACTION,
                    PlayerActionSerializer.serialize(PlayerActionMessage.connect(player.getUniqueId(), target)));
            messages.get().send(player, "lobby.connecting", "server", target);
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().warning("Não foi possível levar " + player.getName() + " ao lobby " + target + ": " + e);
        }
    }

    public boolean networked() {
        return network != null;
    }
}
