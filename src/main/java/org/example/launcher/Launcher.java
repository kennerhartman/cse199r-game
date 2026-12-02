package org.example.launcher;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Entry point of the launcher jar ({@code HeroOfTheDraw-Launcher.jar}, built with
 * {@code ./gradlew launcherJar}).
 *
 * <p>Opens a small Swing window that installs or updates the game from the latest
 * GitHub release (see {@link GitHubReleases} and {@link GameInstaller}). It does
 * not start the game. Uses plain Swing, not raylib, so it runs on any desktop
 * Java without extra JVM flags.
 */
public final class Launcher {
    private Launcher() {
    }

    public static void main(String[] args) {
        System.setProperty("apple.awt.application.name", "Hero of the Draw Launcher");

        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // Fall back to the default look and feel.
            }

            new LauncherWindow(GameInstaller.forThisComputer(), new GitHubReleases()).show();
        });
    }
}
