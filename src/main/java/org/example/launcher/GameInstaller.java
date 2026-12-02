package org.example.launcher;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.example.client.GamePaths;

/**
 * Installs a downloaded game jar into the player's data folder. The game reads
 * all of its content (assets, cards, music...) straight from that jar, so the jar
 * is the only thing installed.
 *
 * <p>Layout inside the data folder ({@link GamePaths#getDataDirectory()}). Everything
 * else there, such as {@code saves/} and {@code settings.properties}, is never touched.
 * <pre>
 * HeroOfTheDraw.jar        the game, as downloaded from GitHub
 * install-manifest.json    the installed version
 * launcher.lock            stops two launchers installing at the same time
 * </pre>
 *
 * <p>Earlier launchers also extracted the game's content into {@code resources/}.
 * Those files are listed in the old manifest and are removed on the next install
 * or uninstall; nothing else in that folder is touched.
 *
 * <p>Safety rules:
 * <ul>
 *     <li>The download must look like the game (contains the game's main class and every
 *     content folder), or nothing on disk is changed.</li>
 *     <li>The jar is moved into place with a rename, so it is never half-written.</li>
 *     <li>Only files listed in the manifest are ever deleted, and only inside the old
 *     {@code resources/} folder (checked through symlinks too).</li>
 * </ul>
 */
public final class GameInstaller {
    /** Jar folders that hold game content; used to recognise a real game jar. */
    static final List<String> CONTENT_FOLDERS = List.of("assets", "data", "music", "sound_effects", "sprites");

    /** Proves a downloaded jar really is the game. */
    static final String GAME_MAIN_CLASS_ENTRY = "org/example/client/Main.class";

    private final Path dataDir;
    private final Path gameJar;
    private final Path legacyResourcesDir;
    private final Path manifestPath;
    private final Path lockPath;

    public GameInstaller(Path dataDir, Path gameJar) {
        this.dataDir = dataDir.toAbsolutePath().normalize();
        this.gameJar = gameJar.toAbsolutePath().normalize();
        this.legacyResourcesDir = this.dataDir.resolve("resources");
        this.manifestPath = this.dataDir.resolve("install-manifest.json");
        this.lockPath = this.dataDir.resolve("launcher.lock");
    }

    /** Uses the real locations on this computer from {@link GamePaths}. */
    public static GameInstaller forThisComputer() {
        return new GameInstaller(GamePaths.getDataDirectory(), GamePaths.getGameJarPath());
    }

    public Path dataDirectory() {
        return this.dataDir;
    }

    public Path gameJar() {
        return this.gameJar;
    }

    /** @param removedOldFiles files left over from an older launcher's install that were removed. */
    public record InstallResult(String version, int removedOldFiles) {
    }

    public record UninstallResult(int removed, boolean hadInstall) {
    }

    /** True if the launcher has installed (or started installing) something here. */
    public boolean hasInstall() {
        return Files.isRegularFile(this.manifestPath);
    }

    /** The installed release tag, or empty if nothing is installed or the last install did not finish. */
    public Optional<String> installedVersion() throws IOException {
        if (!hasInstall() || !Files.isRegularFile(this.gameJar)) {
            return Optional.empty();
        }

        return Optional.ofNullable(InstallManifest.read(this.manifestPath).version());
    }

    /** A temp file in the data folder to download into (same disk, so it can be moved into place atomically). */
    public Path newDownloadFile() throws IOException {
        Files.createDirectories(this.dataDir);
        return Files.createTempFile(this.dataDir, ".download-", ".jar.tmp");
    }

    /**
     * Installs {@code downloadedJar} as {@code version}: checks it is the game, moves
     * it into place, then removes content an older launcher extracted.
     *
     * <p>The downloaded file is moved, not copied, so it no longer exists afterwards.
     */
    public InstallResult install(Path downloadedJar, String version, ProgressListener progress) throws IOException {
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("version is required");
        }

        Files.createDirectories(this.dataDir);

        try (FileChannel channel = FileChannel.open(this.lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock ignored = acquireLock(channel)) {

            InstallManifest previous = InstallManifest.read(this.manifestPath);

            progress.status("Checking the downloaded game...");
            requireGameJar(downloadedJar);

            // Version cleared until the jar is in place, so an interrupted install shows as incomplete.
            InstallManifest.of(null, previous.files()).write(this.manifestPath);

            progress.status("Installing " + this.gameJar.getFileName() + "...");
            Files.createDirectories(this.gameJar.getParent());
            move(downloadedJar, this.gameJar);

            int removed = removeLegacyFiles(previous);

            InstallManifest.of(version, Map.of()).write(this.manifestPath);
            progress.status("Installed " + version + ".");

            return new InstallResult(version, removed);
        }
    }

    /**
     * Deletes the game jar, files an older launcher extracted, leftover downloads and
     * the manifest. Saves, settings and logs are kept. Does nothing if there is no manifest.
     */
    public UninstallResult uninstall() throws IOException {
        if (!hasInstall()) {
            return new UninstallResult(0, false);
        }

        int removed;

        try (FileChannel channel = FileChannel.open(this.lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock ignored = acquireLock(channel)) {

            removed = removeLegacyFiles(InstallManifest.read(this.manifestPath));

            if (Files.isRegularFile(this.gameJar, LinkOption.NOFOLLOW_LINKS)) {
                Files.delete(this.gameJar);
                removed++;
            }

            // Leftovers from downloads that were interrupted by a crash.
            try (DirectoryStream<Path> downloads = Files.newDirectoryStream(this.dataDir, ".download-*.jar.tmp")) {
                for (Path download : downloads) {
                    Files.deleteIfExists(download);
                }
            }

            Files.deleteIfExists(this.manifestPath);
        }

        try {
            Files.deleteIfExists(this.lockPath);
        } catch (IOException ignored) {
            // Best effort; an empty lock file is harmless.
        }

        return new UninstallResult(removed, true);
    }

    /** Throws unless {@code jar} contains the game's main class and every content folder. */
    static void requireGameJar(Path jar) throws IOException {
        try (FileSystem zip = FileSystems.newFileSystem(jar)) {
            if (!Files.isRegularFile(zip.getPath("/" + GAME_MAIN_CLASS_ENTRY))) {
                throw new IOException("The downloaded file is not a Hero of the Draw game jar.");
            }

            for (String folder : CONTENT_FOLDERS) {
                if (!Files.isDirectory(zip.getPath("/" + folder))) {
                    throw new IOException("The downloaded game is missing its '" + folder + "' folder.");
                }
            }
        } catch (IOException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IOException("The downloaded file is not a valid jar.", e);
        }
    }

    // ---- Cleanup of content extracted by older launchers ----

    /**
     * Deletes the files the manifest lists (written by an older launcher that extracted
     * content into {@code resources/}), folders left empty, and {@code resources/} itself
     * if nothing else is in it.
     */
    private int removeLegacyFiles(InstallManifest manifest) throws IOException {
        if (manifest.files().isEmpty() || !Files.isDirectory(this.legacyResourcesDir, LinkOption.NOFOLLOW_LINKS)) {
            return 0;
        }

        Path realRoot = this.legacyResourcesDir.toRealPath();
        int removed = 0;

        for (String relative : manifest.files().keySet()) {
            if (deleteOwnedFile(realRoot, relative)) {
                removed++;
            }
        }

        if (isEmptyDirectory(this.legacyResourcesDir)) {
            Files.delete(this.legacyResourcesDir);
        }

        return removed;
    }

    private static boolean deleteOwnedFile(Path realRoot, String relative) throws IOException {
        Path target;

        try {
            requireValidRelativePath(relative);
            target = resolveInside(realRoot, relative);
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("[Launcher] Skipping suspicious manifest entry '" + relative + "': " + e.getMessage());
            return false;
        }

        if (Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS) || !Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }

        Files.delete(target);

        for (Path dir = target.getParent();
             dir != null && !dir.equals(realRoot) && dir.startsWith(realRoot) && isEmptyDirectory(dir);
             dir = dir.getParent()) {
            Files.delete(dir);
        }

        return true;
    }

    private static boolean isEmptyDirectory(Path dir) throws IOException {
        if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }

        try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir)) {
            return !entries.iterator().hasNext();
        }
    }

    /** Rejects anything that is not a plain relative path under one of the content folders. */
    static void requireValidRelativePath(String relative) {
        if (relative.isEmpty() || relative.startsWith("/") || relative.contains("\\") || relative.contains(":")) {
            throw new IllegalArgumentException("not a relative resource path");
        }

        String[] segments = relative.split("/", -1);

        for (String segment : segments) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
                throw new IllegalArgumentException("contains an empty, '.' or '..' segment");
            }
        }

        if (segments.length < 2 || !CONTENT_FOLDERS.contains(segments[0])) {
            throw new IllegalArgumentException("not under a game content folder");
        }
    }

    /** Resolves {@code relative} and checks, lexically and through symlinks, that it stays inside {@code realRoot}. */
    private static Path resolveInside(Path realRoot, String relative) throws IOException {
        Path target = realRoot.resolve(relative).normalize();

        if (!target.startsWith(realRoot)) {
            throw new IOException("path escapes the resources folder");
        }

        Path existingParent = target.getParent();

        while (existingParent != null && !Files.exists(existingParent)) {
            existingParent = existingParent.getParent();
        }

        if (existingParent == null || !existingParent.toRealPath().startsWith(realRoot)) {
            throw new IOException("path resolves outside the resources folder through a link");
        }

        return target;
    }

    // ---- Helpers ----

    private static FileLock acquireLock(FileChannel channel) throws IOException {
        try {
            FileLock lock = channel.tryLock();

            if (lock == null) {
                throw new IOException("Another Hero of the Draw launcher is already installing the game.");
            }

            return lock;
        } catch (OverlappingFileLockException e) {
            throw new IOException("The game is already being installed.", e);
        }
    }

    private static void move(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by every Java runtime", e);
        }
    }
}
