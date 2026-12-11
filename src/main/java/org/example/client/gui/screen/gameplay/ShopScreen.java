package org.example.client.gui.screen.gameplay;

import java.util.List;

import org.example.loop.card.Card;
import org.example.loop.card.CardStorage;
import org.example.client.Client;
import org.example.client.audio.MusicManager;
import org.example.client.audio.SoundManager.SoundType;
import org.example.client.gui.GuiGraphics;
import org.example.client.gui.element.Element;
import org.example.client.gui.widgets.ButtonWidget;
import org.example.client.gui.widgets.PileWidget;
import org.example.client.gui.widgets.ShopCardWidget;
import org.example.client.texture.CharacterAnimationFactory;
import org.example.client.texture.CharacterAnimator;

import com.raylib.Colors;
import com.raylib.Raylib;

public class ShopScreen extends EncounterScreen {
    private static final int CARD_MAX_WIDTH = 90;
    private static final int CARD_HEIGHT = 150;
    private static final int CARD_SPACING = 16;
    private static final int PILE_WIDTH = 90;

    private static final int PLAYER_CENTER_X = 160;
    private static final int PLAYER_FEET_Y = 180;
    private static final float SPRITE_SCALE = 4f;
    private static final int SPRITE_FEET_X = 50;
    private static final int SPRITE_FEET_Y = 60;

    private static final int DETAILS_X = 300;
    private static final int DETAILS_Y = 90;
    private static final int DETAILS_HEIGHT = 180;

    private static final long MESSAGE_TIME_MS = 2000;

    private final CardStorage shop;
    private final CharacterAnimator playerAnimator;

    private String message = null;
    private Raylib.Color messageColor = Colors.WHITE;
    private long messageTime = 0L;

    public ShopScreen(Client client) {
        super(client);

        this.shop = this.client.cardStorage;
        this.playerAnimator = CharacterAnimationFactory.create(client.spriteManager, this.player.getSpriteId());
    }

    @Override
    public void init() {
        this.client.musicManager.enterContext(MusicManager.MusicContext.SHOP);

        List<Card> cards = this.shop.getStoreCards();
        int count = cards.size();

        int sideSpace = PILE_WIDTH + CARD_SPACING * 3;
        int available = this.width - 2 * sideSpace;
        int cardWidth = count == 0 ? CARD_MAX_WIDTH : Math.min(CARD_MAX_WIDTH, (available - CARD_SPACING * (count - 1)) / count);

        int totalRowWidth = count * cardWidth + Math.max(0, count - 1) * CARD_SPACING;
        int startX = (this.width - totalRowWidth) / 2;
        int cardY = this.height - 160;

        this.addElement(new PileWidget("Deck", this.deckSize(), CARD_SPACING, cardY, PILE_WIDTH, CARD_HEIGHT));

        for (int i = 0; i < count; i++) {
            Card card = cards.get(i);

            this.addElement(
                    new ShopCardWidget(
                            card,
                            startX + i * (cardWidth + CARD_SPACING),
                            cardY,
                            cardWidth,
                            CARD_HEIGHT,
                            card.getPrice() <= this.player.getCurrency(),
                            () -> this.buy(card)
                    )
            );
        }

        this.addElement(new ButtonWidget("Leave", this.width - 130, this.panelY() - 44, 120, 36, this::leave));
    }

    private int panelY() {
        return (int) (this.height / 1.5);
    }

    private int deckSize() {
        return this.player.getDeck().getDrawPile().size() + this.player.getDeck().getHand().size() + this.player.getDeck().getDiscardPile().size();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY) {
        this.playerAnimator.update(Raylib.GetFrameTime());

        this.renderBackground(graphics);
        this.renderHeader(graphics);
        this.renderPlayer(graphics);
        this.renderElements(graphics, mouseX, mouseY);
        this.renderDetails(graphics);
        this.renderMessage(graphics);
    }

    @Override
    public void renderBackground(GuiGraphics graphics) {
        graphics.rectangle(0, 0, this.width, this.height, Raylib.Fade(Colors.BLACK, 0.85f));

        int panelY = this.panelY();
        graphics.rectangle(0, panelY, this.width, this.height - panelY, Colors.BEIGE);
    }

    private void renderHeader(GuiGraphics graphics) {
        this.centeredText(graphics, "Shop", this.width / 2, 20, 24, Colors.WHITE);
        this.centeredText(graphics, "Coins: " + this.player.getCurrency(), this.width / 2, 56, 18, Colors.GOLD);
    }

    private void renderPlayer(GuiGraphics graphics) {
        this.centeredText(graphics, this.player.getName(), PLAYER_CENTER_X, 52, 18, Colors.WHITE);

        this.playerAnimator.render(
                PLAYER_CENTER_X - (int) (SPRITE_FEET_X * SPRITE_SCALE),
                PLAYER_FEET_Y - (int) (SPRITE_FEET_Y * SPRITE_SCALE),
                SPRITE_SCALE
        );

        String health = String.format("HP %d / %d", this.player.getCurrentHealth(), this.player.getMaxHealth());
        String stats = String.format(
                "ATK %d  SPD %d  STR %d",
                this.player.getStat("ATTACK"),
                this.player.getStat("SPEED"),
                this.player.getStat("STRENGTH")
        );

        this.centeredText(graphics, health, PLAYER_CENTER_X, PLAYER_FEET_Y + 12, 14, Colors.GREEN);
        this.centeredText(graphics, stats, PLAYER_CENTER_X, PLAYER_FEET_Y + 34, 14, Colors.LIGHTGRAY);
    }

    private void renderDetails(GuiGraphics graphics) {
        int detailsWidth = this.width - DETAILS_X - 40;
        int centerX = DETAILS_X + detailsWidth / 2;
        int centerY = DETAILS_Y + DETAILS_HEIGHT / 2;

        graphics.rectangle(DETAILS_X, DETAILS_Y, detailsWidth, DETAILS_HEIGHT, Raylib.Fade(Colors.DARKGRAY, 0.4f));

        Card card = this.hoveredCard();

        if (card == null) {
            String hint = this.shop.getStoreCards().isEmpty() ? "Sold out!" : "Hover over a card to see what it does. Click to buy.";

            this.centeredText(graphics, hint, centerX, centerY - 8, 16, Colors.LIGHTGRAY);
            return;
        }

        this.centeredText(graphics, card.getName(), centerX, DETAILS_Y + 20, 24, Colors.WHITE);
        this.centeredText(graphics, card.getType().name(), centerX, DETAILS_Y + 50, 12, Colors.LIGHTGRAY);

        String description = card.getDescription();

        if (description != null && !description.isEmpty()) {
            int lineY = DETAILS_Y + 80;

            for (String line : graphics.wrap(description, 16, detailsWidth - 40)) {
                this.centeredText(graphics, line, centerX, lineY, 16, Colors.WHITE);
                lineY += 20;
            }
        }

        int missing = card.getPrice() - this.player.getCurrency();

        if (missing > 0) {
            String text = "Need " + missing + " more coin" + (missing == 1 ? "" : "s");
            this.centeredText(graphics, text, centerX, DETAILS_Y + DETAILS_HEIGHT - 28, 16, Colors.RED);
        } else {
            this.centeredText(graphics, "Click to buy", centerX, DETAILS_Y + DETAILS_HEIGHT - 28, 16, Colors.GOLD);
        }
    }

    private void renderMessage(GuiGraphics graphics) {
        if (this.message == null) {
            return;
        }

        if (System.currentTimeMillis() - this.messageTime >= MESSAGE_TIME_MS) {
            this.message = null;
            return;
        }

        this.centeredText(graphics, this.message, this.width / 2, this.panelY() - 36, 18, this.messageColor);
    }

    private Card hoveredCard() {
        for (Element element : this.elements) {
            if (element instanceof ShopCardWidget widget && widget.isHovered()) {
                return widget.getCard();
            }
        }

        return null;
    }

    @Override
    public void keyPressed(int keyCode) {
        if (keyCode == Raylib.KEY_ESCAPE) {
            this.leave();

            return;
        }

        super.keyPressed(keyCode);
    }

    private void buy(Card card) {
        if (!this.player.spendCurrency(card.getPrice())) {
            this.showMessage("Not enough coins!", Colors.RED);

            return;
        }

        this.player.getDeck().addCard(card);
        this.shop.getStoreCards().remove(card);

        this.client.soundManager.play(SoundType.PURCHASE);
        this.showMessage("Bought " + card.getName() + "!", Colors.GREEN);

        this.clearElements();
        this.init();
    }

    private void leave() {
        this.client.gui.setScreen(new GameScreen(this.client));
    }

    private void showMessage(String text, Raylib.Color color) {
        this.message = text;
        this.messageColor = color;
        this.messageTime = System.currentTimeMillis();
    }

    private void centeredText(GuiGraphics graphics, String text, int centerX, int y, int fontSize, Raylib.Color color) {
        graphics.text(text, centerX - Raylib.MeasureText(text, fontSize) / 2, y, fontSize, color);
    }
}
