
package org.example.loop.encounter;

import org.example.loop.combat.Combat;
import org.example.loop.combat.CombatState;
import org.example.map.MapNode;
import org.example.player.PlayerCharacter;
import org.example.loop.card.CardStorage;
import org.example.client.Client;
import org.example.loop.enemy.Enemy;

public class Encounter {

    // Information about this encounter
    private final MapNode parentNode;
    private final MapNode.NodeType encounterType;
    private final PlayerCharacter character;

    // Combat is null if this is not a combat encounter
    private Combat combat;

    // Has this encounter been started?
    private boolean started = false;

    public Encounter() {
        this.parentNode = null;
        this.encounterType = null;
        this.character = null;
    }

    public Encounter(MapNode newNode, PlayerCharacter character) {
        this.parentNode = newNode;
        this.encounterType = newNode.getType();
        this.character = character;
    }

    public void createShop(CardStorage storage) {
        storage.loadStore(5);
    }

    // Called when the game is ready to begin the encounter
    public void startEncounter() {

        // Prevent accidentally starting twice
        if (started) {
            return;
        }

        started = true;

        switch (encounterType) {

            case COMBAT, BOSS -> loadCombat();

            case SHOP -> createShop();

            default -> {
                System.out.println("Unknown encounter type!");
            }
        }
    }

    private void createShop() {
        Client.getInstance().cardStorage.loadStore(5);
    }

    private Enemy createEnemy() {
        return new Enemy(character, encounterType);
    }

    private void loadCombat() {
        this.combat = new Combat();

        combat.addCharacter(character);
        combat.addEnemy(createEnemy());

        combat.startCombat();
    }

    // --- Getters ---

    public MapNode getParentNode() {
        return parentNode;
    }

    public MapNode.NodeType getType() {
        return encounterType;
    }

    public Combat getCombat() {
        return combat;
    }

    public boolean hasStarted() {
        return started;
    }

    public boolean isCompleted() {
        if (!started) {
            return false;
        }

        switch (encounterType) {
            case COMBAT, BOSS -> {
                return combat != null && combat.getState() == CombatState.VICTORY;
            }

            case SHOP -> {
                // TODO: Connect this to the shop exit logic.
                return false;
            }

            default -> {
                return false;
            }
        }
    }
}
