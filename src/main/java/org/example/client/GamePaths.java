package org.example.client;

import java.nio.file.Path;

public final class GamePaths {

    private static final String GAME_FOLDER = "HeroOfTheDraw";

    private GamePaths() {
        // Utility class - no instances needed
    }

    public static Path getDataDirectory() {
        String os = System.getProperty("os.name").toLowerCase();
        String home = System.getProperty("user.home");

        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");

            if (appData != null && !appData.isBlank()) {
                return Path.of(appData, GAME_FOLDER);
            }

            return Path.of(home, "AppData", "Roaming", GAME_FOLDER);
        }

        if (os.contains("mac")) {
            return Path.of(
                    home, "Library", "Application Support", GAME_FOLDER
            );
        }

        String xdgData = System.getenv("XDG_DATA_HOME");

        if (xdgData != null && !xdgData.isBlank()) {
            return Path.of(xdgData, GAME_FOLDER);
        }

        return Path.of(home, ".local", "share", GAME_FOLDER);
    }

    /**
     * Folder older launchers extracted the game's content into. The game no longer
     * reads it (all content comes from inside the jar); the launcher only uses this
     * path to delete what was extracted there.
     */
    public static Path getResourcesDirectory() {
        return getDataDirectory().resolve("resources");
    }

    /** Where the launcher installs the game jar downloaded from GitHub. */
    public static Path getGameJarPath() {
        return getDataDirectory().resolve("HeroOfTheDraw.jar");
    }

    public static Path getSettingsPath() {
        return getDataDirectory().resolve("settings.properties");
    }

    public static boolean isDevMode() {
        return Boolean.getBoolean("hotd.dev");
    }

    public static Path getSavesDirectory() {
        if (isDevMode()) {
            return Path.of(System.getProperty("user.dir"), "saves");
        }

        return getDataDirectory().resolve("saves");
    }

    public static Path getCustomCardsDirectory() {
        if (isDevMode()) {
            return Path.of(System.getProperty("user.dir"), "custom_cards/custom");
        }

        return getDataDirectory().resolve("custom_cards/custom");
    }
}