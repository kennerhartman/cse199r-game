package org.example.launcher;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

import org.jetbrains.annotations.Nullable;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

/**
 * Record of what the launcher installed: the release version.
 *
 * <p>{@code files} is only used by installs from older launchers, which extracted
 * the game's content into {@code resources/}; it lists those files (with their
 * SHA-256) so they can be cleaned up. The launcher only ever deletes files listed
 * here. New installs write it empty.
 *
 * <p>{@code version} is null while an install is in progress, so an interrupted
 * install shows up as incomplete instead of as the old version.
 *
 * <p>Stored as {@code install-manifest.json} in the game's data folder.
 */
record InstallManifest(int formatVersion, @Nullable String version, SortedMap<String, String> files) {
    static final int CURRENT_FORMAT = 1;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    InstallManifest {
        files = files == null ? new TreeMap<>() : new TreeMap<>(files);
    }

    static InstallManifest empty() {
        return new InstallManifest(CURRENT_FORMAT, null, new TreeMap<>());
    }

    static InstallManifest of(@Nullable String version, Map<String, String> files) {
        return new InstallManifest(CURRENT_FORMAT, version, new TreeMap<>(files));
    }

    /**
     * Reads the manifest. A missing or unreadable manifest is treated as empty,
     * which means "the launcher owns nothing", so nothing will be deleted.
     *
     * @throws IOException if the manifest was written by a newer launcher, in
     *                     which case this launcher must not touch the install.
     */
    static InstallManifest read(Path path) throws IOException {
        if (!Files.isRegularFile(path)) {
            return empty();
        }

        InstallManifest manifest;

        try (Reader reader = Files.newBufferedReader(path)) {
            manifest = GSON.fromJson(reader, InstallManifest.class);
        } catch (JsonParseException e) {
            System.err.println("[Launcher] Install manifest is corrupt and will be rebuilt: " + e.getMessage());
            return empty();
        }

        if (manifest == null) {
            return empty();
        }

        if (manifest.formatVersion() > CURRENT_FORMAT) {
            throw new IOException("The install was made by a newer launcher. Please download the latest launcher.");
        }

        return manifest;
    }

    /** Writes via a temp file + rename so a crash never leaves a half-written manifest. */
    void write(Path path) throws IOException {
        Path temp = Files.createTempFile(path.getParent(), ".install-manifest-", ".tmp");

        try {
            try (Writer writer = Files.newBufferedWriter(temp)) {
                GSON.toJson(this, writer);
            }

            try {
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
