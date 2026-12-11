package br.com.laboon.battleroyale.listener;

import br.com.laboon.battleroyale.game.BrGame;
import br.com.laboon.battleroyale.game.BrGameManager;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;

import java.util.List;
import java.util.Optional;

/**
 * Blocos: só com as jaulas abertas e nunca nas jaulas nem na estrutura da arena do deathmatch (lá só sai o que os
 * jogadores colocaram). Explosões seguem as mesmas regras e não destroem os baús do mapa. Cada sala tem um mundo
 * gerado só para ela e apagado no fim — o "reset" é o mundo novo da próxima sala.
 */
public final class BlockListener implements Listener {

    private final Guard guard;
    private final BrGameManager games;

    public BlockListener(Guard guard, BrGameManager games) {
        this.guard = guard;
        this.games = games;
    }

    /** Cavar ou tapar um bloco junto da borda muda o que dá para ver da parede: ela se redesenha ali. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreakDone(BlockBreakEvent event) {
        Block b = event.getBlock();
        guard.game(event.getPlayer()).ifPresent(g -> g.border().blockChanged(b.getWorld(), b.getX(), b.getZ()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlaceDone(BlockPlaceEvent event) {
        Block b = event.getBlockPlaced();
        guard.game(event.getPlayer()).ifPresent(g -> g.border().blockChanged(b.getWorld(), b.getX(), b.getZ()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player p = event.getPlayer();
        guard.game(p).ifPresent(g -> {
            if (!allowed(g, p, event.getBlock())) event.setCancelled(true);
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Player p = event.getPlayer();
        Optional<BrGame> game = guard.game(p);
        if (game.isEmpty()) return;
        BrGame g = game.get();
        if (!allowed(g, p, event.getBlockPlaced())) {
            event.setCancelled(true);
            return;
        }
        g.markPlaced(event.getBlockPlaced());
    }

    /** Baldes também colocam blocos (água e lava) — contam como colocados pelo jogador. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent event) {
        Player p = event.getPlayer();
        guard.game(p).ifPresent(g -> {
            if (!allowed(g, p, event.getBlock())) event.setCancelled(true);
            else g.markPlaced(event.getBlock());
        });
    }

    private boolean allowed(BrGame g, Player p, Block block) {
        if (!guard.playing(g, p) || g.cages().isCageBlock(block) || g.protectedBlock(block)) return false;
        return inside(g, block);
    }

    private static boolean inside(BrGame g, Block block) {
        return g.laboon().getArena().getBounds().map(b -> b.contains(block.getX() + 0.5, block.getY(), block.getZ() + 0.5)).orElse(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        roomOf(event.getLocation().getWorld().getName()).ifPresent(g -> filter(g, event.blockList()));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        roomOf(event.getBlock().getWorld().getName()).ifPresent(g -> filter(g, event.blockList()));
    }

    private void filter(BrGame g, List<Block> blocks) {
        blocks.removeIf(b -> !inside(g, b) || g.cages().isCageBlock(b) || g.protectedBlock(b)
                || g.chests().map(c -> c.isMapChest(b)).orElse(false));
    }

    private Optional<BrGame> roomOf(String world) {
        return games.byWorld(world);
    }
}
