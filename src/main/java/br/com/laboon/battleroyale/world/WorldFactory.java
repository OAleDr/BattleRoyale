package br.com.laboon.battleroyale.world;

import br.com.laboon.battleroyale.map.BrMap;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Cria o mundo de uma sala: semente aleatória, terreno vanilla ({@link BrChunkGenerator}), centro escolhido longe
 * de oceano e rio, área jogável gerada antes (fora da thread principal) e, por fim, a Cornucópia, as jaulas, as
 * ruínas e a arena ({@link MapBuilder}). No fim da partida o mundo é descarregado e a pasta apagada.
 */
public final class WorldFactory {

    private final Plugin plugin;
    private final Supplier<WorldSettings> settings;
    private final Supplier<Difficulty> difficulty;

    public WorldFactory(Plugin plugin, Supplier<WorldSettings> settings, Supplier<Difficulty> difficulty) {
        this.plugin = plugin;
        this.settings = settings;
        this.difficulty = difficulty;
    }

    /**
     * Mundo novo pronto para a partida. Completa na thread principal.
     *
     * @param players  jaulas a montar
     * @param teamSize 1 (solo) ou 2 (duplas)
     */
    public CompletableFuture<BrMap> create(String roomId, int players, int teamSize) {
        CompletableFuture<BrMap> result = new CompletableFuture<>();
        onMain(() -> {
            WorldSettings s = settings.get();
            long seed = ThreadLocalRandom.current().nextLong();
            String name = s.prefix() + roomId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_") + "_"
                    + Long.toHexString(seed & 0xFFFFL);
            World world;
            try {
                world = new WorldCreator(name).seed(seed).environment(World.Environment.NORMAL)
                        .generator(new BrChunkGenerator(s.ores())).generateStructures(false)
                        .createWorld();
            } catch (RuntimeException e) {
                result.completeExceptionally(e);
                return;
            }
            if (world == null) {
                result.completeExceptionally(new IllegalStateException("O servidor não criou o mundo " + name));
                return;
            }
            prepare(world);
            int[] center = findCenter(world, s, new Random(seed));
            long started = System.currentTimeMillis();
            pregenerate(world, center, s).whenComplete((ok, error) -> onMain(() -> {
                if (error != null) {
                    discard(world);
                    result.completeExceptionally(error);
                    return;
                }
                try {
                    BrMap map = new MapBuilder(Blocks.of(world), s, seed).build(world.getName(), seed, center[0], center[1],
                            players, teamSize);
                    // construção feita: os chunks podem descarregar (são salvos na pasta da sala, apagada no fim)
                    untick(world);
                    plugin.getLogger().info("[Mundo] " + name + " pronto em " + (System.currentTimeMillis() - started)
                            + " ms (semente " + seed + ", centro " + center[0] + "," + center[1] + ", "
                            + map.middleChests().size() + " baús na Cornucópia, " + map.fieldChests().size() + " pelo mapa)");
                    result.complete(map);
                } catch (RuntimeException e) {
                    discard(world);
                    result.completeExceptionally(e);
                }
            }));
        });
        return result;
    }

    private void prepare(World world) {
        world.setDifficulty(difficulty.get());
        world.setPVP(true);
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);
        world.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        world.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        world.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.SPECTATORS_GENERATE_CHUNKS, false);
        world.setGameRule(GameRules.KEEP_INVENTORY, false);
        world.setStorm(false);
        world.setThundering(false);
        br.com.laboon.bukkit.world.AlwaysDay.apply(world);
    }

    /**
     * Centro com menos água: testa vários lugares e conta, numa grade em volta de cada um, quantos pontos caem em
     * oceano, rio ou praia (picos altos contam meio). Só consulta o gerador de biomas, sem gerar chunk nenhum.
     */
    static int[] findCenter(World world, WorldSettings s, Random random) {
        BiomeProvider biomes;
        try {
            biomes = world.vanillaBiomeProvider();
        } catch (RuntimeException | LinkageError e) {
            return new int[]{0, 0}; // servidor sem o gerador vanilla (testes): centro na origem
        }
        int[] best = {0, 0};
        double bestScore = Double.MAX_VALUE;
        int reach = s.borderRadius();
        for (int i = 0; i < s.centerSearch(); i++) {
            int x = i == 0 ? 0 : random.nextInt(8001) - 4000, z = i == 0 ? 0 : random.nextInt(8001) - 4000;
            double score = 0;
            int samples = 0;
            for (int dx = -reach; dx <= reach; dx += reach / 5) {
                for (int dz = -reach; dz <= reach; dz += reach / 5) {
                    score += weight(biomes.getBiome(world, x + dx, 64, z + dz));
                    samples++;
                }
            }
            // o centro pesa mais: a Cornucópia nunca fica num lago
            score = score / samples + 2 * weight(biomes.getBiome(world, x, 64, z));
            if (score < bestScore) {
                bestScore = score;
                best = new int[]{x, z};
            }
            if (score <= 0.03) break;
        }
        return best;
    }

    static double weight(Biome biome) {
        String key = biome.getKey().getKey();
        if (key.contains("ocean") || key.contains("river") || key.contains("beach") || key.equals("mushroom_fields")) return 1;
        if (key.endsWith("_peaks") || key.equals("swamp") || key.equals("mangrove_swamp")) return 0.5;
        return 0;
    }

    /**
     * Gera os chunks da área jogável e da arena do deathmatch antes da partida (ninguém espera chunk gerando no meio
     * da luta). Ficam presos por tickets só até a construção da Cornucópia, das ruínas e da arena terminar.
     */
    private CompletableFuture<Void> pregenerate(World world, int[] center, WorldSettings s) {
        List<int[]> chunks = new ArrayList<>();
        int radius = MapBuilder.playChunkRadius(s);
        int ccx = center[0] >> 4, ccz = center[1] >> 4;
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) chunks.add(new int[]{ccx + x, ccz + z});
        int ax = (center[0] + s.borderRadius() + s.deathmatchDistance()) >> 4;
        int ar = s.deathmatchRadius() / 16 + 2;
        for (int x = -ar; x <= ar; x++) for (int z = -ar; z <= ar; z++) chunks.add(new int[]{ax + x, ccz + z});
        CompletableFuture<Void> done = new CompletableFuture<>();
        AtomicInteger left = new AtomicInteger(chunks.size());
        for (int[] c : chunks) {
            Consumer<Chunk> loaded = chunk -> {
                if (chunk != null) ticket(world, c[0], c[1]);
                if (left.decrementAndGet() == 0) done.complete(null);
            };
            try {
                world.getChunkAtAsync(c[0], c[1], true, false, loaded);
            } catch (RuntimeException e) { // servidor sem carga assíncrona (ex.: testes)
                loaded.accept(world.getChunkAt(c[0], c[1]));
            }
        }
        return done;
    }

    /** Fim da sala: tira os tickets, descarrega sem salvar e apaga a pasta. */
    public void discard(World world) {
        if (world == null) return;
        String name = world.getName();
        File folder;
        try {
            folder = world.getWorldFolder();
        } catch (RuntimeException e) {
            folder = null;
        }
        try {
            untick(world);
            World fallback = Bukkit.getWorlds().stream().filter(w -> !w.equals(world)).findFirst().orElse(null);
            if (fallback != null) world.getPlayers().forEach(p -> p.teleport(fallback.getSpawnLocation()));
            if (!Bukkit.unloadWorld(world, false)) {
                plugin.getLogger().warning("[Mundo] " + name + " não descarregou; a pasta fica para a limpeza do próximo início");
                return;
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "[Mundo] falha ao descarregar " + name, e);
            return;
        }
        if (folder == null) return;
        Path path = folder.toPath();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> delete(path));
    }

    /** Apaga mundos que sobraram (servidor caiu no meio de uma partida). */
    public int cleanup() {
        String prefix = settings.get().prefix();
        File[] dirs;
        try {
            dirs = Bukkit.getWorldContainer().listFiles(f -> f.isDirectory() && f.getName().startsWith(prefix));
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "[Mundo] pasta de mundos indisponível; limpeza pulada", e);
            return 0;
        }
        if (dirs == null) return 0;
        int removed = 0;
        for (File dir : dirs) {
            if (Bukkit.getWorld(dir.getName()) != null) continue;
            if (delete(dir.toPath())) removed++;
        }
        return removed;
    }

    private boolean delete(Path dir) {
        try {
            if (!Files.exists(dir)) return true;
            Files.walkFileTree(dir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    Files.deleteIfExists(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException {
                    Files.deleteIfExists(d);
                    return FileVisitResult.CONTINUE;
                }
            });
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "[Mundo] não foi possível apagar " + dir, e);
            return false;
        }
    }

    /** Prende o chunk carregado até a construção terminar (servidores sem tickets, como os testes, seguem sem). */
    private void ticket(World world, int x, int z) {
        try {
            world.addPluginChunkTicket(x, z, plugin);
        } catch (RuntimeException ignored) {
            // sem suporte a tickets
        }
    }

    private void untick(World world) {
        try {
            world.removePluginChunkTickets(plugin);
        } catch (RuntimeException ignored) {
            // sem suporte a tickets
        }
    }

    private void onMain(Runnable task) {
        if (Bukkit.isPrimaryThread()) task.run();
        else Bukkit.getScheduler().runTask(plugin, task);
    }
}
