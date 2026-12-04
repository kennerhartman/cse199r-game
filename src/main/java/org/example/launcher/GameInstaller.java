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
 * Installs a downloaded game jar into the player's data folder.
 *
 * <p>Layout inside the data folder ({@link GamePaths#getDataDirectory()}). Everything
 * else there, such as {@code saves/} and {@code settings.properties}, is never touched.
 * <pre>
 * HeroOfTheDraw.jar        the game itself, as downloaded from GitHub; it reads all its content from inside this jar
 * install-manifest.json    installed version (+ files under resources/ an older launcher extracted, until removed)
 * launcher.lock            stops two launchers installing at the same time
 * </pre>
 *
 * <p>Older launchers also extracted the jar's content into {@code resources/}. The game no
 * longer reads that folder, so installing or uninstalling removes those files.
 *
 * <p>Safety rules:
 * <ul>
 *     <li>The download must look like the game (contains the game's main class and every
 *     content folder), or nothing on disk is changed.</li>
 *     <li>Only files listed in the manifest are ever deleted from {@code resources/}.</li>
 *     <li>Every path is checked to stay inside {@code resources/}, including through symlinks.</li>
 * </ul>
 */
public final class GameInstaller {
    /** Jar folders that hold game content; a download missing any of them is not the game. */
    public static final List<String> RESOURCE_ROOTS = List.of("assets", "data", "music", "sound_effects", "sprites");

    /** Proves a downloaded jar really is the game. */
    static final String GAME_MAIN_CLASS_ENTRY = GameProcess.GAME_MAIN_CLASS.replace('.', '/') + ".class";

    private final Path dataDir;
    private final Path resourcesDir;
    private final Path gameJar;
    private final Path manifestPath;
    private final Path lockPath;

    public GameInstaller(Path dataDir, Path resourcesDir, Path gameJar) {
        this.dataDir = dataDir.toAbsolutePath().normalize();
        this.resourcesDir = resourcesDir.toAbsolutePath().normalize();
        this.gameJar = gameJar.toAbsolutePath().normalize();
        this.manifestPath = this.dataDir.resolve("install-manifest.json");
        this.lockPath = this.dataDir.resolve("launcher.lock");
    }

    /** Uses the real locations on this computer from {@link GamePaths}. */
    public static GameInstaller forThisComputer() {
        return new GameInstaller(
                GamePaths.getDataDirectory(), GamePaths.getResourcesDirectory(), GamePaths.getGameJarPath()
        );
    }

    public Path dataDirectory() {
        return this.dataDir;
    }

    public Path resourcesDirectory() {
        return this.resourcesDir;
    }

    public Path gameJar() {
        return this.gameJar;
    }

    /** @param removedOldFiles content files an older launcher had extracted, now deleted. */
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
     * Installs {@code downloadedJar} as {@code version}: checks it is the game, moves it
     * into place, and removes content an older launcher extracted.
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

            try (FileSystem jar = FileSystems.newFileSystem(downloadedJar)) {
                checkGameJar(jar);
            }

            // Version cleared first, so an install interrupted from here on is reported as incomplete.
            InstallManifest.of(null, previous.files()).write(this.manifestPath);

            // The jar's zip file system is closed now, so the file can be moved (required on Windows).
            progress.status("Installing " + this.gameJar.getFileName() + "...");
            Files.createDirectories(this.gameJar.getParent());
            move(downloadedJar, this.gameJar);

            int removed = removeExtractedFiles(previous);

            InstallManifest.of(version, Map.of()).write(this.manifestPath);
            progress.status("Installed " + version + ".");

            return new InstallResult(version, removed);
        }
    }

    /**
     * Deletes the files an older launcher extracted into {@code resources/} (those the
     * manifest lists), then the folder itself if nothing else is left in it.
     */
    private int removeExtractedFiles(InstallManifest manifest) throws IOException {
        if (!Files.isDirectory(this.resourcesDir)) {
            return 0;
        }

        Path realRoot = this.resourcesDir.toRealPath();
        int removed = 0;

        for (String relative : manifest.files().keySet()) {
            if (deleteOwnedFile(realRoot, relative)) {
                removed++;
            }
        }

        if (isEmptyDirectory(this.resourcesDir)) {
            Files.delete(this.resourcesDir);
        }

        return removed;
    }

    /**
     * Deletes the game jar, any content an older launcher extracted (see
     * {@link #removeExtractedFiles}), and the manifest. Saves, settings and anything a player added
     * are kept. Does nothing if there is no manifest.
     */
    public UninstallResult uninstall() throws IOException {
        if (!hasInstall()) {
            return new UninstallResult(0, false);
        }

        int removed = 0;

        try (FileChannel channel = FileChannel.open(this.lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock ignored = acquireLock(channel)) {

            removed += removeExtractedFiles(InstallManifest.read(this.manifestPath));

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

    /** Checks a downloaded jar really is the game: it has the game's main class and every content folder. */
    static void checkGameJar(FileSystem jar) throws IOException {
        if (!Files.isRegularFile(jar.getPath("/" + GAME_MAIN_CLASS_ENTRY))) {
            throw new IOException("The downloaded file is not a Hero of the Draw game jar.");
        }

        for (String root : RESOURCE_ROOTS) {
            if (!Files.isDirectory(jar.getPath("/" + root))) {
                throw new IOException("The downloaded game is missing its '" + root + "' folder.");
            }
        }
    }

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

    /**
     * Deletes one manifest-listed file if it is still a file inside the resources
     * folder, then removes any folders that became empty.
     */
    private boolean deleteOwnedFile(Path realRoot, String relative) throws IOException {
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
        pruneEmptyParents(realRoot, target.getParent());

        return true;
    }

    private static void pruneEmptyParents(Path realRoot, Path dir) throws IOException {
        while (dir != null && !dir.equals(realRoot) && dir.startsWith(realRoot) && isEmptyDirectory(dir)) {
            Files.delete(dir);
            dir = dir.getParent();
        }
    }

    private static boolean isEmptyDirectory(Path dir) throws IOException {
        if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }

        try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir)) {
            return !entries.iterator().hasNext();
        }
    }

    /**
     * Rejects anything that is not a plain relative path under one of {@link #RESOURCE_ROOTS}.
     * Guards against a malicious jar or tampered manifest pointing at files elsewhere.
     */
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

        if (segments.length < 2 || !RESOURCE_ROOTS.contains(segments[0])) {
            throw new IllegalArgumentException("not under a game content folder");
        }
    }

    /**
     * Resolves {@code relative} under the resources folder and checks, both lexically
     * and through any symlinked parent folders, that it really is inside it.
     */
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
