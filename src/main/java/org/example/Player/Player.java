package org.example.Player;

import org.example.Character.PlayerCharacter;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Objects;

public class Player {
//    TODO: Finish Player implementation
    public String username;
    String password;
    @Nullable PlayerCharacter character;
    public ArrayList<PlayerCharacter> AllPlayerCharacters = new ArrayList<PlayerCharacter>();
    int PlayerLevel;
    int HighestLevelReached;
    int TotalPlaythroughs;

    public Player() {
        this.PlayerLevel = 1;
        this.HighestLevelReached = 0;
        this.TotalPlaythroughs = 0;
    }

    public void createNewCharacter(String name) {
        createNewCharacter(name, "knight");
    }

    public void createNewCharacter(String name, String spriteId) {
        this.character = new PlayerCharacter(this, name, spriteId);
        AllPlayerCharacters.add(this.character);
    }

    public void createCustomCharacter(String name, int level, int health, int strength, int speed, int attack, int currency, int currentHealth){
        this.character = new PlayerCharacter(this, name, level, health, strength, speed, attack, currency, currentHealth);
        AllPlayerCharacters.add(this.character);
    }

    public void loadPrevCharacter(String name, int level){
        for(PlayerCharacter character : AllPlayerCharacters){
            if(Objects.equals(character.name, name) & character.level == level){
                this.character = character;
            }else{
                System.out.println("Character information not found");
            }
        }
    }

    public @Nullable PlayerCharacter getCharacter() {
        return this.character;
    }

    public void setCharacter(PlayerCharacter character) {
        this.character = character;
    }
}
