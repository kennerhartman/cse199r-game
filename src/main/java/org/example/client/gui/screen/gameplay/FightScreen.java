package org.example.client.gui.screen.gameplay;

import java.util.ArrayList;
import java.util.List;

import org.example.GameLoop.Combat;
import org.example.GameLoop.CombatAction;
import org.example.GameLoop.CombatEvent;
import org.example.GameLoop.CombatEventType;
import org.example.GameLoop.CombatState;
import org.example.card.Card;
import org.example.client.Client;
import org.example.client.audio.MusicManager;
import org.example.client.gui.GuiGraphics;
import org.example.client.gui.screen.MainMenuScreen;
import org.example.client.gui.widgets.AbstractWidget;
import org.example.client.gui.widgets.ButtonWidget;
import org.example.client.gui.widgets.HandCardWidget;
import org.example.client.gui.widgets.PileWidget;
import org.example.client.texture.AnimationType;
import org.example.client.texture.CharacterAnimationFactory;
import org.example.client.texture.CharacterAnimator;
import org.example.enemies.Enemy;
import org.example.map.Encounter;
import org.example.map.MapNode;
import org.example.util.Identifier;

import com.raylib.Colors;
import com.raylib.Raylib;

public class FightScreen extends EncounterScreen {
    private static final int CARD_MAX_WIDTH = 90;
    private static final int CARD_HEIGHT = 150;
    private static final int CARD_SPACING = 16;
    private static final int PILE_WIDTH = 90;

    private static final float EVENT_INTERVAL = 0.6f;
    /** Longer than the longest attack animation, so the enemy's hit doesn't cut it off. */
    private static final float PLAYER_ATTACK_INTERVAL = 0.8f;
    private static final float FLOAT_LIFETIME = 1.0f;
    private static final float HIT_FLASH_TIME = 0.25f;

    private final Combat combat;
    private final Enemy enemy;
    private final int enemyMaxHealth;
    private final CharacterAnimator playerAnimator;

    private int shownPlayerHp;
    private int shownEnemyHp;
    private float playerHitTimer = 0f;
    private float enemyHitTimer = 0f;

    private final List<PendingEvent> pendingEvents = new ArrayList<>();
    private final List<FloatingText> floatingTexts = new ArrayList<>();
    private boolean rebuildWhenIdle = false;

    private String message = null;
    private long messageTime = 0L;

    private int boxY;
    private int playerBoxX;
    private int enemyBoxX;
    private static final int BOX_SIZE = 100;

    private static final float SPRITE_SCALE = 4f;
    /** Where the character's feet are inside a 100x100 sprite frame. */
    private static final int SPRITE_FEET_X = 50;
    private static final int SPRITE_FEET_Y = 60;

    public FightScreen(Client client, Encounter encounter) {
        super(client, encounter);

        if (!encounter.hasStarted()) {
            encounter.startEncounter();
        }

        this.combat = encounter.getCombat();
        this.enemy = this.combat.getEnemies().getFirst();

        this.shownPlayerHp = this.player.getCurrentHealth();
        this.shownEnemyHp = this.enemy.getHealth();
        this.enemyMaxHealth = this.enemy.getHealth();

        this.playerAnimator = CharacterAnimationFactory.create(client.spriteManager, this.player.spriteId);
    }

    @Override
    public void init() {
        this.client.musicManager.enterContext(MusicManager.MusicContext.COMBAT);
        int panelY = this.panelY();

        this.boxY = 80;
        this.playerBoxX = 110;
        this.enemyBoxX = this.width - 110 - BOX_SIZE;

        CombatState state = this.combat.getState();

        if (state == CombatState.VICTORY) {
            this.addElement(
                    new ButtonWidget(
                            "Continue",
                            this.width / 2 - 80,
                            this.height / 2 + 30,
                            160,
                            44,
                            this::won
                    )
            );

            return;

        }

        if (state == CombatState.DEFEAT) {
            this.addElement(
                    new ButtonWidget(
                            "Main Menu",
                            this.width / 2 - 80,
                            this.height / 2 + 30,
                            160,
                            44,
                            this::exitToMainMenu
                    )
            );

            return;
        }

        List<Card> hand = this.player.deck.hand;
        int count = hand.size();

        int sideSpace = PILE_WIDTH + CARD_SPACING * 2;
        int available = this.width - 2 * sideSpace - 2 * CARD_SPACING;
        int cardWidth = count == 0 ? CARD_MAX_WIDTH : Math.min(CARD_MAX_WIDTH, (available - CARD_SPACING * (count - 1)) / count);

        int totalRowWidth = count * cardWidth + Math.max(0, count - 1) * CARD_SPACING;
        int startX = (this.width - totalRowWidth) / 2;
        int cardY = this.height - 160;

        this.addElement(new PileWidget("Draw", this.player.deck.drawPile.size(),
                startX - CARD_SPACING * 2 - PILE_WIDTH, cardY, PILE_WIDTH, CARD_HEIGHT));

        List<CombatAction> queue = this.combat.getQueuedActions();

        for (int i = 0; i < count; i++) {
            Card card = hand.get(i);
            int order = queueOrderOf(queue, card);
            int cardX = startX + i * (cardWidth + CARD_SPACING);

            this.addElement(
                new HandCardWidget(
                    card,
                    cardX,
                    order > 0 ? cardY - 14 : cardY,
                    cardWidth,
                    CARD_HEIGHT,
                    order,
                    state == CombatState.DISCARDING,
                    () -> this.onCardClicked(card)
            ));
        }

        this.addElement(
                new PileWidget(
                        "Discard",
                        this.player.deck.discard.size(),
                        startX + totalRowWidth + CARD_SPACING * 2,
                        cardY,
                        PILE_WIDTH,
                        CARD_HEIGHT
                )
        );

        if (state == CombatState.PLAYER_TURN) {
            int buttonY = panelY - 44;

            this.addElement(new ButtonWidget("Undo", this.width - 250, buttonY, 110, 36, this::undo));
            this.addElement(new ButtonWidget("End Turn", this.width - 130, buttonY, 120, 36, this::endTurn));
        }
    }

    private int panelY() {
        return (int) (this.height / 1.5);
    }

    private void rebuild() {
        this.clearElements();
        this.init();
    }

    private void onCardClicked(Card card) {
        switch (this.combat.getState()) {
            case PLAYER_TURN -> this.toggleQueued(card);
            case DISCARDING -> {
                if (!this.combat.discardCard(this.player, card)) {
                    this.showMessage("Can't discard that card.");
                }
            }
            default -> { }
        }

        this.rebuild();
    }

    private void toggleQueued(Card card) {
        List<CombatAction> queue = this.combat.getQueuedActions();

        int order = queueOrderOf(queue, card);

        if (order > 0) {
            switch (this.combat.unqueueAction(queue.get(order - 1))) {
                case OK -> {}
                case NOT_ALLOWED -> this.showMessage("Can't unqueue that card.");
                case DRAWN_CARD_QUEUED -> this.showMessage("Unqueue the cards this drew first.");
                case ACTIONS_EXCEEDED -> this.showMessage("Unqueue other cards first - this card's extra actions are in use.");
            }

            return;
        }

        boolean queued = this.combat.queueAction(new CombatAction(this.player, card, this.currentTarget()));

        if (!queued) {
            if (this.combat.getQueuedActionCount(this.player) >= this.combat.getAvailableActions(this.player)) {
                this.showMessage("No actions left this turn.");
            } else {
                this.showMessage("Can't play that card.");
            }
        }
    }

    private void undo() {
        if (!this.combat.undoLastAction()) {
            this.showMessage("Nothing to undo.");
        }

        this.rebuild();
    }

    private void endTurn() {
        if (this.combat.getState() != CombatState.PLAYER_TURN) {
            return;
        }

        if (this.combat.getQueuedActionCount(this.player) == 0) {
            this.showMessage("Queue at least one card to attack.");
            return;
        }

        this.combat.endTurn();
        this.queueEventAnimations(this.combat.getLastTurnEvents());

        this.rebuildWhenIdle = true;
    }

    private Enemy currentTarget() {
        for (Enemy enemy : this.combat.getEnemies()) {
            if (enemy.isAlive()) {
                return enemy;
            }
        }

        return this.enemy;
    }

    @Override
    public boolean mouseClicked(int mouseX, int mouseY) {
        if (this.isAnimating()) {
            return true;
        }

        return super.mouseClicked(mouseX, mouseY);
    }

    @Override
    public void keyPressed(int keyCode) {
        if (this.isAnimating()) {
            return;
        }

        if (this.combat.getState() == CombatState.PLAYER_TURN) {
            if (keyCode == Raylib.KEY_BACKSPACE) {
                this.undo();
                return;
            }

            if (keyCode == Raylib.KEY_ENTER || keyCode == Raylib.KEY_SPACE) {
                this.endTurn();
                return;
            }
        }

        super.keyPressed(keyCode);
    }

    private void won() {
        this.player.addCurrency(this.enemy.getCoins());
        this.player.deck.returnAllToDrawPile();

        this.client.gui.setScreen(new GameScreen(this.client));
    }

    private void exitToMainMenu() {
        this.player.deck.returnAllToDrawPile();

        this.client.mapManager = null;
        this.client.mapRenderer = null;
        this.client.mapInput = null;
        this.client.currentSaveSlot = 0;

        this.client.gui.setScreenOverlay(null);
        this.client.gui.setScreen(new MainMenuScreen(this.client));
    }

    private void showMessage(String text) {
        this.message = text;
        this.messageTime = System.currentTimeMillis();
    }

    private void queueEventAnimations(List<CombatEvent> events) {
        float delay = 0f;

        for (CombatEvent event : events) {
            this.pendingEvents.add(new PendingEvent(event, delay));
            delay += event.getType() == CombatEventType.PLAYER_ATTACK ? PLAYER_ATTACK_INTERVAL : EVENT_INTERVAL;
        }
    }

    private boolean isAnimating() {
        return !this.pendingEvents.isEmpty() || !this.floatingTexts.isEmpty();
    }

    private void tickAnimations(float dt) {
        this.playerAnimator.update(dt);

        for (PendingEvent pending : new ArrayList<>(this.pendingEvents)) {
            pending.delay -= dt;

            if (pending.delay <= 0f) {
                this.startEvent(pending.event);
                this.pendingEvents.remove(pending);
            }
        }

        this.floatingTexts.removeIf(text -> (text.age += dt) >= FLOAT_LIFETIME);

        this.playerHitTimer = Math.max(0f, this.playerHitTimer - dt);
        this.enemyHitTimer = Math.max(0f, this.enemyHitTimer - dt);

        if (!this.isAnimating()) {
            this.shownPlayerHp = this.player.getCurrentHealth();
            this.shownEnemyHp = this.enemy.getHealth();

            if (this.rebuildWhenIdle) {
                this.rebuildWhenIdle = false;
                this.rebuild();
            }
        }
    }

    private void startEvent(CombatEvent event) {
        int playerCenter = this.playerBoxX + BOX_SIZE / 2;
        int enemyCenter = this.enemyBoxX + BOX_SIZE / 2;
        int textY = this.boxY - 10;

        switch (event.getType()) {
            case PLAYER_ATTACK -> {
                this.playerAnimator.playRandomAttack();
                this.shownEnemyHp = Math.max(0, this.shownEnemyHp - event.getAmount());
                this.enemyHitTimer = HIT_FLASH_TIME;
                this.floatingTexts.add(new FloatingText("-" + event.getAmount(), enemyCenter, textY, Colors.RED));
            }
            case ENEMY_ATTACK -> {
                this.playerAnimator.play(AnimationType.HURT);
                this.shownPlayerHp = Math.max(0, this.shownPlayerHp - event.getAmount());
                this.playerHitTimer = HIT_FLASH_TIME;
                this.floatingTexts.add(new FloatingText("-" + event.getAmount(), playerCenter, textY, Colors.RED));
            }
            case HEAL -> {
                this.shownPlayerHp = Math.min(this.player.getMaxHealth(), this.shownPlayerHp + event.getAmount());
                this.floatingTexts.add(new FloatingText("+" + event.getAmount(), playerCenter, textY, Colors.GREEN));
            }
            case DEATH -> {
                boolean enemyDied = event.getTarget() instanceof Enemy;

                if (!enemyDied) {
                    this.playerAnimator.play(AnimationType.DEATH);
                }

                int x = enemyDied ? enemyCenter : playerCenter;
                this.floatingTexts.add(new FloatingText("Defeated!", x, textY + 40, Colors.LIGHTGRAY));
            }
            case VICTORY, DEFEAT -> { }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY) {
        this.tickAnimations(Raylib.GetFrameTime());

        CombatState state = this.combat.getState();
        boolean combatOver = (state == CombatState.VICTORY || state == CombatState.DEFEAT) && !this.isAnimating();

        this.renderBackground(graphics);
        this.renderCombatants(graphics);
        this.renderTurnInfo(graphics, state);

        if (!combatOver) {
            this.renderElements(graphics, mouseX, mouseY);
            this.renderHoveredCardTooltip(graphics);
        }

        for (FloatingText text : this.floatingTexts) {
            float progress = text.age / FLOAT_LIFETIME;

            int y = (int) (text.y - progress * 30);
            int width = GuiGraphics.getTextWidth(text.text, 24);

            graphics.text(text.text, text.x - width / 2, y, 24, Raylib.Fade(text.color, 1f - progress));
        }

        if (this.message != null) {
            if (System.currentTimeMillis() - this.messageTime < 2000) {
                int width = GuiGraphics.getTextWidth(this.message, 18);

                graphics.text(this.message, this.width / 2 - width / 2, this.panelY() - 70, 18, Colors.RED);
            } else {
                this.message = null;
            }
        }

        if (combatOver) {
            this.renderEndOverlay(graphics, state);
            this.renderElements(graphics, mouseX, mouseY);
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics) {
        graphics.rectangle(0, 0, this.width, this.height, Raylib.Fade(Colors.BLACK, 0.85f));

        int panelY = this.panelY();
        graphics.rectangle(0, panelY, this.width, this.height - panelY, Colors.BEIGE);
    }

    private void renderCombatants(GuiGraphics graphics) {
        this.renderFighter(
                graphics,
                this.playerBoxX,
                this.player.name,
                (x, y) -> this.playerAnimator.render(
                        x + BOX_SIZE / 2 - (int) (SPRITE_FEET_X * SPRITE_SCALE),
                        y + BOX_SIZE - (int) (SPRITE_FEET_Y * SPRITE_SCALE),
                        SPRITE_SCALE
                ),
                this.playerHitTimer,
                this.shownPlayerHp,
                this.player.getMaxHealth()
        );

        String stats = String.format(
                "ATK %d  SPD %d  STR %d",
                this.player.getStat("ATTACK"),
                this.player.getStat("SPEED"),
                this.player.getStat("STRENGTH")
        );

        this.centeredText(graphics, stats, this.playerBoxX + BOX_SIZE / 2, this.boxY + BOX_SIZE + 34, 14, Colors.LIGHTGRAY);

        boolean boss = this.encounter.getType() == MapNode.NodeType.BOSS;
        int enemyMax = Math.max(this.enemyMaxHealth, this.shownEnemyHp);

        this.renderFighter(
                graphics,
                this.enemyBoxX,
                boss ? "Boss" : "Enemy", // TODO: use sprite
                (x, y) -> graphics.rectangle(x, y, BOX_SIZE, BOX_SIZE,
                        this.enemyHitTimer > 0 ? Colors.WHITE : boss ? Colors.PURPLE : Colors.MAROON),
                this.enemyHitTimer,
                this.shownEnemyHp, enemyMax
        );

        String enemyStats = String.format("DMG %d  x%d", this.enemy.getDamage(), this.enemy.getAttacks());
        this.centeredText(graphics, enemyStats, this.enemyBoxX + BOX_SIZE / 2, this.boxY + BOX_SIZE + 34, 14, Colors.LIGHTGRAY);
    }

    private void renderFighter(GuiGraphics graphics, int x, String name, FighterBody body, float hitTimer, int hp, int maxHp) {
        int shake = hitTimer > 0 ? (int) (Math.sin(hitTimer * 80) * 4) : 0;

        this.centeredText(graphics, name, x + BOX_SIZE / 2, this.boxY - 28, 18, Colors.WHITE);

        body.render(x + shake, this.boxY);

        int barY = this.boxY + BOX_SIZE + 10;
        int barX = x - 15;
        int barWidth = BOX_SIZE + 30;
        float ratio = maxHp <= 0 ? 0f : Math.max(0f, Math.min(1f, hp / (float) maxHp));

        graphics.rectangle(barX, barY, barWidth, 14, Colors.DARKGRAY);
        graphics.rectangle(barX, barY, (int) (barWidth * ratio), 14, ratio > 0.3f ? Colors.GREEN : Colors.RED);

        String hpText = hp + " / " + maxHp;
        this.centeredText(graphics, hpText, x + BOX_SIZE / 2, barY + 1, 12, Colors.WHITE);
    }

    private void renderTurnInfo(GuiGraphics graphics, CombatState state) {
        this.centeredText(graphics, "Turn " + this.combat.getTurnCount(), this.width / 2, 20, 24, Colors.WHITE);

        int panelY = this.panelY();

        if (state == CombatState.DISCARDING) {
            int required = this.combat.getRequiredDiscards(this.player);
            String text = "Choose " + required + " card" + (required == 1 ? "" : "s") + " to discard";

            this.centeredText(graphics, text, this.width / 2, panelY - 36, 20, Colors.ORANGE);
            return;
        }

        if (state != CombatState.PLAYER_TURN || this.rebuildWhenIdle) {
            return;
        }

        String actions = String.format(
                "Actions: %d / %d",
                this.combat.getQueuedActionCount(this.player),
                this.combat.getAvailableActions(this.player)
        );

        this.centeredText(graphics, actions, this.width / 2, 56, 18, Colors.GOLD);

        List<CombatAction> queue = this.combat.getQueuedActions();

        int x = 16;
        int y = panelY - 40;

        graphics.text("Queued:", x, y + 8, 16, Colors.LIGHTGRAY);

        x += Raylib.MeasureText("Queued:", 16) + 10;

        for (int i = 0; i < queue.size(); i++) {
            String label = (i + 1) + ". " + queue.get(i).getCard().getName();

            int width = GuiGraphics.getTextWidth(label, 12) + 12;

            if (x + width > this.width - 260) {
                graphics.text("...", x, y + 8, 16, Colors.LIGHTGRAY);
                break;
            }

            graphics.rectangle(x, y + 2, width, 26, Raylib.Fade(Colors.GOLD, 0.25f));
            graphics.text(label, x + 6, y + 9, 12, Colors.GOLD);

            x += width + 6;
        }
    }

    // TODO: move to GuiGraphics
    private void renderHoveredCardTooltip(GuiGraphics graphics) {
        for (var element : this.elements) {
            if (element instanceof HandCardWidget widget && widget.isHovered()) {
                String description = widget.getCard().getDescription();

                if (description == null || description.isEmpty()) {
                    return;
                }

                List<String> lines = graphics.wrap(description, 12, 200);

                int boxW = 212;
                int boxH = lines.size() * 14 + 10;
                int boxX = Math.max(4, Math.min(this.width - boxW - 4, widget.getX() + widget.getWidth() / 2 - boxW / 2));
                int boxY = widget.getY() - boxH - 6;

                graphics.rectangle(boxX, boxY, boxW, boxH, Raylib.Fade(Colors.BLACK, 0.9f));

                for (int i = 0; i < lines.size(); i++) {
                    graphics.text(lines.get(i), boxX + 6, boxY + 5 + i * 14, 12, Colors.WHITE);
                }

                return;
            }
        }
    }

    private void renderEndOverlay(GuiGraphics graphics, CombatState state) {
        graphics.rectangle(0, 0, this.width, this.height, Raylib.Fade(Colors.BLACK, 0.7f));

        if (state == CombatState.VICTORY) {
            this.centeredText(graphics, "Victory!", this.width / 2, this.height / 2 - 60, 40, Colors.GOLD);
            this.centeredText(graphics, "+" + this.enemy.getCoins() + " coins", this.width / 2, this.height / 2 - 10, 20, Colors.GOLD);
        } else {
            this.centeredText(graphics, "Defeat", this.width / 2, this.height / 2 - 60, 40, Colors.RED);
            this.centeredText(graphics, "Your journey ends here.", this.width / 2, this.height / 2 - 10, 20, Colors.LIGHTGRAY);
        }
    }

    private void centeredText(GuiGraphics graphics, String text, int centerX, int y, int fontSize, Raylib.Color color) {
        graphics.text(text, centerX - Raylib.MeasureText(text, fontSize) / 2, y, fontSize, color);
    }

    private int queueOrderOf(List<CombatAction> queue, Card card) {
        for (int i = queue.size() - 1; i >= 0; i--) {
            if (queue.get(i).getCard() == card) {
                return i + 1;
            }
        }

        return 0;
    }

    @FunctionalInterface
    private interface FighterBody {
        void render(int x, int y);
    }

    private static final class PendingEvent {
        final CombatEvent event;
        float delay;

        PendingEvent(CombatEvent event, float delay) {
            this.event = event;
            this.delay = delay;
        }
    }

    private static final class FloatingText {
        final String text;
        final int x;
        final int y;
        final Raylib.Color color;
        float age = 0f;

        FloatingText(String text, int x, int y, Raylib.Color color) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.color = color;
        }
    }
}
