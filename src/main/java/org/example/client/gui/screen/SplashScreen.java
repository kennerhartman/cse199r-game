package org.example.client.gui.screen;

import org.example.client.Client;
import org.example.client.gui.GuiGraphics;
import org.example.util.Identifier;
import org.example.client.texture.UploadedTexture;

import com.raylib.Colors;
import com.raylib.Raylib;
import java.util.Random;

public class SplashScreen extends Screen {

    // Duration of the mandatory loading period
    private static final float MINIMUM_DURATION = 6.0f;

    // Duration of the title fade-in
    private static final float FADE_DURATION = 1.0f;

    private static final Identifier SWORD_TEXTURE =
            Identifier.ofDefault("gui/sword_loading.png");

    private static final int SWORD_WIDTH = 300;

    private static final String[] LOADING_MESSAGES = {
            "Sharpening swords...",
            "Arming trolls...",
            "Gathering supplies...",
            "Dampening bog...",
            "Awaiting your destiny...",
            "Negotiating with the shopkeeper...",
            "Polishing questionable armor...",
            "Convincing enemies to wait...",
            "Blaming the cards..."
    };

    private static final float MIN_MESSAGE_DURATION = 0.5f;
    private static final float MAX_MESSAGE_DURATION = 1.5f;

    private final Random random = new Random();

    private int currentMessageIndex = -1;
    private float messageTimer = 0.0f;
    private float messageDuration = 0.0f;

    private float elapsedTime = 0.0f;
    private boolean readyToContinue = false;
    private boolean continueRequested = false;

    public SplashScreen(Client client) {
        super(client);
    }

    @Override
    public void init() {
        UploadedTexture sword =
                this.client.textureAtlas.getTexture(SWORD_TEXTURE);

        Raylib.SetTextureFilter(
                sword.texture(),
                Raylib.TEXTURE_FILTER_BILINEAR
        );
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY) {

        // Transition after input handling has finished
        if (continueRequested) {
            this.client.gui.setScreen(new MainMenuScreen(this.client));
            return;
        }

        // Update the timer
        elapsedTime += Raylib.GetFrameTime();

        readyToContinue = elapsedTime >= MINIMUM_DURATION;

        // Draw the background
        graphics.rectangle(
                0, 0, this.width, this.height,
                Colors.BLACK
        );

        // Calculate title transparency
        float titleAlpha = Math.min(
                elapsedTime / FADE_DURATION, 1.0f
        );

        // Draw the game title
        drawCenteredText(
                graphics,
                "HERO OF THE DRAW",
                this.height / 2 - 100,
                48,
                Raylib.Fade(Colors.WHITE, titleAlpha)
        );

        // Always render the sword, even after loading finishes
        renderLoadingSword(graphics);

        if (!readyToContinue) {

            messageTimer += Raylib.GetFrameTime();

            // Select a new message when the current one expires
            if (currentMessageIndex == -1
                    || messageTimer >= messageDuration) {
                selectNextMessage();
            }

            drawCenteredText(
                    graphics,
                    LOADING_MESSAGES[currentMessageIndex],
                    this.height / 2 + 75,
                    18,
                    Colors.LIGHTGRAY
            );

        } else {
            renderContinuePrompt(graphics);
        }
    }

    private void renderLoadingSword(GuiGraphics graphics) {

        // Retrieve the sword texture
        UploadedTexture uploadedTexture =
                this.client.textureAtlas.getTexture(SWORD_TEXTURE);

        Raylib.Texture texture = uploadedTexture.texture();

        int sourceWidth = texture.width();
        int sourceHeight = texture.height();

        // Calculate dimensions after rotation
        int swordWidth = SWORD_WIDTH;
        int swordHeight = Math.max(1, Math.round(
                (float) sourceWidth / sourceHeight * swordWidth
        ));

        // Position the horizontal sword
        int swordX = (this.width - swordWidth) / 2;
        int swordY = this.height / 2 - swordHeight / 2;

        // Calculate loading progress
        float progress = Math.min(
                elapsedTime / MINIMUM_DURATION, 1.0f
        );

        // Draw the entire sword with a dark tint
        Raylib.DrawTexturePro(
                texture,
                new Raylib.Rectangle()
                        .x(0)
                        .y(0)
                        .width(sourceWidth)
                        .height(sourceHeight),
                new Raylib.Rectangle()
                        .x(swordX + swordWidth)
                        .y(swordY)
                        .width(swordHeight)
                        .height(swordWidth),
                new Raylib.Vector2().x(0).y(0),
                90.0f,
                Colors.DARKGRAY
        );

        // Draw the illuminated portion
        // Calculate the number of source pixels to illuminate
        int filledWidth = Math.round(swordWidth * progress);

        float filledPixels = (float) filledWidth
                / swordWidth * sourceHeight;

// Draw the illuminated portion
        if (filledWidth > 0) {

            Raylib.DrawTexturePro(
                    texture,
                    new Raylib.Rectangle()
                            .x(0)
                            .y(sourceHeight - filledPixels)
                            .width(sourceWidth)
                            .height(filledPixels),
                    new Raylib.Rectangle()
                            .x(swordX + filledWidth)
                            .y(swordY)
                            .width(swordHeight)
                            .height(filledWidth),
                    new Raylib.Vector2().x(0).y(0),
                    90.0f,
                    Colors.WHITE
            );
        }
    }

    private void renderContinuePrompt(GuiGraphics graphics) {

        // Gently pulse the prompt's transparency
        float alpha = 0.7f + 0.3f *
                (float) Math.sin(
                        (elapsedTime - MINIMUM_DURATION) * 3.0f
                );

        drawCenteredText(
                graphics,
                "Press any key or click to continue",
                this.height /2 + 75,
                20,
                Raylib.Fade(Colors.WHITE, alpha)
        );
    }

    private void drawCenteredText(
            GuiGraphics graphics,
            String text,
            int y,
            int fontSize,
            Raylib.Color color
    ) {
        int textWidth = Raylib.MeasureText(text, fontSize);
        int x = (this.width - textWidth) / 2;

        graphics.text(text, x, y, fontSize, color);
    }

    @Override
    public void keyPressed(int keyCode) {
        if (readyToContinue && Raylib.IsKeyPressed(keyCode)) {
            continueRequested = true;
        }
    }

    @Override
    public boolean mouseClicked(int mouseX, int mouseY) {
        if (readyToContinue) {
            continueRequested = true;
        }

        // Consume all clicks, even during loading
        return true;
    }

    private void selectNextMessage() {

        int nextIndex;

        // Pick a random message without repeating the current one
        do {
            nextIndex = random.nextInt(LOADING_MESSAGES.length);
        } while (nextIndex == currentMessageIndex
                && LOADING_MESSAGES.length > 1);

        currentMessageIndex = nextIndex;

        // Generate a random duration within the allowed range
        messageDuration = MIN_MESSAGE_DURATION
                + random.nextFloat()
                * (MAX_MESSAGE_DURATION - MIN_MESSAGE_DURATION);

        messageTimer = 0.0f;
    }
}