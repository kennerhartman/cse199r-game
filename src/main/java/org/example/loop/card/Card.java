package org.example.loop.card;

import org.example.player.PlayerCharacter;
import org.example.loop.combat.Combat;

import org.example.core.serializer.Codec;

public abstract class Card {
    public static final Codec<Card> CODEC = Codec.dispatch(
            "type",
            CardType.class,
            Card::getType,
            type -> switch (type) {
                case ABILITY -> AbilityCard.CODEC;
                case LOOT -> LootCard.CODEC;
                case ACTION -> ActionCard.CODEC;
            }
    );

    /**
     * The card's name or title.
     */
    protected final String name;

    /**
     * All cards have a short instructional message that describes the function.
     */
    protected final String description;

    /**
     * Stat can be:
     * <li>Health (number of health points)</li>
     * <li>Strength (number of cards in hand)</li>
     * <li>Speed (number of cards played per turn)</li>
     * <li>Attack (base damage)</li>
     */
    protected final CardStat stat;

    /**
     * Bonus is the amount to add to a specific stat when the card is played.
     */
    protected int bonus;

    /**
     * Only applicable if stat is "Strength", allows an amount of cards to be drawn.
     */
    protected final int drawCardsAmount;

    /**
     * Detects if card should be destroyed after being played
     * */
    protected boolean destroyOnPlay = false;

    protected final int price;

    public Card(String name, String description, CardStat stat, int price, int bonus, int drawCardsAmount) {
        this.name = name;
        this.description = description;
        this.stat = stat;
        this.bonus = bonus;
        this.price = price;
        this.drawCardsAmount = drawCardsAmount;
    }

    public boolean hasPlanningEffect() {
        return stat == CardStat.STRENGTH
                || stat == CardStat.SPEED;
    }

    public void applyPlanningEffect(
            PlayerCharacter character,
            Combat combat
    ) {
        // Default: no planning effect.
    }

    public String getName() {
        return this.name;
    }

    public String getDescription() {
        return this.description;
    }

    public CardStat getStat() {
        return this.stat;
    }

    public int getBonus() {
        return this.bonus;
    }

    public int getDrawCardsAmount() {
        return this.drawCardsAmount;
    }

//    public int getBase() { return this.base }

    public boolean isDestroyedOnPlay() {
        return this.destroyOnPlay;
    }

    public int getPrice() {
        return this.price;
    }

    abstract void applyDrawEffect(PlayerCharacter character);

    abstract void applyDiscardEffect(PlayerCharacter character);

    public abstract void applyPlayEffect(PlayerCharacter character);

    abstract void destroyCard();

    public abstract Card copy();

    public abstract CardType getType();

    public static Codec<? extends Card> getCodec() {
        return AbilityCard.CODEC;
    }

    public enum CardType {
        ABILITY,
        LOOT,
        ACTION
    }

    public enum CardStat {
        HEALTH,
        STRENGTH,
        SPEED,
        ATTACK
    }
}
