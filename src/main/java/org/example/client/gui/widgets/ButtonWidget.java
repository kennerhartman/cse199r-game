package org.example.client.gui.widgets;

import org.example.client.Client;
import org.example.client.audio.SoundManager.SoundType;
import org.example.client.gui.GuiGraphics;
import org.example.util.Identifier;

import com.raylib.Colors;
import com.raylib.Raylib;

public class ButtonWidget extends AbstractWidget{
    private final Runnable action;
    private final String text;

    public ButtonWidget(String text, int x, int y, int width, int height, Runnable action) {
        super(x, y, width, height);

        this.action = action;
        this.text = text;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.blitNineSliced(
                GuiGraphics.TexturePipeline.GUI,
                Identifier.ofDefault("button.png"),
                this.x,
                this.y,
                this.getWidth(),
                this.getHeight(),
                32,
                16
        );

        Raylib.Color color = this.isHovered() ? Colors.BLUE : Colors.WHITE;

        int x = this.getX() + (this.width / 2) - (Raylib.MeasureText(this.text, 24) / 2);
        int y = this.getY() + (this.height / 2) - (24 / 2);

        graphics.text(
                this.text,
                x,
                y,
                color
        );
    }

    @Override
    public void onClick(int mouseX, int mouseY) {
        Client client = Client.getInstance();

        if (client != null) {
            client.soundManager.play(SoundType.BUTTON_CLICK);
        }

        this.action.run();
    }

    public String getText() {
        return this.text;
    }
}
