package br.com.laboon.battleroyale.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Properties;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * Copia as texturas (jar: {@code resourcepack/**}, listadas em {@code resourcepack/files.txt}) para
 * {@code plugins/BattleRoyale/resources/resourcepack}, a pasta que o Laboon varre para montar o resource pack: os PNGs
 * de {@code gui/} viram sprites do CustomGUI. Mesmo esquema do CTF: uma versão nova do plugin atualiza os PNGs que o
 * dono do servidor não editou (o hash do que foi copiado fica em {@code .br-assets}); PNGs editados são mantidos.
 * Precisa rodar no onEnable, antes do ServerLoadEvent (quando o Laboon exporta o pack).
 */
public final class ResourcePackBootstrap {

    public static final String INDEX = "resourcepack/files.txt";
    static final String MANIFEST = ".br-assets";

    /** Resultado da cópia. */
    public record Result(int copied, int updated, int keptEdited, int missing, int removed) {
        public Result(int copied, int updated, int keptEdited, int missing) {
            this(copied, updated, keptEdited, missing, 0);
        }

        public int total() { return copied + updated; }
    }

    private final Function<String, InputStream> resources;
    private final Path root;
    private final Logger logger;

    /**
     * @param resources leitor de arquivos do jar ({@code JavaPlugin::getResource})
     * @param dataFolder pasta de dados do plugin
     */
    public ResourcePackBootstrap(Function<String, InputStream> resources, Path dataFolder, Logger logger) {
        this.resources = resources;
        this.root = dataFolder.resolve("resources");
        this.logger = logger;
    }

    /** Pasta que o Laboon lê ({@code plugins/BattleRoyale/resources/resourcepack}). */
    public Path directory() {
        return root.resolve("resourcepack");
    }

    public Result copyDefaults() {
        int copied = 0;
        int updated = 0;
        int kept = 0;
        int missing = 0;
        int removed = 0;
        java.util.Set<String> listed = new java.util.HashSet<>();
        Properties manifest = new Properties();
        Path manifestFile = directory().resolve(MANIFEST);
        try {
            if (Files.isRegularFile(manifestFile)) {
                try (InputStream in = Files.newInputStream(manifestFile)) {
                    manifest.load(in);
                }
            }
        } catch (IOException e) {
            logger.warning("[ResourcePack] manifesto ilegível, recriando: " + e.getMessage());
        }
        try (InputStream index = resources.apply(INDEX)) {
            if (index == null) {
                logger.severe("[ResourcePack] índice ausente no jar: " + INDEX);
                return new Result(0, 0, 0, 1, 0);
            }
            for (String line : new String(index.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                String file = line.trim();
                if (file.isEmpty() || !file.startsWith("resourcepack/") || file.contains("..")) continue;
                Path target = root.resolve(file).normalize();
                if (!target.startsWith(root)) continue;
                listed.add(file);
                byte[] bundled;
                try (InputStream in = resources.apply(file)) {
                    if (in == null) {
                        logger.severe("[ResourcePack] arquivo não encontrado no jar: " + file);
                        missing++;
                        continue;
                    }
                    bundled = in.readAllBytes();
                }
                String bundledHash = sha1(bundled);
                if (Files.exists(target)) {
                    String current = sha1(Files.readAllBytes(target));
                    if (current.equals(bundledHash)) {
                        manifest.setProperty(file, bundledHash);
                        continue;
                    }
                    if (!current.equals(manifest.getProperty(file))) {
                        kept++; // editado pelo dono do servidor
                        continue;
                    }
                    updated++;
                } else {
                    copied++;
                }
                Files.createDirectories(target.getParent());
                Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
                Files.write(tmp, bundled);
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                manifest.setProperty(file, bundledHash);
            }
            // arquivos de versões antigas que saíram do jar: removidos se o dono do servidor não os editou
            for (String file : new java.util.ArrayList<>(manifest.stringPropertyNames())) {
                if (listed.contains(file)) continue;
                Path old = root.resolve(file).normalize();
                if (!old.startsWith(root)) continue;
                if (Files.isRegularFile(old) && sha1(Files.readAllBytes(old)).equals(manifest.getProperty(file))) {
                    Files.delete(old);
                    removed++;
                }
                manifest.remove(file);
            }
            Files.createDirectories(directory());
            try (var out = Files.newOutputStream(manifestFile)) {
                manifest.store(out, "Hashes das texturas copiadas pelo BattleRoyale (nao edite)");
            }
        } catch (IOException e) {
            logger.severe("[ResourcePack] falha ao copiar texturas: " + e);
        }
        if (kept > 0) logger.info("[ResourcePack] " + kept + " textura(s) editada(s) mantida(s) sem atualizar.");
        return new Result(copied, updated, kept, missing, removed);
    }

    static String sha1(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
