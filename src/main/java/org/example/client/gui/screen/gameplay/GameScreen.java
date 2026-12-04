package org.example.client.gui.screen.gameplay;

import org.example.client.Client;
import org.example.client.audio.MusicManager;
import org.example.client.gui.screen.Screen;

import com.raylib.Raylib;

public class GameScreen extends Screen {
    public GameScreen(Client client) {
        super(client);
    }

    @Override
    public void init() {
        this.client.musicManager.enterContext(MusicManager.MusicContext.MAP);
    }

    @Override
    public boolean allowsMapInput() {
        return true;
    }

    @Override
    public void keyPressed(int keyCode) {
        if (keyCode == Raylib.KEY_ESCAPE) {
            this.openPauseMenu();

            return;
        }

        super.keyPressed(keyCode);
    }

    private void openPauseMenu() {
        this.client.gui.setScreen(new PauseScreen(this.client));
    }
}
