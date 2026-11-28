package org.example.client.gui.widgets;

import org.example.client.gui.GuiGraphics;
import org.example.util.Identifier;

import com.raylib.Colors;

public class PileWidget extends AbstractWidget {
    private final String label;
    private final int count;

    public PileWidget(String label, int count, int x, int y, int width, int height) {
        super(x, y, width, height);

        this.label = label;
        this.count = count;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = this.getX();
        int y = this.getY();
        int width = this.getWidth();
        int height = this.getHeight();

        graphics.blitNineSliced(
                GuiGraphics.TexturePipeline.GUI,
                Identifier.ofDefault("button.png"),
                x,
                y,
                width,
                height,
                32,
                16
        );

        graphics.text(
                this.label,
                x + width / 2 - GuiGraphics.getTextWidth(this.label, 16) / 2,
                y + height / 2 - 24,
                16,
                Colors.WHITE
        );

        String amount = String.valueOf(this.count);

        graphics.text(
                amount,
                x + width / 2 - GuiGraphics.getTextWidth(amount, 28) / 2,
                y + height / 2,
                28,
                Colors.WHITE
        );
    }
}