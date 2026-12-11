package org.example.client;

import static com.raylib.Raylib.FLAG_WINDOW_RESIZABLE;
import static com.raylib.Raylib.KEY_NULL;

import com.raylib.Raylib;
//Pseudo game imports
import org.example.core.registries.Registries;
import org.example.core.resource.GameResources;

import java.io.IOException;

public class Main {
    static void main(String[] args) {
        Raylib.InitWindow(850, 500, "Hero of the Draw");
        Raylib.SetWindowState(FLAG_WINDOW_RESIZABLE);
        Raylib.SetTargetFPS(60);
        Raylib.SetExitKey(KEY_NULL);

        try {
            loadIcon();
        } catch (IOException e) {
            e.printStackTrace();
        }

        Registries.load();

        Client client = new Client();

        while (!Raylib.WindowShouldClose()) {
            client.run();

            if (!client.isRunning()) {
                break;
            }
        }

        client.close();
        Raylib.CloseWindow();
    }

    private static void loadIcon() throws IOException {
        byte[] iconBytes = GameResources.readBytes("icon.png");

        if (iconBytes != null) {
            Raylib.Image icon = Raylib.LoadImageFromMemory(".png", iconBytes, iconBytes.length);
            Raylib.SetWindowIcon(icon);
            Raylib.UnloadImage(icon);
        } else {
            System.err.println("[Main] icon.png not found; using the default window icon.");
        }
    }
}
