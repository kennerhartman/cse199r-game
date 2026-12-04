package org.example.launcher;

import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BaseMultiResolutionImage;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import javax.imageio.ImageIO;

import org.jetbrains.annotations.Nullable;

/**
 * The launcher's window. Shows the installed and latest versions and lets the
 * player play, install/update, uninstall, or open the game folder. Every step is
 * written to the log area so players can see exactly what was changed.
 *
 * <p>All Swing state is only touched on the event thread; network and disk
 * work runs in {@link SwingWorker}s.
 */
final class LauncherWindow {
    /** Size the splash logo is drawn at, in logical pixels. */
    private static final int LOGO_SIZE = 140;

    private final GameInstaller installer;
    private final GitHubReleases github;

    private final JFrame frame = new JFrame("Hero of the Draw Launcher");
    private final JLabel installedValue = new JLabel("Checking...");
    private final JLabel latestValue = new JLabel("Checking...");
    private final JLabel statusLabel = new JLabel(" ");
    private final JProgressBar progressBar = new JProgressBar(0, 1000);
    private final JTextArea logArea = new JTextArea(10, 60);

    private final JButton playButton = new JButton("Play");
    private final JButton installButton = new JButton("Install");
    private final JButton checkButton = new JButton("Check for updates");
    private final JButton uninstallButton = new JButton("Uninstall");
    private final JButton openFolderButton = new JButton("Open game folder");

    private @Nullable GitHubReleases.Release latestRelease;
    private @Nullable String installedVersion;
    private boolean busy;

    LauncherWindow(GameInstaller installer, GitHubReleases github) {
        this.installer = installer;
        this.github = github;
        buildUi();
    }

    void show() {
        this.frame.setVisible(true);
        log("Game folder: " + this.installer.dataDirectory());
        refreshInstalledVersion();
        checkForUpdates();
    }

    private void buildUi() {
        // The logo already spells out the game's name; fall back to plain text without it.
        JLabel title = loadLogo()
                .map(JLabel::new)
                .orElseGet(() -> {
                    JLabel text = new JLabel("Hero of the Draw");
                    text.setFont(text.getFont().deriveFont(Font.BOLD, 22f));
                    return text;
                });

        JLabel folderValue = new JLabel(this.installer.dataDirectory().toString());
        folderValue.setToolTipText(this.installer.dataDirectory().toString());

        JPanel info = new JPanel(new GridBagLayout());
        addRow(info, 0, "Installed version:", this.installedValue);
        addRow(info, 1, "Latest version:", this.latestValue);
        addRow(info, 2, "Game folder:", folderValue);

        JPanel header = new JPanel(new BorderLayout(16, 8));
        header.add(title, title.getIcon() != null ? BorderLayout.WEST : BorderLayout.NORTH);
        header.add(info, BorderLayout.CENTER);

        this.logArea.setEditable(false);
        this.logArea.setLineWrap(true);
        this.logArea.setWrapStyleWord(true);
        this.logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        JPanel progressPanel = new JPanel(new BorderLayout(0, 4));
        progressPanel.add(this.statusLabel, BorderLayout.NORTH);
        progressPanel.add(this.progressBar, BorderLayout.SOUTH);

        JPanel middle = new JPanel(new BorderLayout(0, 8));
        middle.add(progressPanel, BorderLayout.NORTH);
        middle.add(new JScrollPane(this.logArea), BorderLayout.CENTER);

        // One row that never wraps (FlowLayout would push Install onto a hidden second
        // row when the window is narrow); the window grows to fit instead, see fitWindowToButtons.
        JPanel buttons = new JPanel();
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
        buttons.add(this.openFolderButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(this.uninstallButton);
        buttons.add(Box.createHorizontalGlue());
        buttons.add(Box.createHorizontalStrut(16));
        buttons.add(this.checkButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(this.installButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(this.playButton);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        content.add(header, BorderLayout.NORTH);
        content.add(middle, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);

        this.playButton.addActionListener(e -> play());
        this.installButton.addActionListener(e -> install());
        this.checkButton.addActionListener(e -> checkForUpdates());
        this.uninstallButton.addActionListener(e -> uninstall());
        this.openFolderButton.addActionListener(e -> openGameFolder());

        this.frame.setContentPane(content);
        this.frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        this.frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                close();
            }
        });
        this.frame.setMinimumSize(new Dimension(600, 440));
        this.frame.pack();
        this.frame.setLocationRelativeTo(null);

        updateControls();
    }

    /**
     * Loads splash.png from the jar, scaled down for the header. Includes a 2x copy so
     * it stays sharp on high-DPI (e.g. Retina) screens.
     */
    private static Optional<ImageIcon> loadLogo() {
        try (InputStream in = LauncherWindow.class.getResourceAsStream("/splash.png")) {
            if (in == null) {
                return Optional.empty();
            }

            BufferedImage source = ImageIO.read(in);
            if (source == null) {
                return Optional.empty();
            }

            Image logo = new BaseMultiResolutionImage(
                    scale(source, LOGO_SIZE), scale(source, LOGO_SIZE * 2));
            return Optional.of(new ImageIcon(logo));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** Shrinks a square image to size x size, halving in steps so it doesn't get jagged. */
    private static BufferedImage scale(BufferedImage source, int size) {
        BufferedImage current = source;

        do {
            int next = Math.max(size, current.getWidth() / 2);
            BufferedImage scaled = new BufferedImage(next, next, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = scaled.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(current, 0, 0, next, next, null);
            g.dispose();
            current = scaled;
        } while (current.getWidth() > size);

        return current;
    }

    private static void addRow(JPanel panel, int row, String label, JComponent value) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(2, 0, 2, 12);
        panel.add(new JLabel(label), c);

        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(2, 0, 2, 0);
        panel.add(value, c);
    }

    // ---- Actions ----

    private void checkForUpdates() {
        setBusy("Checking GitHub for the latest version...");

        new SwingWorker<GitHubReleases.Release, Void>() {
            @Override
            protected GitHubReleases.Release doInBackground() throws Exception {
                return github.fetchLatest();
            }

            @Override
            protected void done() {
                try {
                    latestRelease = get();
                    latestValue.setText(latestRelease.tag());
                    log("Latest version on GitHub: " + latestRelease.tag());
                } catch (InterruptedException | ExecutionException e) {
                    latestRelease = null;
                    latestValue.setText("Unavailable");
                    log("Could not check for updates: " + describe(e));
                }

                setIdle();
            }
        }.execute();
    }

    private void install() {
        GitHubReleases.Release release = this.latestRelease;

        if (release == null || this.busy) {
            return;
        }

        GitHubReleases.Asset asset = release.asset();
        setBusy("Downloading " + release.tag() + "...");
        log(String.format("Downloading %s %s (%.1f MB) from %s",
                asset.name(), release.tag(), asset.size() / 1_048_576.0, asset.downloadUrl()));

        ProgressListener progress = uiProgress();

        new SwingWorker<GameInstaller.InstallResult, Void>() {
            @Override
            protected GameInstaller.InstallResult doInBackground() throws Exception {
                Path download = installer.newDownloadFile();

                try {
                    boolean checksumVerified = github.download(asset, download, progress);
                    logLater(checksumVerified
                            ? "Download verified against GitHub's SHA-256 checksum."
                            : "GitHub did not publish a checksum for this file; checked its size only.");

                    return installer.install(download, release.tag(), progress);
                } finally {
                    // Already moved into place on success; this only cleans up failures.
                    Files.deleteIfExists(download);
                }
            }

            @Override
            protected void done() {
                try {
                    GameInstaller.InstallResult result = get();
                    if (result.removedOldFiles() > 0) {
                        log("Removed " + result.removedOldFiles()
                                + " game files an older launcher had copied out of the jar (no longer used).");
                    }

                    log("Game installed at " + installer.gameJar());

                    JOptionPane.showMessageDialog(frame,
                            "Hero of the Draw " + result.version() + " is installed.\n\n"
                                    + "The game is at:\n" + installer.gameJar(),
                            "Installed", JOptionPane.INFORMATION_MESSAGE);
                } catch (InterruptedException | ExecutionException e) {
                    log("Install failed: " + describe(e));
                    JOptionPane.showMessageDialog(frame,
                            "The game could not be installed:\n" + describe(e)
                                    + "\n\nNothing outside the game folder was changed. You can try again.",
                            "Install failed", JOptionPane.ERROR_MESSAGE);
                }

                refreshInstalledVersion();
                setIdle();
            }
        }.execute();
    }

    private void play() {
        if (this.busy || this.installedVersion == null) {
            return;
        }

        Path logFile = this.installer.dataDirectory().resolve("logs").resolve("latest.log");
        Process process;

        try {
            log("Starting " + this.installedVersion + ": " + String.join(" ", GameProcess.command(this.installer.gameJar())));
            process = GameProcess.start(this.installer.gameJar(), this.installer.dataDirectory(), logFile);
        } catch (IOException e) {
            log("Could not start the game: " + describe(e));
            JOptionPane.showMessageDialog(this.frame, "The game could not be started:\n" + describe(e),
                    "Could not start", JOptionPane.ERROR_MESSAGE);
            return;
        }

        log("Game started. Its output goes to " + logFile);

        // Report a crash, but don't block anything: the launcher stays usable while the game runs.
        process.onExit().thenAccept(exited -> {
            int code = exited.exitValue();

            if (code != 0) {
                String tail = GameProcess.tail(logFile, 15);
                SwingUtilities.invokeLater(() -> {
                    log("The game exited with an error (code " + code + "). Last lines of its log:\n" + tail);
                    JOptionPane.showMessageDialog(this.frame,
                            "The game closed with an error (code " + code + ").\n\nFull log:\n" + logFile,
                            "Game crashed", JOptionPane.ERROR_MESSAGE);
                });
            } else {
                SwingUtilities.invokeLater(() -> log("Game closed."));
            }
        });
    }

    private void uninstall() {
        int choice = JOptionPane.showConfirmDialog(this.frame,
                "This removes the game and the game files the launcher installed from:\n"
                        + this.installer.dataDirectory() + "\n\n"
                        + "Your saves and settings are kept.",
                "Uninstall Hero of the Draw?", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);

        if (choice != JOptionPane.OK_OPTION) {
            return;
        }

        setBusy("Uninstalling...");

        new SwingWorker<GameInstaller.UninstallResult, Void>() {
            @Override
            protected GameInstaller.UninstallResult doInBackground() throws Exception {
                return installer.uninstall();
            }

            @Override
            protected void done() {
                try {
                    GameInstaller.UninstallResult result = get();
                    log(result.hadInstall()
                            ? "Removed " + result.removed() + " installed file(s). Saves and settings were kept."
                            : "Nothing was installed.");
                } catch (InterruptedException | ExecutionException e) {
                    log("Uninstall failed: " + describe(e));
                }

                refreshInstalledVersion();
                setIdle();
            }
        }.execute();
    }

    private void openGameFolder() {
        try {
            Desktop.getDesktop().open(this.installer.dataDirectory().toFile());
        } catch (IOException | RuntimeException e) {
            log("Could not open the game folder: " + describe(e));
        }
    }

    private void close() {
        if (this.busy) {
            int choice = JOptionPane.showConfirmDialog(this.frame,
                    "The launcher is still working. Quit anyway?\n"
                            + "If you quit during an install, just install again next time.",
                    "Quit?", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);

            if (choice != JOptionPane.YES_OPTION) {
                return;
            }
        }

        this.frame.dispose();
        System.exit(0);
    }

    // ---- State ----

    private void refreshInstalledVersion() {
        try {
            Optional<String> version = this.installer.installedVersion();
            this.installedVersion = version.orElse(null);

            if (version.isPresent()) {
                this.installedValue.setText(version.get());
            } else if (this.installer.hasInstall()) {
                this.installedValue.setText("Incomplete (install again to repair)");
            } else {
                this.installedValue.setText("Not installed");
            }
        } catch (IOException e) {
            this.installedVersion = null;
            this.installedValue.setText("Unknown");
            log("Could not read the current install: " + describe(e));
        }

        updateControls();
    }

    private void setBusy(String status) {
        this.busy = true;
        this.statusLabel.setText(status);
        this.progressBar.setIndeterminate(true);
        updateControls();
    }

    private void setIdle() {
        this.busy = false;
        this.statusLabel.setText(" ");
        this.progressBar.setIndeterminate(false);
        this.progressBar.setValue(0);
        updateControls();
    }

    private void updateControls() {
        GitHubReleases.Release release = this.latestRelease;

        if (release == null) {
            this.installButton.setText("Install");
        } else if (this.installedVersion == null) {
            this.installButton.setText("Install " + release.tag());
        } else if (release.tag().equals(this.installedVersion)) {
            this.installButton.setText("Reinstall " + release.tag());
        } else {
            this.installButton.setText("Update to " + release.tag());
        }

        boolean installed = this.installedVersion != null;
        boolean upToDate = installed && release != null && release.tag().equals(this.installedVersion);

        this.installButton.setEnabled(!this.busy && release != null);
        this.playButton.setEnabled(!this.busy && installed);
        // Enter plays when the game is installed and current; otherwise it installs/updates.
        this.frame.getRootPane().setDefaultButton(installed && (upToDate || release == null)
                ? this.playButton : this.installButton);
        this.checkButton.setEnabled(!this.busy);
        this.uninstallButton.setEnabled(!this.busy && this.installer.hasInstall());
        this.openFolderButton.setEnabled(Files.isDirectory(this.installer.dataDirectory())
                && Desktop.isDesktopSupported()
                && Desktop.getDesktop().isSupported(Desktop.Action.OPEN));

        fitWindowToButtons();
    }

    /** Widens the window if a button label grew (e.g. "Install v1.2.0-beta.3") so every button stays visible. */
    private void fitWindowToButtons() {
        JComponent content = (JComponent) this.frame.getContentPane();
        content.revalidate();

        Dimension minimum = this.frame.getMinimumSize();
        int needed = content.getPreferredSize().width + this.frame.getInsets().left + this.frame.getInsets().right;

        if (needed > minimum.width) {
            this.frame.setMinimumSize(new Dimension(needed, minimum.height));
        }

        if (this.frame.getWidth() < needed) {
            this.frame.setSize(needed, this.frame.getHeight());
        }
    }

    // ---- Progress & logging ----

    /** Forwards progress from a worker thread to the UI. */
    private ProgressListener uiProgress() {
        return new ProgressListener() {
            @Override
            public void status(String message) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText(message);
                    log(message);
                });
            }

            @Override
            public void progress(long done, long total) {
                SwingUtilities.invokeLater(() -> {
                    if (total <= 0) {
                        progressBar.setIndeterminate(true);
                    } else {
                        progressBar.setIndeterminate(false);
                        progressBar.setValue((int) (done * 1000 / total));
                    }
                });
            }
        };
    }

    private void logLater(String message) {
        SwingUtilities.invokeLater(() -> log(message));
    }

    private void log(String message) {
        this.logArea.append(message + "\n");
        this.logArea.setCaretPosition(this.logArea.getDocument().getLength());
    }

    private static String describe(Throwable error) {
        Throwable cause = error instanceof ExecutionException && error.getCause() != null ? error.getCause() : error;

        if (cause instanceof UnknownHostException || cause instanceof ConnectException) {
            return "Could not reach GitHub. Check your internet connection.";
        }

        if (cause instanceof HttpTimeoutException) {
            return "GitHub took too long to respond. Please try again.";
        }

        if (cause instanceof InterruptedException) {
            return "Cancelled.";
        }

        return cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName();
    }
}
