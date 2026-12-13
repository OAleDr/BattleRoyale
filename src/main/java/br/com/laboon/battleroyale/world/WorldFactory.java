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
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.ChunkGenerator;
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Cria o mundo de uma sala: centro fixo em (0,0) e mapa de {@code border-radius} blocos para cada lado. Testa algumas
 * sementes e fica com a primeira que tem o centro em terra e pouco oceano em volta (só consulta os biomas, sem gerar
 * chunks). Antes da partida gera apenas o centro e a arena do deathmatch e constrói a Cornucópia, as jaulas e a arena
 * ({@link MapBuilder}); o resto do mapa, com as ruínas ({@link RuinPopulator}), é gerado conforme os jogadores andam,
 * como nos mapas de HG antigos. No fim da partida o mundo é descarregado e a pasta apagada.
 */
public final class WorldFactory {

    /** Fração de água (oceano, rio, praia) aceita no mapa sem testar outra semente. */
    static final double GOOD_WATER = 0.30;

    private final Plugin plugin;
    private final Supplier<WorldSettings> settings;
    private final Supplier<Difficulty> difficulty;
    private boolean warnedGenerator;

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
            long started = System.currentTimeMillis();
            BiomeProvider probe = probe(roomId, s);
            if (probe != null) {
                // Gerador de outro plugin (Terra): o bioma depende só da semente, então as sementes são testadas em
                // segundo plano, sem criar mundos, e só o mundo escolhido é criado (cada teste leva segundos).
                Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                    SeedChoice choice = chooseSeed(probe, s);
                    onMain(() -> {
                        World world;
                        try {
                            world = createWorld(roomId, choice.seed(), s);
                        } catch (RuntimeException e) {
                            result.completeExceptionally(e);
                            return;
                        }
                        finish(world, choice.attempts(), choice.water(), s, started, players, teamSize, result);
                    });
                });
                return;
            }
            World world = null;
            double water = 1;
            int attempts = 0;
            try {
                for (int i = 0; i < s.seedAttempts(); i++) {
                    long seed = ThreadLocalRandom.current().nextLong();
                    World candidate = createWorld(roomId, seed, s);
                    attempts++;
                    double score = waterScore(candidate, s);
                    if (world == null || score < water) {
                        if (world != null) discard(world);
                        world = candidate;
                        water = score;
                    } else {
                        discard(candidate);
                    }
                    if (water <= GOOD_WATER) break;
                }
            } catch (RuntimeException e) {
                if (world != null) discard(world);
                result.completeExceptionally(e);
                return;
            }
            finish(world, attempts, water, s, started, players, teamSize, result);
        });
        return result;
    }

    record SeedChoice(long seed, int attempts, double water) {}

    /** Testa até {@code generator-seed-attempts} sementes só pelos biomas (pode rodar fora da thread principal). */
    static SeedChoice chooseSeed(BiomeProvider biomes, WorldSettings s) {
        long best = ThreadLocalRandom.current().nextLong();
        double water = 2;
        int attempts = 0;
        for (int i = 0; i < Math.max(1, s.generatorSeedAttempts()); i++) {
            long seed = i == 0 ? best : ThreadLocalRandom.current().nextLong();
            double score = waterScore(biomes, seedInfo(seed), s);
            attempts++;
            if (score < water) {
                best = seed;
                water = score;
            }
            if (water <= GOOD_WATER) break;
        }
        return new SeedChoice(best, attempts, Math.min(1, water));
    }

    /**
     * Biomas do gerador de outro plugin sem criar mundo, ou null se ele não der um gerador de biomas próprio (aí as
     * sementes são testadas criando o mundo, como no gerador do Battle Royale).
     */
    private BiomeProvider probe(String roomId, WorldSettings s) {
        ChunkGenerator generator = external(s.prefix() + roomId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_") + "_teste", s);
        if (generator == null) return null;
        try {
            return generator.getDefaultBiomeProvider(seedInfo(0));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Só a semente (e o básico) de um mundo que ainda não existe: é o que o gerador de biomas do Terra lê. */
    static org.bukkit.generator.WorldInfo seedInfo(long seed) {
        java.util.UUID id = new java.util.UUID(seed, 0x42524D4150L);
        return (org.bukkit.generator.WorldInfo) java.lang.reflect.Proxy.newProxyInstance(
                WorldFactory.class.getClassLoader(), new Class<?>[]{org.bukkit.generator.WorldInfo.class}, (proxy, method, args) ->
                        switch (method.getName()) {
                            case "getSeed" -> seed;
                            case "getName" -> "br_semente_" + Long.toHexString(seed);
                            case "getUID" -> id;
                            case "getEnvironment" -> World.Environment.NORMAL;
                            case "getMinHeight" -> -64;
                            case "getMaxHeight" -> 320;
                            case "hashCode" -> Long.hashCode(seed);
                            case "equals" -> proxy == args[0];
                            case "toString" -> "WorldInfo(semente " + seed + ")";
                            default -> throw new UnsupportedOperationException(method.getName());
                        });
    }

    private void finish(World chosen, int attempts, double water, WorldSettings s, long started, int players, int teamSize,
                        CompletableFuture<BrMap> result) {
        long seed = chosen.getSeed();
        prepare(chosen);
        pregenerate(chosen, s).whenComplete((ok, error) -> onMain(() -> {
            if (error != null) {
                discard(chosen);
                result.completeExceptionally(error);
                return;
            }
            try {
                BrMap map = new MapBuilder(Blocks.of(chosen), s, seed).build(chosen.getName(), seed, 0, 0, players, teamSize);
                // construção feita: os chunks podem descarregar (são salvos na pasta da sala, apagada no fim)
                untick(chosen);
                plugin.getLogger().info("[Mundo] " + chosen.getName() + " pronto em " + (System.currentTimeMillis() - started)
                        + " ms (semente " + seed + ", " + attempts + " semente(s) testada(s), "
                        + Math.round(water * 100) + "% de água, mapa de " + 2 * s.borderRadius() + "x" + 2 * s.borderRadius()
                        + " com centro em 0,0, " + map.middleChests().size() + " baús na Cornucópia)");
                result.complete(map);
            } catch (RuntimeException e) {
                discard(chosen);
                result.completeExceptionally(e);
            }
        }));
    }

    private World createWorld(String roomId, long seed, WorldSettings s) {
        String name = s.prefix() + roomId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_") + "_"
                + Long.toHexString(seed & 0xFFFFL);
        List<BlockPopulator> extra = populators(s);
        ChunkGenerator external = external(name, s);
        WorldCreator creator = new WorldCreator(name).seed(seed).environment(World.Environment.NORMAL)
                .generateStructures(false).generator(external != null ? external : new BrChunkGenerator(extra));
        World world = creator.createWorld();
        if (world == null) throw new IllegalStateException("O servidor não criou o mundo " + name);
        if (external != null) {
            try {
                world.getPopulators().addAll(extra); // minérios extras e ruínas também no gerador do outro plugin
            } catch (RuntimeException | LinkageError e) {
                plugin.getLogger().log(Level.WARNING, "[Mundo] não foi possível juntar as ruínas ao gerador " + s.generator(), e);
            }
        }
        return world;
    }

    private List<BlockPopulator> populators(WorldSettings s) {
        List<BlockPopulator> list = new ArrayList<>();
        if (s.ores().enabled()) list.add(new OrePopulator(s.ores()));
        list.add(new RuinPopulator(s.borderRadius(), s.ruinKeepOut(), s.surfaceRuins(), s.caveRuins(), LazyChests.INSTANCE));
        return list;
    }

    /** Gerador de outro plugin ({@code world.generator}), ou null para usar o próprio. */
    private ChunkGenerator external(String world, WorldSettings s) {
        if (s.generator().isEmpty()) return null;
        ChunkGenerator generator;
        try {
            generator = WorldCreator.getGeneratorForName(world, s.generator(), Bukkit.getConsoleSender());
        } catch (RuntimeException | LinkageError e) {
            generator = null;
        }
        if (generator == null && !warnedGenerator) {
            warnedGenerator = true;
            plugin.getLogger().warning("[Mundo] gerador \"" + s.generator() + "\" indisponível (plugin instalado?); usando o "
                    + "gerador próprio do Battle Royale");
        }
        return generator;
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
     * Fração de água do mapa: uma grade de pontos em volta do centro que caem em oceano, rio ou praia (picos altos
     * contam meio). O centro pesa mais e, se for água, a semente é a pior possível. Só consulta o gerador de biomas.
     */
    static double waterScore(World world, WorldSettings s) {
        BiomeProvider biomes;
        try {
            biomes = world.getBiomeProvider();
            if (biomes == null) biomes = world.vanillaBiomeProvider();
        } catch (RuntimeException | LinkageError e) {
            return 0; // servidor sem o gerador vanilla (testes): qualquer semente serve
        }
        return waterScore(biomes, world, s);
    }

    static double waterScore(BiomeProvider biomes, org.bukkit.generator.WorldInfo world, WorldSettings s) {
        try {
            if (weight(biomes.getBiome(world, 0, 64, 0)) >= 1) return 1;
            int reach = s.borderRadius(), step = Math.max(16, reach / 8);
            double score = 0;
            int samples = 0;
            for (int dx = -reach; dx <= reach; dx += step) {
                for (int dz = -reach; dz <= reach; dz += step) {
                    if ((long) dx * dx + (long) dz * dz > (long) reach * reach) continue; // a borda é redonda
                    score += weight(biomes.getBiome(world, dx, 64, dz));
                    samples++;
                }
            }
            double near = 0;
            for (int[] d : new int[][]{{48, 0}, {-48, 0}, {0, 48}, {0, -48}}) near += weight(biomes.getBiome(world, d[0], 64, d[1]));
            return Math.min(1, score / Math.max(1, samples) + near / 8);
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    static double weight(Biome biome) {
        String key = biome.getKey().getKey();
        if (key.contains("ocean") || key.contains("river") || key.contains("beach") || key.equals("mushroom_fields")) return 1;
        if (key.endsWith("_peaks") || key.equals("swamp") || key.equals("mangrove_swamp")) return 0.5;
        return 0;
    }

    /**
     * Gera, antes da partida, só o centro (Cornucópia, jaulas e arredores) e a arena do deathmatch. Os chunks ficam
     * presos por tickets até a construção terminar; o resto do mapa é gerado durante o jogo.
     */
    private CompletableFuture<Void> pregenerate(World world, WorldSettings s) {
        List<int[]> chunks = new ArrayList<>();
        int radius = MapBuilder.centerChunkRadius(s);
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) chunks.add(new int[]{x, z});
        int ax = (s.borderRadius() + s.deathmatchDistance()) >> 4;
        int ar = s.deathmatchRadius() / 16 + 2;
        for (int x = -ar; x <= ar; x++) for (int z = -ar; z <= ar; z++) chunks.add(new int[]{ax + x, z});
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
        LazyChests.INSTANCE.forget(name);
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
