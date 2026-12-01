package org.example.client.gui;

import java.util.ArrayList;
import java.util.List;

import org.example.client.Client;
import org.example.client.texture.UploadedTexture;
import org.example.util.Identifier;

import com.raylib.Colors;
import com.raylib.Raylib;

public class GuiGraphics {
    Client client;

    public GuiGraphics(Client client) {
        this.client = client;
    }

    public void text(String text, int x, int y, Raylib.Color color) {
        this.text(text, x, y, 24, color);
    }

    public void text(String text, int x, int y, int fontSize, Raylib.Color color) {
        Raylib.DrawText(text, x, y, fontSize, color);
    }

    public List<String> wrap(String text, int fontSize, int maxWidth) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();

        for (String word : text.split(" ")) {
            String candidate = line.isEmpty() ? word : line + " " + word;

            if (Raylib.MeasureText(candidate, fontSize) > maxWidth && !line.isEmpty()) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }

        if (!line.isEmpty()) {
            lines.add(line.toString());
        }

        return lines;
    }

    public static int getTextWidth(String text) {
        return getTextWidth(text, 24);
    }

    public static int getTextHeight(String text) {
        return getTextHeight(text, 24);
    }

    public static int getTextWidth(String text, int fontSize) {
        return (int) Raylib.MeasureTextEx(Client.getInstance().font, text, fontSize, 2).x();
    }

    public static int getTextHeight(String text, int fontSize) {
        return (int) Raylib.MeasureTextEx(Client.getInstance().font, text, fontSize, 2).y();
    }

    public void blit(Identifier id, int x, int y, int width, int height) {
        this.blit(id, x, y, width, height, Colors.WHITE);
    }

    public void blit(Identifier id, int x, int y, int width, int height, int sourceWidth, int sourceHeight) {
        this.blit(id, x, y, width, height, sourceWidth, sourceHeight, Colors.WHITE);
    }

    public void blit(Identifier id, int x, int y, int width, int height, int sourceWidth, int sourceHeight, Raylib.Color color) {
        UploadedTexture texture = Client.getInstance().textureAtlas.getTexture(id);

        Raylib.DrawTexturePro(
                texture.texture(),
                new Raylib.Rectangle()
                        .x(0)
                        .y(0)
                        .width(sourceWidth)
                        .height(sourceHeight),
                new Raylib.Rectangle()
                        .x(x)
                        .y(y)
                        .width(width)
                        .height(height),
                new Raylib.Vector2().x(0).y(0),
                0,
                color
        );
    }

    public void blit(Identifier id, int x, int y, int width, int height, Raylib.Color color) {
        UploadedTexture texture = Client.getInstance().textureAtlas.getTexture(id);

        Raylib.DrawTexturePro(
                texture.texture(),
                new Raylib.Rectangle()
                        .x(0)
                        .y(0)
                        .width(width)
                        .height(height),
                new Raylib.Rectangle()
                        .x(x)
                        .y(y)
                        .width(width)
                        .height(height),
                new Raylib.Vector2().x(0).y(0),
                0,
                color
        );
    }

    public void blitNineSliced(TexturePipeline pipeline, Identifier id, int x, int y, int width, int height, int textureWidth, int textureHeight) {
        UploadedTexture texture;

        if (pipeline == TexturePipeline.GUI) {
            Identifier guiTexture = Identifier.of(id.namespace, "gui/widget/" + id.path);

            texture = Client.getInstance().textureAtlas.getTexture(guiTexture);
        } else {
            texture = Client.getInstance().textureAtlas.getTexture(id);
        }

        int srcW, srcH, cLeft, cTop, cRight, cBottom, textureScale;

        if (texture.metadata() != null) {
            srcW = texture.metadata().width();
            srcH = texture.metadata().height();
            cLeft = texture.metadata().corner();
            cTop = texture.metadata().corner();
            cRight = texture.metadata().corner();
            cBottom = texture.metadata().corner();
            textureScale = texture.metadata().scale();
        } else {
            srcW = textureWidth;
            srcH = textureHeight;
            cLeft = 4;
            cTop = 4;
            cRight = 4;
            cBottom = 4;
            textureScale = 1;
        }

        int outLeft = Math.round(cLeft * textureScale);
        int outTop = Math.round(cTop * textureScale);
        int outRight = Math.round(cRight * textureScale);
        int outBottom = Math.round(cBottom * textureScale);

        float[] srcX = { 0, cLeft, srcW - cRight, srcW };
        float[] dstX = { x, x + outLeft, x + width - outRight, x + width };

        float[] srcY = { 0, cTop, srcH - cBottom, srcH };
        float[] dstY = { y, y + outTop, y + height - outBottom, y + height };

        Raylib.Vector2 origin = new Raylib.Vector2().x(0).y(0);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                Raylib.Rectangle srcRec = new Raylib.Rectangle()
                        .x(srcX[col])
                        .y(srcY[row])
                        .width(srcX[col + 1] - srcX[col])
                        .height(srcY[row + 1] - srcY[row]);

                Raylib.Rectangle dstRec = new Raylib.Rectangle()
                        .x(dstX[col])
                        .y(dstY[row])
                        .width(dstX[col + 1] - dstX[col])
                        .height(dstY[row + 1] - dstY[row]);

                if (srcRec.width() > 0 && srcRec.height() > 0 && dstRec.width() > 0 && dstRec.height() > 0) {
                    Raylib.DrawTexturePro(texture.texture(), srcRec, dstRec, origin, 0.0f, Colors.WHITE);
                }
            }
        }
    }

    private final Raylib.Vector2 lineStart = new Raylib.Vector2();
    private final Raylib.Vector2 lineEnd = new Raylib.Vector2();

    public void border(int x, int y, int width, int height) {
        this.lineStart.x(x).y(y);
        this.lineEnd.x(x).y(y + height);

        Raylib.DrawLineEx(
                this.lineStart.x(x).y(y),
                this.lineEnd.x(x).y(y + height),
                3,
                Colors.WHITE
        );

        this.lineStart.x(x).y(y);
        this.lineEnd.x(x + width).y(y);

        Raylib.DrawLineEx(
                this.lineStart,
                this.lineEnd,
                3,
                Colors.WHITE
        );

        this.lineStart.x(x + width).y(y);
        this.lineEnd.x(x + width).y(y + height);

        Raylib.DrawLineEx(
                this.lineStart,
                this.lineEnd,
                3,
                Colors.WHITE
        );

        this.lineStart.x(x).y(y + height);
        this.lineEnd.x(x + width).y(y + height);

        Raylib.DrawLineEx(
                this.lineStart,
                this.lineEnd,
                3,
                Colors.WHITE
        );
    }

    public void rectangle(int x, int y, int width, int height, Raylib.Color color) {
        Raylib.DrawRectangle(x, y, width, height, color);
    }

    public enum TexturePipeline {
        GUI,
        MAP
    }
}
