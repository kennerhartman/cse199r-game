package org.example.tests;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.example.launcher.GameInstaller;
import org.example.launcher.ProgressListener;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GameInstallerTest {
    private static final List<String> CONTENT = List.of("assets", "data", "music", "sound_effects", "sprites");

    @TempDir
    Path temp;

    Path dataDir;
    GameInstaller installer;
    int jarCount;

    @BeforeEach
    void setUp() {
        this.dataDir = this.temp.resolve("HeroOfTheDraw");
        this.installer = new GameInstaller(this.dataDir, this.dataDir.resolve("HeroOfTheDraw.jar"));
    }

    private Path gameJar(String marker) throws IOException {
        return jar(true, CONTENT, marker);
    }

    /** A fake jar with optional main class, the given content folders, and a marker file to tell jars apart. */
    private Path jar(boolean withMainClass, List<String> folders, String marker) throws IOException {
        Path jar = this.temp.resolve("download-" + this.jarCount++ + ".jar");

        try (FileSystem zip = FileSystems.newFileSystem(jar, Map.of("create", "true"))) {
            if (withMainClass) {
                Files.createDirectories(zip.getPath("/org/example/client"));
                Files.writeString(zip.getPath("/org/example/client/Main.class"), "code");
            }

            for (String folder : folders) {
                Files.createDirectories(zip.getPath("/" + folder));
            }

            Files.writeString(zip.getPath("/data/marker.txt"), marker);
        }

        return jar;
    }

    private String installedMarker() throws IOException {
        try (FileSystem zip = FileSystems.newFileSystem(this.installer.gameJar())) {
            return Files.readString(zip.getPath("/data/marker.txt"));
        }
    }

    private GameInstaller.InstallResult install(Path jar, String version) throws IOException {
        return this.installer.install(jar, version, ProgressListener.NONE);
    }

    @Test
    void installsOnlyTheJar() throws IOException {
        Path download = gameJar("v1");

        assertEquals(new GameInstaller.InstallResult("v1.0.0", 0), install(download, "v1.0.0"));

        assertEquals("v1", installedMarker());
        assertFalse(Files.exists(download), "download should be moved into place");
        assertFalse(Files.exists(this.dataDir.resolve("resources")), "content must not be extracted");
        assertEquals("v1.0.0", this.installer.installedVersion().orElseThrow());
    }

    @Test
    void updateReplacesTheJar() throws IOException {
        install(gameJar("v1"), "v1");
        install(gameJar("v2"), "v2");

        assertEquals("v2", installedMarker());
        assertEquals("v2", this.installer.installedVersion().orElseThrow());
    }

    @Test
    void rejectsJarThatIsNotTheGameAndKeepsCurrentInstall() throws IOException {
        install(gameJar("v1"), "v1");

        assertThrows(IOException.class, () -> install(jar(false, CONTENT, "evil"), "v2"));
        assertThrows(IOException.class, () -> install(jar(true, List.of("data"), "partial"), "v2"));
        Path notAZip = Files.writeString(this.temp.resolve("not-a-jar.jar"), "<html>");
        assertThrows(IOException.class, () -> install(notAZip, "v2"));

        assertEquals("v1", installedMarker());
        assertEquals("v1", this.installer.installedVersion().orElseThrow());
    }

    @Test
    void uninstallRemovesJarAndManifestButKeepsSavesAndSettings() throws IOException {
        install(gameJar("v1"), "v1");
        Path save = Files.createDirectories(this.dataDir.resolve("saves")).resolve("save1.json");
        Files.writeString(save, "save");
        Path settings = Files.writeString(this.dataDir.resolve("settings.properties"), "volume=1");

        var result = this.installer.uninstall();

        assertEquals(new GameInstaller.UninstallResult(1, true), result);
        assertFalse(Files.exists(this.installer.gameJar()));
        assertFalse(this.installer.hasInstall());
        assertEquals("save", Files.readString(save));
        assertEquals("volume=1", Files.readString(settings));
    }

    @Test
    void uninstallWithoutInstallDoesNothing() throws IOException {
        assertFalse(this.installer.uninstall().hadInstall());
        assertFalse(Files.exists(this.dataDir));
    }

    // ---- Installs made by the older launcher that extracted content into resources/ ----

    private Path writeLegacyInstall() throws IOException {
        Path resources = this.dataDir.resolve("resources");
        Files.createDirectories(resources.resolve("data/hotd/cards"));
        Files.createDirectories(resources.resolve("music"));
        Files.writeString(resources.resolve("data/hotd/cards/strike.json"), "{}");
        Files.writeString(resources.resolve("music/song.mp3"), "song");
        Files.writeString(this.installer.gameJar(), "old jar");
        Files.writeString(this.dataDir.resolve("install-manifest.json"), """
                {"formatVersion": 1, "version": "v0.1.0-beta", "files": {
                  "data/hotd/cards/strike.json": "x",
                  "music/song.mp3": "y"
                }}""");
        return resources;
    }

    @Test
    void installRemovesContentExtractedByOldLauncher() throws IOException {
        Path resources = writeLegacyInstall();

        var result = install(gameJar("v2"), "v0.2.0");

        assertEquals(2, result.removedOldFiles());
        assertFalse(Files.exists(resources));
        assertEquals("v2", installedMarker());
    }

    @Test
    void legacyCleanupKeepsFilesTheOldLauncherDidNotWrite() throws IOException {
        Path resources = writeLegacyInstall();
        Path custom = Files.writeString(resources.resolve("data/hotd/cards/my_card.json"), "custom");

        install(gameJar("v2"), "v0.2.0");
        assertEquals("custom", Files.readString(custom));

        // Not listed anymore after the first cleanup, so it survives later installs too.
        install(gameJar("v3"), "v0.3.0");
        assertEquals("custom", Files.readString(custom));
    }

    @Test
    void uninstallRemovesContentExtractedByOldLauncher() throws IOException {
        Path resources = writeLegacyInstall();

        assertEquals(new GameInstaller.UninstallResult(3, true), this.installer.uninstall());
        assertFalse(Files.exists(resources));
        assertFalse(Files.exists(this.installer.gameJar()));
    }

    @Test
    void tamperedManifestCannotDeleteOutsideResourcesFolder() throws IOException {
        writeLegacyInstall();
        Path victim = Files.writeString(this.temp.resolve("victim.txt"), "keep me");
        Path saves = Files.createDirectories(this.dataDir.resolve("saves")).resolve("save1.json");
        Files.writeString(saves, "save");
        Files.writeString(this.dataDir.resolve("install-manifest.json"), """
                {"formatVersion": 1, "version": "v1", "files": {
                  "data/../../../victim.txt": "",
                  "data/../../saves/save1.json": "",
                  "saves/save1.json": "",
                  "/etc/hosts": ""
                }}""");

        this.installer.uninstall();

        assertEquals("keep me", Files.readString(victim));
        assertEquals("save", Files.readString(saves));
    }

    @Test
    void corruptManifestIsTreatedAsEmpty() throws IOException {
        install(gameJar("v1"), "v1");
        Files.writeString(this.dataDir.resolve("install-manifest.json"), "{ not json");

        install(gameJar("v2"), "v2");

        assertEquals("v2", this.installer.installedVersion().orElseThrow());
    }

    @Test
    void newerManifestFormatIsLeftAlone() throws IOException {
        Files.createDirectories(this.dataDir);
        Files.writeString(this.dataDir.resolve("install-manifest.json"), "{\"formatVersion\": 99, \"files\": {}}");

        assertThrows(IOException.class, () -> install(gameJar("v1"), "v1"));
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
