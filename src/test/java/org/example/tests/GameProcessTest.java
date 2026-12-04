package org.example.tests;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.List;

import org.example.launcher.GameProcess;
import org.junit.jupiter.api.Test;

class GameProcessTest {
    @Test
    void macOsStartsOnFirstThread() {
        assertEquals(List.of("--enable-native-access=ALL-UNNAMED", "-XstartOnFirstThread"),
                GameProcess.jvmArguments("Mac OS X"));
    }

    @Test
    void windowsAndLinuxDoNotGetMacOnlyFlag() {
        // -XstartOnFirstThread is not a valid option outside macOS and would stop the JVM from starting.
        assertEquals(List.of("--enable-native-access=ALL-UNNAMED"), GameProcess.jvmArguments("Windows 11"));
        assertEquals(List.of("--enable-native-access=ALL-UNNAMED"), GameProcess.jvmArguments("Linux"));
    }

    @Test
    void commandRunsTheGameMainClassFromTheJar() {
        Path jar = Path.of("Hero Of The Draw", "HeroOfTheDraw.jar").toAbsolutePath();
        List<String> command = GameProcess.command(jar);

        assertTrue(command.getFirst().contains("java"));
        // Not -jar: the manifest's Main-Class has been wrong in released jars.
        assertEquals(List.of("-cp", jar.toString(), "org.example.client.Main"),
                command.subList(command.size() - 3, command.size()));
    }
}
