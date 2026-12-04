package org.example.client.gui.screen;

import java.awt.event.KeyEvent;

import org.example.Character.GameSaveData;
import org.example.Character.PlayerCharacter;
import org.example.GameLoop.LoadSystem;
import org.example.GameLoop.SaveSystem;
import org.example.card.CardStorage;
import org.example.client.Client;
import org.example.client.audio.MusicManager;
import org.example.client.audio.MusicManager.MusicType;
import org.example.client.gui.GuiGraphics;
import org.example.client.gui.screen.gameplay.GameScreen;
import org.example.client.gui.screen.gameplay.ShopScreen;
import org.example.client.gui.screen.overlay.ConfirmationOverlay;
import org.example.client.gui.transition.FadeOutTransition;
import org.example.client.gui.widgets.ButtonWidget;
import org.example.client.map.MapInputHandler;
import org.example.client.map.MapView;
import org.example.client.map.renderer.MapCamera;
import org.example.client.map.renderer.MapRenderer;
import org.example.map.MapManager;
import org.example.util.Identifier;
import org.jetbrains.annotations.Nullable;

import com.raylib.Colors;
import com.raylib.Raylib;

public class LoadSaveSlotScreen extends Screen {
    private @Nullable final GameSaveData saveData;

    public LoadSaveSlotScreen(Client client, @Nullable GameSaveData saveData) {
        super(client);

        this.saveData = saveData;
    }

    @Override
    public void init() {
        int y = this.height / 2 - 25;

        int widgetWidth = (this.width / 3) - 25;

        int totalSpacing = this.width - (3 * widgetWidth);
        int gap = totalSpacing / 4;

        int saveSlotOneX = gap;
        int saveSlotTwoX = saveSlotOneX + widgetWidth + gap;
        int saveSlotThreeX = saveSlotTwoX + widgetWidth + gap;

        this.addElement(
                new SaveSlotWidget(1, "Save 1", widgetWidth, saveSlotOneX, y, () -> this.saveOrLoadSlot(1))
        );

        this.addElement(
                new SaveSlotWidget(2, "Save 2", widgetWidth, saveSlotTwoX, y, () -> this.saveOrLoadSlot(2))
        );

        this.addElement(
                new SaveSlotWidget(3, "Save 3", widgetWidth, saveSlotThreeX, y, () -> this.saveOrLoadSlot(3))
        );

        this.addElement(
                new ButtonWidget(
                        "X",
                        15,
                        15,
                        50,
                        50,
                        this::onClose
                )
        );

        this.addElement(
                new ButtonWidget(
                        "Settings",
                        75,
                        15,
                        110,
                        40,
                        () -> this.client.gui.setScreen(
                                new SettingsScreen(this.client, this)
                        )
                )
        );
        this.client.musicManager.play(MusicType.MENU);
    }

    @Override
    public void keyPressed(int keyCode) {
        super.keyPressed(keyCode);

        if (keyCode == Raylib.KEY_ESCAPE) {
            this.onClose();
        }
    }

    @Override
    public void onClose() {
        this.client.gui.setScreen(new MainMenuScreen(this.client));
    }

    private void saveOrLoadSlot(int slotNumber) {
        if (this.saveData != null) {
            boolean doesSaveExist = SaveSystem.doesSaveExist("save" + slotNumber);

            if (doesSaveExist) {
                this.client.gui.setScreenOverlay(new ConfirmationOverlay(this.client, this.saveData, slotNumber));
            } else {
                SaveSystem.saveGame(this.saveData, slotNumber);

                this.client.gui.setScreen(new MainMenuScreen(this.client));
            }
        } else {
            GameSaveData save = LoadSystem.loadGame(slotNumber);

            if (save == null) {
                return;
            }

            CardStorage cards = new CardStorage();
            cards.loadDeck();

            this.client.cardStorage = cards;
            PlayerCharacter character = LoadSystem.loadCharacter(cards, save, this.client.player);
            this.client.player.setCharacter(character);

            // TODO: RE-ENABLE
            // this.client.gui.runTransition(new FadeOutTransition(2, () -> this.startGame(LoadSystem.loadMap(save), slotNumber)));

            this.startGame(LoadSystem.loadMap(save), slotNumber);
        }
    }

    private void startGame(MapManager mapManager, int saveSlot) {
        this.client.mapManager = mapManager;

        this.client.currentSaveSlot = saveSlot;

        // TODO: When starting at the Tavern (tile 0), show a scene where an NPC gives an
        //  overview of the game before opening the map. Until that scene exists, every
        //  save goes straight to the map.

        MapView view = new MapView(mapManager);
        MapCamera camera = new MapCamera();

        this.client.mapInput = new MapInputHandler(view, camera);
        this.client.mapRenderer = new MapRenderer(view, camera, this.client.mapInput);

        this.client.gui.setScreenOverlay(null);
        this.client.gui.setScreen(new GameScreen(this.client));
    }


    static class SaveSlotWidget extends ButtonWidget {
        private final int saveSlot;

        private boolean doesSaveExist;

        public SaveSlotWidget(int saveSlot, String text, int width, int x, int y, Runnable action) {
            super(text, x, y, width, 75, action);

            this.saveSlot = saveSlot;
            this.doesSaveExist = SaveSystem.doesSaveExist("save" + this.saveSlot);
        }

        @Override
        public void extractRenderState(GuiGraphics graphics, int mouseX, int mouseY) {
            super.extractRenderState(graphics, mouseX, mouseY);

            this.doesSaveExist = SaveSystem.doesSaveExist("save" + this.saveSlot);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY) {
            Raylib.Color color = this.isHovered() ? Colors.BLUE : Colors.WHITE;

            graphics.blitNineSliced(
                    GuiGraphics.TexturePipeline.GUI,
                    Identifier.ofDefault("button.png"),
                    this.getX(),
                    this.getY(),
                    this.getWidth(),
                    this.getHeight(),
                    32,
                    16
            );

            int x = this.getX() + (this.getWidth() / 2) - (Raylib.MeasureText(this.getText(), 24) / 2);
            int y = this.getY() + (this.getHeight() / 2) - (24 / 2);

            graphics.text(
                    this.getText(),
                    x,
                    this.doesSaveExist ? y : y - 12,
                    color
            );

            if (!this.doesSaveExist) {
                String subtext = "[empty]";

                int subtextX = this.getX() + (this.getWidth() / 2) - (Raylib.MeasureText(subtext, 16) / 2);

                graphics.text(
                        "[empty]",
                        subtextX,
                        y + 15,
                        16,
                        color
                );
            }
        }
    }
}
