package org.example.client.gui.widgets;

import org.example.loop.card.Card;
import org.example.client.gui.GuiGraphics;

import com.raylib.Colors;
import com.raylib.Raylib;

public class ShopCardWidget extends HandCardWidget {
    private final boolean affordable;

    public ShopCardWidget(Card card, int x, int y, int width, int height, boolean affordable, Runnable action) {
        super(card, x, y, width, height, 0, false, action);

        this.affordable = affordable;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY) {
        super.render(graphics, mouseX, mouseY);

        int x = this.getX();
        int y = this.getY();
        int width = this.getWidth();
        int height = this.getHeight();

        if (!this.affordable) {
            graphics.rectangle(x, y, width, height, Raylib.Fade(Colors.BLACK, 0.5f));
        } else if (this.isHovered()) {
            Raylib.DrawRectangleLinesEx(new Raylib.Rectangle().x(x).y(y).width(width).height(height), 3, Colors.GOLD);
        }

        int price = this.getCard().getPrice();
        String label = price + (price == 1 ? " coin" : " coins");

        graphics.text(label, x + width / 2 - Raylib.MeasureText(label, 12) / 2, y + 9, 12, this.affordable ? Colors.GOLD : Colors.RED);
    }
}
