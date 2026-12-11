package org.example.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.example.loop.card.ActionCard;
import org.example.loop.card.Card;
import org.example.loop.combat.Combat;
import org.example.loop.combat.CombatAction;
import org.example.loop.combat.CombatState;
import org.example.loop.encounter.Encounter;
import org.example.map.MapManager;
import org.example.map.MapNode;
import org.example.map.MapNodeDTO;
import org.example.player.Player;
import org.example.player.PlayerCharacter;
import org.junit.jupiter.api.Test;

/**
 * Follows the map to its first fight and wins it. Doesn't call MapManager.selectNode():
 * that opens game screens, which need a window.
 */
public class EncounterIntegrationTest {

    @Test
    public void mapStartsAtTavernAndLeadsToShop() {
        MapManager map = new MapManager();

        assertEquals(MapNode.NodeType.TAVERN, map.getCurrentNode().getType());
        assertEquals(1, map.getActiveChoices().size());
        assertEquals(MapNode.NodeType.SHOP, map.getActiveChoices().getFirst().getType());
    }

    @Test
    public void combatEncounterCompletesOnVictory() {
        PlayerCharacter player = new PlayerCharacter(new Player(), "Test Knight");
        ActionCard attackCard = new ActionCard(
                "Finishing Blow",
                "Deals enough damage to defeat an enemy",
                Card.CardStat.ATTACK,
                100,
                0
        );
        player.getDeck().getDrawPile().add(attackCard);

        MapNode combatNode = firstCombatNode();
        Encounter encounter = new Encounter(combatNode, player);

        assertEquals(MapNode.NodeType.COMBAT, encounter.getType());
        assertSame(combatNode, encounter.getParentNode());
        assertFalse(encounter.hasStarted(), "should not start by itself");

        encounter.startEncounter();

        Combat combat = encounter.getCombat();

        assertNotNull(combat);
        assertTrue(encounter.hasStarted());
        assertFalse(encounter.isCompleted(), "should not be completed while fighting");
        assertEquals(CombatState.PLAYER_TURN, combat.getState());
        assertTrue(combat.getCharacters().contains(player));
        assertFalse(combat.getEnemies().isEmpty());

        // Starting again must not replace a fight in progress.
        encounter.startEncounter();
        assertSame(combat, encounter.getCombat());

        assertTrue(combat.queueAction(
                new CombatAction(player, attackCard, combat.getEnemies().getFirst())
        ));
        combat.endTurn();

        assertEquals(CombatState.VICTORY, combat.getState());
        assertFalse(combat.getEnemies().getFirst().isAlive());
        assertTrue(encounter.isCompleted());
    }

    /** The fight after the first shop, reached by loading a save where the player is in that shop. */
    private static MapNode firstCombatNode() {
        MapManager newGame = new MapManager();
        MapNode tavern = newGame.getCurrentNode();
        MapNode shop = newGame.getActiveChoices().getFirst();

        // Saves list the current node first.
        MapManager atShop = new MapManager(List.of(new MapNodeDTO(shop), new MapNodeDTO(tavern)));

        return atShop.getActiveChoices().stream()
                .filter(node -> node.getType() == MapNode.NodeType.COMBAT)
                .findFirst()
                .orElseThrow(() -> new AssertionError("No fight after the first shop"));
    }
}
