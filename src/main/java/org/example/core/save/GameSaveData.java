package org.example.core.save;


import org.example.player.Player;
import org.example.player.PlayerCharacter;
import org.example.loop.card.Card;
import org.example.map.MapManager;
import org.example.map.MapNodeDTO;

import java.util.ArrayList;
import java.util.List;

// Saved to JSON by Gson: field names are the keys in players' save files, so don't rename them.
public class GameSaveData {
    public String owner;

    public ArrayList<String> deck = new ArrayList<String>();
    public String name;
    public int level;

    public int Health;
    public int Strength;
    public int Speed;
    public int Attack;
    public int currency;
    public String spriteId;

    public int currentHealth;
//    TODO: Add in game save data, such as map node, etc.

    public String currentNodeID;
    public int currentNodesSinceBoss;
    public List<MapNodeDTO> allNodes = new ArrayList<>();

    public GameSaveData(PlayerCharacter character, Player player, MapManager mapManager){
        this.owner = player.getUsername();
        for(Card card : character.getDeck().getDrawPile()){
            this.deck.add(card.getName());
            System.out.println("Card: "+card.getName()+" added");
        }
        this.name = character.getName();
        this.level = character.getLevel();
        this.Health = character.getMaxHealth();
        this.Strength = character.getStat("STRENGTH");
        this.Speed = character.getStat("SPEED");
        this.Attack = character.getStat("ATTACK");
        this.currency = character.getCurrency();
        this.spriteId = character.getSpriteId();
        this.currentHealth = character.getCurrentHealth();

        this.currentNodeID = mapManager.getCurrentNode().getID();
        this.currentNodesSinceBoss = mapManager.getCurrentNode().getNodesSinceBoss();
        this.allNodes = mapManager.getSaveData();
    }
}
