package org.example.player;

import java.util.ArrayList;

import org.example.loop.card.Card;
import org.example.loop.card.Deck;
import org.example.loop.enemy.Enemy;

public class PlayerCharacter {
//    TODO: Finish PlayerCharacter implementation
    private final Player owner;

    private final Deck deck;
    private final String name;
    private int level;
    private final String spriteId;

    private int Health;
    private int Strength;
    private int Speed;
    private int Attack;

    private int currency;
    private int currentHealth;

//    Updated to work with old constructors and give default knight sprite to those without a specified ID

    public PlayerCharacter(Player owner, String name) {
        this(owner, name, "knight");
    }

    public PlayerCharacter(Player owner, String name, String spriteId) {
        this(owner, name, 0, 10, 5, 3, 5, 0, spriteId);
    }

    public PlayerCharacter(
            Player owner,
            String name,
            int level,
            int health,
            int strength,
            int speed,
            int attack,
            int currency
    ) {
        this(owner, name, level, health, strength, speed, attack, currency, "knight");
    }

    public PlayerCharacter(
            Player owner,
            String name,
            int level,
            int health,
            int strength,
            int speed,
            int attack,
            int currency,
            String spriteId
    ) {
        this.owner = owner;
        this.name = name;
        this.spriteId = spriteId;

        this.deck = new Deck(this);
        this.level = level;
        this.Health = health;
        this.currentHealth = health;
        this.Strength = strength;
        this.Speed = speed;
        this.Attack = attack;
        this.currency = currency;
    }

    public void attack(Enemy target){
        target.giveDamage(this.Attack);
    }


    public void permaChangeStat(String statName, int value){
        switch(statName){
            case "HEALTH":
                this.Health = value;
                break;
            case "STRENGTH":
                this.Strength = value;
                break;
            case "SPEED":
                this.Speed = value;
                break;
            case "ATTACK":
                this.Attack = value;
                break;
        }
    }

    public void statBonus(String statName, int value) {
        switch (statName) {
            case "HEALTH" -> changeMaxHealth(value);
            case "STRENGTH" -> this.Strength += value;
            case "SPEED" -> this.Speed += value;
            case "ATTACK" -> this.Attack += value;

            default -> throw new IllegalArgumentException(
                    "Unknown stat: " + statName
            );
        }
    }

    public int getStat(String statName){
        switch(statName){
            case "HEALTH":
                return this.Health;
            case "STRENGTH":
                return this.Strength;
            case "SPEED":
                return this.Speed;
            case "ATTACK":
                return this.Attack;
        }
        return 0;
    }

    public Deck getDeck() {
        return this.deck;
    }

    public String getName() {
        return this.name;
    }

    public String getSpriteId() {
        return this.spriteId;
    }

    public int getLevel(){
        return this.level;
    }

    public int getCurrency() {
        return this.currency;
    }

    public void addCurrency(int value) {
        this.currency += value;
    }

    public boolean spendCurrency(int amount) {
        boolean canSpend = amount < this.currency;

        if (canSpend) {
            this.currency -= amount;
        }

        return canSpend;
    }

    public ArrayList<Card> getDrawPile() {
        return this.deck.getDrawPile();
    }


    public int getCurrentHealth() {
        return currentHealth;
    }

    public int getMaxHealth() {
        return Health;
    }

    // Deals damage without allowing negative health
    public void takeDamage(int damage) {
        if (damage <= 0) {
            return;
        }

        currentHealth = Math.max(0, currentHealth - damage);
    }

    // Restores health without exceeding maximum health
    public void heal(int amount) {
        if (amount <= 0) {
            return;
        }

        currentHealth = Math.min(Health, currentHealth + amount);
    }

    private void changeMaxHealth(int amount) {
        this.Health = Math.max(1, this.Health + amount);

        if (amount > 0) {
            this.currentHealth = Math.min(this.Health, this.currentHealth + amount);
        } else {
            this.currentHealth = Math.min(this.currentHealth, this.Health);
        }
    }

    // Sets current health, clamped between 0 and max health
    public void setCurrentHealth(int health) {
currentHealth = Math.clamp(health, 0, Health);
    }

    // Restores the character to full health
    public void restoreHealth() {
        currentHealth = Health;
    }

    // Checks whether the character is alive
    public boolean isAlive() {
        return currentHealth > 0;
    }

}
