package org.example.core.resource;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.example.client.GamePaths;
import org.jetbrains.annotations.Nullable;

/**
 * Single entry point the game uses to read its content (textures, card/map data,
 * music, sound effects, sprites).
 *
 * <p>Every lookup checks two layers, in order:
 * <ol>
 *     <li>The folder the launcher installed ({@link GamePaths#getResourcesDirectory()}).</li>
 *     <li>The copy bundled inside the game jar (or {@code src/main/resources}
 *     when running from the IDE).</li>
 * </ol>
 * The installed folder is only used when the game is running from the jar the
 * launcher installed ({@link GamePaths#getGameJarPath()}), because that is the
 * only jar it is guaranteed to match. IDE runs and other copies of the jar use
 * only their bundled files.
 *
 * <p>Paths are always classpath-style: forward slashes, relative, e.g.
 * {@code "data/hero_of_the_draw/cards"}. A leading slash is ignored.
 */
public final class GameResources {
    private static final @Nullable Path INSTALLED_ROOT = findInstalledRoot();

    private GameResources() {
    }

    private static @Nullable Path findInstalledRoot() {
        Path root = GamePaths.getResourcesDirectory();

        if (!Files.isDirectory(root) || !isRunningInstalledJar()) {
            return null;
        }

        return root.toAbsolutePath().normalize();
    }

    private static boolean isRunningInstalledJar() {
        try {
            CodeSource source = GameResources.class.getProtectionDomain().getCodeSource();

            if (source == null) {
                return false;
            }

            Path running = Path.of(source.getLocation().toURI());
            Path installed = GamePaths.getGameJarPath();

            return Files.isRegularFile(running) && Files.exists(installed) && Files.isSameFile(running, installed);
        } catch (IOException | URISyntaxException | RuntimeException e) {
            return false;
        }
    }

    /** The installed resources folder in use, or null if only bundled files are used. */
    public static @Nullable Path installedRoot() {
        return INSTALLED_ROOT;
    }

    /**
     * Opens a resource file, preferring the installed copy.
     *
     * @return the stream, or null if the file exists in neither layer.
     */
    public static @Nullable InputStream open(String path) throws IOException {
        String relative = normalize(path);

        if (INSTALLED_ROOT != null) {
            Path installed = INSTALLED_ROOT.resolve(relative);

            if (Files.isRegularFile(installed)) {
                return Files.newInputStream(installed);
            }
        }

        return GameResources.class.getClassLoader().getResourceAsStream(relative);
    }

    /** Reads a whole resource file, or returns null if it does not exist. */
    public static byte @Nullable [] readBytes(String path) throws IOException {
        try (InputStream input = open(path)) {
            return input == null ? null : input.readAllBytes();
        }
    }

    /** Files directly inside {@code directory} (not in sub-folders). See {@link #walk}. */
    public static SortedMap<String, Path> list(String directory) throws IOException {
        return collect(directory, 1);
    }

    /**
     * All files under {@code directory}, recursively, from both layers merged.
     * When both layers have the same file, the installed one wins.
     *
     * @return map from classpath-style path (e.g. {@code "assets/x/y.png"}) to a
     * readable {@link Path}. Hidden files (names starting with '.') are skipped.
     */
    public static SortedMap<String, Path> walk(String directory) throws IOException {
        return collect(directory, Integer.MAX_VALUE);
    }

    private static SortedMap<String, Path> collect(String directory, int maxDepth) throws IOException {
        String relative = normalize(directory);
        SortedMap<String, Path> files = new TreeMap<>();

        // Bundled first, so installed files overwrite them in the map.
        int slash = relative.indexOf('/');
        String topLevel = slash < 0 ? relative : relative.substring(0, slash);
        String rest = slash < 0 ? "" : relative.substring(slash + 1);
        Optional<Path> bundledTop = ClasspathResources.root(topLevel);

        if (bundledTop.isPresent()) {
            Path bundledDir = rest.isEmpty() ? bundledTop.get() : bundledTop.get().resolve(rest);
            addFiles(bundledDir, relative, maxDepth, files);
        }

        if (INSTALLED_ROOT != null) {
            addFiles(INSTALLED_ROOT.resolve(relative), relative, maxDepth, files);
        }

        return files;
    }

    private static void addFiles(Path dir, String prefix, int maxDepth, SortedMap<String, Path> out) throws IOException {
        if (!Files.isDirectory(dir)) {
            return;
        }

        try (Stream<Path> stream = Files.walk(dir, maxDepth)) {
            stream.filter(Files::isRegularFile)
                    .filter(file -> !file.getFileName().toString().startsWith("."))
                    .forEach(file -> {
                        String sub = dir.relativize(file).toString().replace('\\', '/');
                        out.put(prefix + "/" + sub, file);
                    });
        }
    }

    /** Converts to a relative forward-slash path and rejects attempts to escape the root. */
    static String normalize(String path) {
        String clean = path.replace('\\', '/');

        while (clean.startsWith("/")) {
            clean = clean.substring(1);
        }

        while (clean.endsWith("/")) {
            clean = clean.substring(0, clean.length() - 1);
        }

        for (String segment : clean.split("/")) {
            if (segment.equals("..")) {
                throw new IllegalArgumentException("Resource path may not contain '..': " + path);
            }
        }

        return clean;
    }
}
