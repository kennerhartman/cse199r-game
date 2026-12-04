package org.example.tests;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.example.launcher.GameInstaller;
import org.example.launcher.ProgressListener;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GameInstallerTest {
    private static final String MAIN_CLASS = "org/example/client/Main.class";

    @TempDir
    Path temp;

    Path dataDir;
    GameInstaller installer;
    int jarCount;

    @BeforeEach
    void setUp() {
        this.dataDir = this.temp.resolve("HeroOfTheDraw");
        this.installer = new GameInstaller(
                this.dataDir, this.dataDir.resolve("resources"), this.dataDir.resolve("HeroOfTheDraw.jar"));
    }

    /** Builds a fake game jar: main class + every content folder + the given files. */
    private Path gameJar(String... pathsAndContents) throws IOException {
        return jar(true, true, pathsAndContents);
    }

    private Path jar(boolean withMainClass, boolean withAllRoots, String... pathsAndContents) throws IOException {
        Path jar = this.temp.resolve("download-" + this.jarCount++ + ".jar");

        try (FileSystem zip = FileSystems.newFileSystem(jar, Map.of("create", "true"))) {
            if (withMainClass) {
                write(zip, MAIN_CLASS, "code");
            }

            if (withAllRoots) {
                for (String root : GameInstaller.RESOURCE_ROOTS) {
                    Files.createDirectories(zip.getPath("/" + root));
                }
            }

            for (int i = 0; i < pathsAndContents.length; i += 2) {
                write(zip, pathsAndContents[i], pathsAndContents[i + 1]);
            }
        }

        return jar;
    }

    private static void write(FileSystem zip, String path, String content) throws IOException {
        Path entry = zip.getPath("/" + path);
        Files.createDirectories(entry.getParent());
        Files.writeString(entry, content);
    }

    private GameInstaller.InstallResult install(Path jar, String version) throws IOException {
        return this.installer.install(jar, version, ProgressListener.NONE);
    }

    private Path installed(String relative) {
        return this.installer.resourcesDirectory().resolve(relative);
    }

    /** What an older launcher left behind: extracted files plus a manifest listing them. */
    private Path oldExtractedInstall(String version, String... relativePaths) throws IOException {
        StringBuilder files = new StringBuilder();

        for (String relative : relativePaths) {
            Path file = installed(relative);
            Files.createDirectories(file.getParent());
            Files.writeString(file, "old");
            files.append(files.isEmpty() ? "" : ",").append('"').append(relative).append("\": \"\"");
        }

        Files.writeString(this.installer.gameJar(), "old jar");
        return Files.writeString(this.dataDir.resolve("install-manifest.json"),
                "{\"formatVersion\": 1, \"version\": \"" + version + "\", \"files\": {" + files + "}}");
    }

    @Test
    void freshInstallPlacesJarAndExtractsNothing() throws IOException {
        Path download = gameJar("data/hotd/cards/strike.json", "{}", "music/song.mp3", "music");

        var result = install(download, "v1.0.0");

        assertEquals(new GameInstaller.InstallResult("v1.0.0", 0), result);
        assertTrue(Files.isRegularFile(this.installer.gameJar()));
        assertFalse(Files.exists(download), "download should be moved into place");
        assertFalse(Files.exists(this.installer.resourcesDirectory()), "content stays inside the jar");
        assertEquals("v1.0.0", this.installer.installedVersion().orElseThrow());
    }

    @Test
    void updateReplacesJar() throws IOException {
        install(gameJar("data/hotd/cards/strike.json", "a"), "v1");
        Path download = gameJar("data/hotd/cards/strike.json", "b", "music/new.mp3", "new");
        long newSize = Files.size(download);

        install(download, "v2");

        assertEquals(newSize, Files.size(this.installer.gameJar()));
        assertFalse(Files.exists(download));
        assertEquals("v2", this.installer.installedVersion().orElseThrow());
    }

    @Test
    void installRemovesFilesAnOlderLauncherExtracted() throws IOException {
        oldExtractedInstall("v1", "data/hotd/cards/strike.json", "sprites/orc/old.png");

        var result = install(gameJar("data/hotd/cards/strike.json", "new"), "v2");

        assertEquals(new GameInstaller.InstallResult("v2", 2), result);
        assertFalse(Files.exists(this.installer.resourcesDirectory()), "emptied folder should be removed");
        assertEquals("v2", this.installer.installedVersion().orElseThrow());

        // The manifest no longer claims them, so nothing is removed the next time.
        assertEquals(new GameInstaller.InstallResult("v2", 0), install(gameJar(), "v2"));
    }

    @Test
    void neverTouchesFilesItDidNotInstall() throws IOException {
        oldExtractedInstall("v1", "data/hotd/cards/strike.json");

        Path custom = Files.writeString(installed("data/hotd/cards/my_card.json"), "custom");
        Path save = Files.createDirectories(this.dataDir.resolve("saves")).resolve("save1.json");
        Files.writeString(save, "save");
        Path settings = Files.writeString(this.dataDir.resolve("settings.properties"), "volume=1");

        install(gameJar("data/hotd/cards/strike.json", "b"), "v2");
        assertEquals("custom", Files.readString(custom));

        this.installer.uninstall();
        assertEquals("custom", Files.readString(custom));
        assertEquals("save", Files.readString(save));
        assertEquals("volume=1", Files.readString(settings));
    }

    @Test
    void uninstallRemovesJarAndManifest() throws IOException {
        install(gameJar("data/hotd/cards/strike.json", "a"), "v1");

        var result = this.installer.uninstall();

        assertEquals(1, result.removed()); // the jar
        assertFalse(Files.exists(this.installer.gameJar()));
        assertFalse(this.installer.hasInstall());
        assertTrue(this.installer.installedVersion().isEmpty());
    }

    @Test
    void uninstallAlsoRemovesFilesAnOlderLauncherExtracted() throws IOException {
        oldExtractedInstall("v1", "data/hotd/cards/strike.json", "music/x.mp3");

        assertEquals(3, this.installer.uninstall().removed()); // 2 files + the jar
        assertFalse(Files.exists(this.installer.resourcesDirectory()));
    }

    @Test
    void uninstallWithoutInstallDoesNothing() throws IOException {
        assertFalse(this.installer.uninstall().hadInstall());
        assertFalse(Files.exists(this.dataDir));
    }

    @Test
    void rejectsJarThatIsNotTheGame() throws IOException {
        install(gameJar("data/hotd/cards/strike.json", "a"), "v1");

        Path notTheGame = jar(false, true, "data/hotd/cards/strike.json", "evil");

        assertThrows(IOException.class, () -> install(notTheGame, "v2"));
        assertTrue(Files.exists(notTheGame), "rejected download is not moved into place");
        assertEquals("v1", this.installer.installedVersion().orElseThrow());
    }

    @Test
    void rejectsJarMissingAContentFolderWithoutDeletingAnything() throws IOException {
        oldExtractedInstall("v1", "music/x.mp3");

        Path partial = jar(true, false, "data/hotd/cards/strike.json", "a");

        assertThrows(IOException.class, () -> install(partial, "v2"));
        assertEquals("old", Files.readString(installed("music/x.mp3")));
        assertEquals("v1", this.installer.installedVersion().orElseThrow());
    }

    @Test
    void tamperedManifestCannotDeleteOutsideResourcesFolder() throws IOException {
        oldExtractedInstall("v1", "data/hotd/cards/strike.json");

        Path victim = Files.writeString(this.temp.resolve("victim.txt"), "keep me");
        Files.writeString(this.dataDir.resolve("install-manifest.json"), """
                {"formatVersion": 1, "version": "v1", "files": {
                  "data/../../../victim.txt": "",
                  "data/hotd/cards/strike.json": ""
                }}""");

        this.installer.uninstall();

        assertEquals("keep me", Files.readString(victim));
    }

    @Test
    void corruptManifestIsTreatedAsEmpty() throws IOException {
        install(gameJar("data/hotd/cards/strike.json", "a"), "v1");
        Files.writeString(this.dataDir.resolve("install-manifest.json"), "{ not json");

        var result = install(gameJar("data/hotd/cards/strike.json", "a"), "v1");

        assertEquals(new GameInstaller.InstallResult("v1", 0), result);
        assertEquals("v1", this.installer.installedVersion().orElseThrow());
    }

    @Test
    void newerManifestFormatIsLeftAlone() throws IOException {
        Files.createDirectories(this.dataDir);
        Files.writeString(this.dataDir.resolve("install-manifest.json"), "{\"formatVersion\": 99, \"files\": {}}");

        assertThrows(IOException.class, () -> install(gameJar("data/a/b.json", "x"), "v1"));
        assertFalse(Files.exists(this.installer.gameJar()));
    }

    @Test
    void interruptedInstallIsReportedAsIncomplete() throws IOException {
        Files.createDirectories(this.dataDir);
        Files.writeString(this.dataDir.resolve("install-manifest.json"),
                "{\"formatVersion\": 1, \"version\": null, \"files\": {}}");
        Files.writeString(this.installer.gameJar(), "jar");

        assertTrue(this.installer.hasInstall());
        assertTrue(this.installer.installedVersion().isEmpty());
    }
}
