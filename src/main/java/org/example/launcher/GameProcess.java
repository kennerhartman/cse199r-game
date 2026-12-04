package org.example.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Starts the installed game as its own process.
 *
 * <p>The game runs on the same Java runtime as the launcher, with the JVM
 * arguments it needs (see {@link #jvmArguments(String)}). Its console output goes
 * to a log file instead of the launcher, so the game keeps running normally after
 * the launcher closes.
 */
public final class GameProcess {
    /**
     * The game's entry point. Started by name rather than through the jar's
     * {@code Main-Class}, so a jar whose manifest names another class (as v0.1.1-beta's
     * does: {@code org.example.Main}, a data-loading check) still starts the game.
     */
    public static final String GAME_MAIN_CLASS = "org.example.client.Main";

    private GameProcess() {
    }

    /**
     * Starts the game.
     *
     * @param gameJar    the installed game jar.
     * @param workingDir the folder the game runs in (the game's data folder).
     * @param logFile    file the game's output is written to; replaced on every launch.
     */
    public static Process start(Path gameJar, Path workingDir, Path logFile) throws IOException {
        if (!Files.isRegularFile(gameJar)) {
            throw new IOException("The game is not installed. Click Install first.");
        }

        Files.createDirectories(logFile.toAbsolutePath().getParent());

        return new ProcessBuilder(command(gameJar))
                .directory(workingDir.toFile())
                .redirectErrorStream(true)
                .redirectOutput(logFile.toFile())
                // The game never reads input; give it nothing so it doesn't depend on the launcher staying open.
                .redirectInput(nullDevice())
                .start();
    }

    /** The command line used to start the game; also shown in the launcher's log. */
    public static List<String> command(Path gameJar) {
        List<String> command = new ArrayList<>();
        command.add(javaExecutable().toString());
        command.addAll(jvmArguments(System.getProperty("os.name")));
        command.add("-cp");
        command.add(gameJar.toAbsolutePath().toString());
        command.add(GAME_MAIN_CLASS);

        return command;
    }

    /**
     * JVM arguments the game needs on the given OS ({@code os.name}).
     * <ul>
     *     <li>All: {@code --enable-native-access=ALL-UNNAMED}. raylib is native code; newer
     *     Java versions warn about, and will later block, native access unless it's enabled.</li>
     *     <li>macOS: {@code -XstartOnFirstThread}. macOS only allows windows (GLFW, used by
     *     raylib) on the process's first thread.</li>
     *     <li>Windows / Linux: nothing extra. (On Windows the launcher also uses
     *     {@code javaw}, so no console window opens.)</li>
     * </ul>
     */
    public static List<String> jvmArguments(String osName) {
        List<String> arguments = new ArrayList<>();
        arguments.add("--enable-native-access=ALL-UNNAMED");

        if (osName.toLowerCase().contains("mac")) {
            arguments.add("-XstartOnFirstThread");
        }

        return arguments;
    }

    /** Last {@code maxLines} lines of the log, for showing why the game failed to start. */
    public static String tail(Path logFile, int maxLines) {
        try {
            String text = new String(Files.readAllBytes(logFile), StandardCharsets.UTF_8);
            List<String> lines = Arrays.asList(text.strip().split("\\R"));
            return String.join("\n", lines.subList(Math.max(0, lines.size() - maxLines), lines.size()));
        } catch (IOException e) {
            return "(no log available)";
        }
    }

    /** The Java runtime running the launcher; {@code javaw} on Windows so no console window opens. */
    private static Path javaExecutable() {
        Path bin = Path.of(System.getProperty("java.home"), "bin");

        if (isWindows()) {
            Path javaw = bin.resolve("javaw.exe");
            return Files.isRegularFile(javaw) ? javaw : bin.resolve("java.exe");
        }

        return bin.resolve("java");
    }

    private static File nullDevice() {
        return new File(isWindows() ? "NUL" : "/dev/null");
    }

    private static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase().contains("win");
    }
}
