package org.example.client.gui.widgets;

import java.util.List;

import org.example.loop.card.Card;
import org.example.client.gui.GuiGraphics;
import org.example.util.Identifier;

import com.raylib.Colors;
import com.raylib.Raylib;

public class HandCardWidget extends AbstractWidget {
    private final Card card;
    private final int queueOrder;
    private final boolean discardMode;
    private final Runnable action;

    public HandCardWidget(Card card, int x, int y, int width, int height, int queueOrder, boolean discardMode, Runnable action) {
        super(x, y, width, height);

        this.card = card;
        this.queueOrder = queueOrder;
        this.discardMode = discardMode;
        this.action = action;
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

        if (this.queueOrder > 0) {
            Raylib.DrawRectangleLinesEx(new Raylib.Rectangle().x(x).y(y).width(width).height(height), 3, Colors.GOLD);

            String badge = String.valueOf(this.queueOrder);

            graphics.rectangle(x + width - 20, y + 4, 16, 16, Colors.GOLD);
            graphics.text(badge, x + width - 12 - Raylib.MeasureText(badge, 14) / 2, y + 5, 14, Colors.BLACK);
        }

        Raylib.Color textColor;

        if (this.isHovered()) {
            textColor = this.discardMode ? Colors.RED : Colors.BLUE;
        } else {
            textColor = Colors.WHITE;
        }

        List<String> nameLines = graphics.wrap(this.card.getName(), 14, width - 12);
        int lineY = y + 26;

        for (String line : nameLines) {
            graphics.text(line, x + width / 2 - Raylib.MeasureText(line, 14) / 2, lineY, 14, textColor);
            lineY += 16;
        }

        String effect = String.format("%+d %s", this.card.getBonus(), statLabel(this.card.getStat()));
        graphics.text(effect, x + width / 2 - Raylib.MeasureText(effect, 16) / 2, y + height / 2 + 10, 16, Colors.GOLD);

        String type = this.card.getType().name();
        graphics.text(type, x + width / 2 - Raylib.MeasureText(type, 10) / 2, y + height - 22, 10, Colors.LIGHTGRAY);
    }

    private static String statLabel(Card.CardStat stat) {
        if (stat == null) {
            return "";
        }

        return switch (stat) {
            case ATTACK -> "ATK";
            case HEALTH -> "HP";
            case SPEED -> "SPD";
            case STRENGTH -> "STR";
        };
    }

    @Override
    public void onClick(int mouseX, int mouseY) {
        this.action.run();
    }

    public Card getCard() {
        return this.card;
    }
}